/*
 * Copyright (C) 2026 f19t
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.folder

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.Toast
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.CellLayout
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.ext.ExtLauncherConfig
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.popup.PopupCategory
import com.android.launcher3.popup.PopupData
import com.android.launcher3.views.ActivityContext
import java.util.WeakHashMap
import kotlin.math.min

/**
 * 2×2 大文件夹（受 `ext_launcher_style` 开关控制）：
 * - 圆角 28dp 半透明卡片（浅色 rgba(255,255,255,0.78) / 深色 rgba(44,48,56,0.80)）
 * - 内部 3×3 预览网格（内边距 15dp、间距 9dp、图标上限 36dp）
 * - 前 8 格点击直启对应应用；第 9 格超过 9 项时绘制 2×2 迷你缩略图，点击进文件夹
 * - 通过长按菜单切换 1×1 与 2×2，并持久化到桌面数据库
 */
object ExtLargeFolder {
    private const val CORNER_DP = 28f
    private const val BOX_MARGIN_H_DP = 8f
    private const val BOX_MARGIN_TOP_DP = 6f
    private const val LABEL_EXTRA_DP = 6f
    private const val PAD_DP = 15f
    private const val GAP_DP = 9f
    private const val ICON_MAX_DP = 36f
    private const val MINI_GAP_DP = 3f
    private const val GRID_SIZE = 3
    private const val DIRECT_LAUNCH_COUNT = 8
    private const val MAX_PREVIEW_SLOTS = 9
    private const val MAX_MINI_ITEMS = 4

    private val LIGHT_CARD = Color.argb(199, 255, 255, 255) // 0.78
    private val DARK_CARD = Color.argb(204, 44, 48, 56) // 0.80

    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpBoxRect = RectF()
    private val lastTouchMap = WeakHashMap<FolderIcon, PointF>()
    private val iconCacheMap = WeakHashMap<FolderIcon, MutableMap<Int, Pair<BitmapInfo, Drawable>>>()

    @JvmStatic
    fun isLargeFolder(icon: FolderIcon): Boolean {
        val info = icon.mInfo ?: return false
        return isLargeFolder(icon.context, info)
    }

    @JvmStatic
    fun isLargeFolder(context: Context, info: ItemInfo?): Boolean {
        return info is FolderInfo &&
            info.spanX == 2 &&
            info.spanY == 2 &&
            info.container == LauncherSettings.Favorites.CONTAINER_DESKTOP &&
            ExtLauncherConfig.isLauncherStyleEnabled(context)
    }

    private fun computeBoxRect(icon: FolderIcon, outRect: RectF): Boolean {
        val w = icon.width.toFloat()
        val h = icon.height.toFloat()
        if (w <= 0f || h <= 0f) return false

        val density = icon.resources.displayMetrics.density
        val wp = icon.mActivity.deviceProfile.workspaceProfile
        val marginH = BOX_MARGIN_H_DP * density
        val marginTop = BOX_MARGIN_TOP_DP * density
        val reservedLabel = wp.iconTextSizePx + wp.iconDrawablePaddingPx + LABEL_EXTRA_DP * density
        val side = min(w - 2f * marginH, h - marginTop - reservedLabel)
        if (side <= 0f) return false

        val left = (w - side) / 2f
        outRect.set(left, marginTop, left + side, marginTop + side)
        return true
    }

    private data class GridMetrics(
        val pad: Float,
        val gap: Float,
        val iconSize: Float,
        val startX: Float,
        val startY: Float,
    )

    private fun computeGridMetrics(box: RectF, density: Float): GridMetrics {
        val pad = min(PAD_DP * density, box.width() * 0.14f)
        val gap = min(GAP_DP * density, box.width() * 0.08f)
        val innerW = box.width() - 2f * pad
        val iconSize = min(ICON_MAX_DP * density, (innerW - (GRID_SIZE - 1) * gap) / GRID_SIZE)
        val totalGrid = GRID_SIZE * iconSize + (GRID_SIZE - 1) * gap
        val startX = box.left + (box.width() - totalGrid) / 2f
        val startY = box.top + (box.height() - totalGrid) / 2f
        return GridMetrics(pad, gap, iconSize, startX, startY)
    }

    @JvmStatic
    fun getPreviewBounds(icon: FolderIcon, outBounds: Rect): Boolean {
        if (!isLargeFolder(icon)) return false
        if (!computeBoxRect(icon, tmpBoxRect)) return false
        outBounds.set(
            tmpBoxRect.left.toInt(),
            tmpBoxRect.top.toInt(),
            tmpBoxRect.right.toInt(),
            tmpBoxRect.bottom.toInt(),
        )
        return true
    }

    /** 大文件夹卡片在图标里的位置，不是大文件夹时返回 null。 */
    @JvmStatic
    fun getCardBounds(icon: FolderIcon): Rect? =
        Rect().takeIf { getPreviewBounds(icon, it) && !it.isEmpty }

    /** 长按菜单要避开整张卡片。[outPos] 传入时左上角是图标内容区的左上角。 */
    @JvmStatic
    fun adjustPopupTarget(icon: FolderIcon, outPos: Rect) {
        val card = getCardBounds(icon) ?: return
        val left = outPos.left - icon.paddingLeft + card.left
        val top = outPos.top - icon.paddingTop + card.top
        outPos.set(left, top, left + card.width(), top + card.height())
    }

    @JvmStatic
    fun syncLayout(icon: FolderIcon) {
        val folderName = icon.mFolderName ?: return
        val lp = folderName.layoutParams as? FrameLayout.LayoutParams ?: return
        val wp = icon.mActivity.deviceProfile.workspaceProfile
        val targetTopMargin =
            if (isLargeFolder(icon) && computeBoxRect(icon, tmpBoxRect)) {
                tmpBoxRect.bottom.toInt() + wp.iconDrawablePaddingPx
            } else {
                wp.iconSizePx + wp.iconDrawablePaddingPx
            }
        if (lp.topMargin != targetTopMargin) {
            lp.topMargin = targetTopMargin
            folderName.layoutParams = lp
        }
    }

    @JvmStatic
    fun draw(icon: FolderIcon, canvas: Canvas): Boolean {
        if (!isLargeFolder(icon)) return false
        if (!computeBoxRect(icon, tmpBoxRect)) return true

        val ctx = icon.context
        val density = ctx.resources.displayMetrics.density
        val isNight =
            (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

        cardPaint.color = if (isNight) DARK_CARD else LIGHT_CARD
        val cornerPx = CORNER_DP * density
        canvas.drawRoundRect(tmpBoxRect, cornerPx, cornerPx, cardPaint)

        val items = icon.mInfo.getContents()
        if (items.isEmpty()) return true

        val metrics = computeGridMetrics(tmpBoxRect, density)
        val iconSizeInt = metrics.iconSize.toInt()
        if (iconSizeInt <= 0) return true

        // 前 8 格正常绘制
        val mainCount = min(DIRECT_LAUNCH_COUNT, items.size)
        for (i in 0 until mainCount) {
            val item = items[i] as? WorkspaceItemInfo ?: continue
            val col = i % GRID_SIZE
            val row = i / GRID_SIZE
            val left = (metrics.startX + col * (metrics.iconSize + metrics.gap)).toInt()
            val top = (metrics.startY + row * (metrics.iconSize + metrics.gap)).toInt()
            val drawable = getCachedDrawable(icon, item)
            drawable.setBounds(left, top, left + iconSizeInt, top + iconSizeInt)
            drawable.draw(canvas)
        }

        // 第 9 格：恰好 9 项时正常绘制，超过 9 项时绘制 2×2 迷你缩略图
        if (items.size == MAX_PREVIEW_SLOTS) {
            val item = items[DIRECT_LAUNCH_COUNT] as? WorkspaceItemInfo
            if (item != null) {
                val left = (metrics.startX + 2 * (metrics.iconSize + metrics.gap)).toInt()
                val top = (metrics.startY + 2 * (metrics.iconSize + metrics.gap)).toInt()
                val drawable = getCachedDrawable(icon, item)
                drawable.setBounds(left, top, left + iconSizeInt, top + iconSizeInt)
                drawable.draw(canvas)
            }
        } else if (items.size > MAX_PREVIEW_SLOTS) {
            val slotLeft = metrics.startX + 2 * (metrics.iconSize + metrics.gap)
            val slotTop = metrics.startY + 2 * (metrics.iconSize + metrics.gap)
            val miniGap = min(MINI_GAP_DP * density, metrics.iconSize * 0.12f)
            val miniSize = ((metrics.iconSize - miniGap) / 2f).toInt()
            if (miniSize > 0) {
                val miniCount = min(MAX_MINI_ITEMS, items.size - DIRECT_LAUNCH_COUNT)
                for (m in 0 until miniCount) {
                    val item = items[DIRECT_LAUNCH_COUNT + m] as? WorkspaceItemInfo ?: continue
                    val mc = m % 2
                    val mr = m / 2
                    val left = (slotLeft + mc * (miniSize + miniGap)).toInt()
                    val top = (slotTop + mr * (miniSize + miniGap)).toInt()
                    val drawable = getCachedDrawable(icon, item)
                    drawable.setBounds(left, top, left + miniSize, top + miniSize)
                    drawable.draw(canvas)
                }
            }
        }
        return true
    }

    private fun getCachedDrawable(icon: FolderIcon, item: WorkspaceItemInfo): Drawable {
        val cache = iconCacheMap.getOrPut(icon) { HashMap() }
        val existing = cache[item.id]
        if (existing != null && existing.first === item.bitmap) {
            return existing.second
        }
        val created = item.newIcon(icon.context, BitmapInfo.FLAG_THEMED)
        cache[item.id] = item.bitmap to created
        return created
    }

    @JvmStatic
    fun recordTouch(icon: FolderIcon, event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN ||
            event.actionMasked == MotionEvent.ACTION_UP
        ) {
            lastTouchMap[icon] = PointF(event.x, event.y)
        }
    }

    @JvmStatic
    fun resolveDirectLaunchItem(icon: FolderIcon): WorkspaceItemInfo? {
        if (!isLargeFolder(icon)) return null
        val pt = lastTouchMap[icon] ?: return null
        if (!computeBoxRect(icon, tmpBoxRect)) return null
        if (!tmpBoxRect.contains(pt.x, pt.y)) return null

        val density = icon.resources.displayMetrics.density
        val metrics = computeGridMetrics(tmpBoxRect, density)
        val halfGap = metrics.gap / 2f
        val items = icon.mInfo.getContents()

        for (row in 0 until GRID_SIZE) {
            for (col in 0 until GRID_SIZE) {
                val cellLeft = metrics.startX + col * (metrics.iconSize + metrics.gap) - halfGap
                val cellTop = metrics.startY + row * (metrics.iconSize + metrics.gap) - halfGap
                val cellRight = cellLeft + metrics.iconSize + metrics.gap
                val cellBottom = cellTop + metrics.iconSize + metrics.gap
                if (pt.x in cellLeft..cellRight && pt.y in cellTop..cellBottom) {
                    val index = row * GRID_SIZE + col
                    if (index in 0 until DIRECT_LAUNCH_COUNT && index < items.size) {
                        return items[index] as? WorkspaceItemInfo
                    }
                    return null
                }
            }
        }
        return null
    }

    /** 长按文件夹时的“切换大小”菜单项。只有桌面上的文件夹能放大，常驻栏里的不行。 */
    @JvmStatic
    fun popupData(info: ItemInfo): PopupData? {
        if (
            !ExtLauncherConfig.isLauncherStyleEnabled() ||
                info.container != LauncherSettings.Favorites.CONTAINER_DESKTOP
        ) {
            return null
        }
        val isLarge = info.spanX == 2 && info.spanY == 2
        return PopupData(
            iconResId = R.drawable.ic_ext_large_folder,
            labelResId =
                if (isLarge) R.string.ext_toggle_normal_folder else R.string.ext_toggle_large_folder,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
        ) { activityContext, _, view ->
            if (view is FolderIcon) toggle(activityContext, view)
        }
    }

    @JvmStatic
    fun toggle(target: ActivityContext, folderIcon: FolderIcon) {
        AbstractFloatingView.closeAllOpenViews(target)
        val info = folderIcon.mInfo ?: return
        val cellLayout = folderIcon.parent?.parent as? CellLayout ?: return
        val lp = folderIcon.layoutParams as? CellLayoutLayoutParams ?: return

        if (info.spanX == 2 && info.spanY == 2) {
            cellLayout.markCellsAsUnoccupiedForView(folderIcon)
            info.spanX = 1
            info.spanY = 1
            lp.cellHSpan = 1
            lp.cellVSpan = 1
            cellLayout.markCellsAsOccupiedForView(folderIcon)
            target.modelWriter.updateItemInDatabase(info)
            syncLayout(folderIcon)
            folderIcon.requestLayout()
            folderIcon.invalidate()
            return
        }

        cellLayout.markCellsAsUnoccupiedForView(folderIcon)
        val candidates =
            arrayOf(
                intArrayOf(info.cellX, info.cellY),
                intArrayOf(info.cellX - 1, info.cellY),
                intArrayOf(info.cellX, info.cellY - 1),
                intArrayOf(info.cellX - 1, info.cellY - 1),
            )
        var targetOrigin: IntArray? = null
        for (origin in candidates) {
            val nx = origin[0]
            val ny = origin[1]
            if (nx >= 0 &&
                ny >= 0 &&
                nx + 2 <= cellLayout.countX &&
                ny + 2 <= cellLayout.countY &&
                cellLayout.isRegionVacant(nx, ny, 2, 2)
            ) {
                targetOrigin = origin
                break
            }
        }
        if (targetOrigin == null) {
            cellLayout.markCellsAsOccupiedForView(folderIcon)
            Toast.makeText(
                    folderIcon.context,
                    R.string.ext_large_folder_no_space,
                    Toast.LENGTH_SHORT,
                )
                .show()
            return
        }

        val nx = targetOrigin[0]
        val ny = targetOrigin[1]
        info.cellX = nx
        info.cellY = ny
        info.spanX = 2
        info.spanY = 2
        lp.setCellX(nx)
        lp.setCellY(ny)
        lp.cellHSpan = 2
        lp.cellVSpan = 2
        cellLayout.markCellsAsOccupiedForView(folderIcon)
        target.modelWriter.updateItemInDatabase(info)
        syncLayout(folderIcon)
        folderIcon.requestLayout()
        folderIcon.invalidate()
    }
}
