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

import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.android.launcher3.CellLayout
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.views.BaseDragLayer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 展开文件夹的排版（受 `ext_launcher_style` 控制）：名称在面板上方，面板左右边距 24，
 * 每行最多三个，行间距 22，超过一页才在底部显示指示点。
 *
 * 名称仍是 [Folder] 的子 View，只是从底栏挪到最上面，所以改名、键盘和无障碍都沿用原生逻辑。
 * 文件夹没有套用样式时，这里的函数都返回原生的值。
 */
object ExtFolderLayout {
    /** 名称占 40 高，文字行高 28，上下各余 6；加上 14 的间隔，文字到面板正好 20。 */
    private const val NAME_HEIGHT_DP = 40f
    private const val NAME_GAP_DP = 14f
    /** 名称文字左右各多出一点，方便点中。 */
    private const val NAME_TOUCH_PAD_DP = 24f

    private const val SCREEN_MARGIN_DP = 24f
    private const val MAX_WIDTH_DP = 420f
    private const val TOP_DP = 168f

    private const val PAD_TOP_DP = 26f
    private const val PAD_HORIZ_DP = 14f
    private const val PAD_BOTTOM_DP = 20f
    private const val ROW_GAP_DP = 22f
    private const val COLUMNS = 3

    /** 指示点加下方留白。指示点上方的留白是面板的下内边距。 */
    private const val FOOTER_DP = 26f

    private val tmpRect = Rect()

    private fun dp(folder: Folder, value: Float): Int =
        (value * folder.resources.displayMetrics.density).toInt()

    /** 把名称从底栏挪到面板上方，并设置面板内边距。 */
    @JvmStatic
    fun install(folder: Folder, content: FolderPagedView, name: FolderNameEditText) {
        (name.parent as? ViewGroup)?.removeView(name)
        name.setPadding(0, 0, 0, 0)
        folder.addView(
            name,
            0,
            LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(folder, NAME_HEIGHT_DP),
                )
                .apply { bottomMargin = dp(folder, NAME_GAP_DP) },
        )

        // 图标和文字在格子里上下居中，格子比内容高出的部分要从面板内边距里扣掉
        val slack = (cellHeight(folder) - cellContentHeight(folder)) / 2
        val padH = dp(folder, PAD_HORIZ_DP)
        content.setPadding(
            padH,
            max(0, dp(folder, PAD_TOP_DP) - slack),
            padH,
            max(0, dp(folder, PAD_BOTTOM_DP) - slack),
        )

        folder.findViewById<LinearLayout>(R.id.folder_footer)?.apply {
            setPadding(0, 0, 0, 0)
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
        }
        folder.findViewById<View>(R.id.folder_page_indicator)?.let { dots ->
            (dots.layoutParams as? LinearLayout.LayoutParams)?.gravity = Gravity.TOP
        }
    }

    @JvmStatic
    fun hasHeader(folder: Folder): Boolean = folder.folderName?.parent === folder

    /** 名称连同它与面板的间隔，也就是面板顶边在 [Folder] 里的位置。 */
    @JvmStatic
    fun headerHeight(folder: Folder): Int =
        if (hasHeader(folder)) dp(folder, NAME_HEIGHT_DP) + dp(folder, NAME_GAP_DP) else 0

    @JvmStatic
    fun measureHeader(folder: Folder, width: Int) {
        if (!hasHeader(folder)) return
        folder.folderName.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(
                dp(folder, NAME_HEIGHT_DP),
                View.MeasureSpec.EXACTLY,
            ),
        )
    }

    @JvmStatic
    fun footerHeight(folder: Folder, default: Int): Int =
        when {
            !hasHeader(folder) -> default
            folder.content.pageCount > 1 -> dp(folder, FOOTER_DP)
            else -> 0
        }

    /** 名称已经不在底栏，底栏只剩指示点。返回 true 表示不用再按原生的方式排底栏。 */
    @JvmStatic
    fun onIndicatorVisibilityChanged(folder: Folder): Boolean {
        if (!hasHeader(folder)) return false
        folder.findViewById<View>(R.id.left_indicator_arrow)?.visibility = View.GONE
        folder.findViewById<View>(R.id.right_indicator_arrow)?.visibility = View.GONE
        return true
    }

    /** 两个应用时平分整行，三个及以上固定三列。返回 0 表示用原生的算法。 */
    @JvmStatic
    fun columnsFor(count: Int, maxColumns: Int): Int =
        if (ExtFolderAppearance.isStyled() && count > 0) min(count, min(COLUMNS, maxColumns)) else 0

    @JvmStatic
    fun applyCellSize(folder: Folder?, page: CellLayout) {
        if (folder == null || !hasHeader(folder)) return
        val columns = page.countX
        if (columns <= 0) return
        val border = folder.mActivityContext.deviceProfile.folderProfile.cellLayoutBorderSpacePx
        val inner = panelWidth(folder) - 2 * dp(folder, PAD_HORIZ_DP) - (columns - 1) * border.x
        page.setCellDimensions(max(1, inner / columns), cellHeight(folder))
    }

    private fun panelWidth(folder: Folder): Int {
        val device = folder.mActivityContext.deviceProfile.deviceProperties
        // 横屏时按短边算，避免铺满整个屏幕
        val side = min(device.availableWidthPx, device.availableHeightPx)
        return min(side - 2 * dp(folder, SCREEN_MARGIN_DP), dp(folder, MAX_WIDTH_DP))
    }

    private fun cellContentHeight(folder: Folder): Int {
        val profile = folder.mActivityContext.deviceProfile.folderProfile
        return profile.childIconSizePx +
            profile.childDrawablePaddingPx +
            Utilities.calculateTextHeight(profile.childTextSizePx.toFloat()) *
                max(1, profile.maxChildTextLineCount)
    }

    private fun cellHeight(folder: Folder): Int {
        val border = folder.mActivityContext.deviceProfile.folderProfile.cellLayoutBorderSpacePx
        val content = cellContentHeight(folder)
        return max(content, content + dp(folder, ROW_GAP_DP) - border.y)
    }

    /** 水平居中，名称离屏幕顶部 168；放不下时往上收。 */
    @JvmStatic
    fun adjustPosition(folder: Folder, position: IntArray, bounds: Rect, width: Int, height: Int) {
        if (!hasHeader(folder)) return
        val device = folder.mActivityContext.deviceProfile.deviceProperties
        position[0] = device.insets.left + (device.availableWidthPx - width) / 2
        position[1] = max(bounds.top, min(dp(folder, TOP_DP), bounds.bottom - height))
    }

    /** 名称两侧和名称与面板之间的空白算文件夹外面，点了要能关闭。 */
    @JvmStatic
    fun isEventOverFolder(folder: Folder, dragLayer: BaseDragLayer<*>, ev: MotionEvent): Boolean {
        if (!dragLayer.isEventOverView(folder, ev)) return false
        if (!hasHeader(folder)) return true
        dragLayer.getDescendantRectRelativeToSelf(folder, tmpRect)
        if (ev.y >= tmpRect.top + headerHeight(folder)) return true

        val name = folder.folderName
        if (!dragLayer.isEventOverView(name, ev)) return false
        val shown = name.text?.takeIf { it.isNotEmpty() } ?: name.hint ?: ""
        val half = name.paint.measureText(shown.toString()) / 2f + dp(folder, NAME_TOUCH_PAD_DP)
        return abs(ev.x - tmpRect.exactCenterX()) <= half
    }
}
