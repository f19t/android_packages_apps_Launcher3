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

package com.android.launcher3.popup

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.R
import com.android.launcher3.ext.ExtLauncherConfig
import com.android.launcher3.shortcuts.DeepShortcutView
import kotlin.math.max

/**
 * 长按菜单样式（受 `ext_launcher_style` 开关控制）：
 * - 宽 232dp、内边距 6dp、圆角 24dp、弹窗底色 #FFFFFF / #24272C
 * - 每项高 48dp、左右内边距 14dp、文字在左 15sp、图标在右 22dp
 * - 分组间 0.5dp（最小 1px）细分隔线，危险操作（卸载/移除）着色 #C9271E / #FF8C83
 * - 打开时添加轻微暗色遮罩，关闭时恢复
 */
object ExtPopupAppearance {
    private const val WIDTH_DP = 232f
    private const val PAD_DP = 6f
    private const val CORNER_DP = 24f
    private const val ROW_HEIGHT_DP = 48f
    private const val ROW_PAD_H_DP = 14f
    private const val ICON_DP = 22f
    private const val TEXT_SP = 15f
    private const val ROW_CORNER_DP = 18f

    /** 删除一类的操作用红色。 */
    private val DANGER_LABELS =
        setOf(
            R.string.remove_system_shortcut_label,
            R.string.uninstall_drop_target_label,
            R.string.uninstall_private_system_shortcut_label,
        )

    private val LIGHT_BG = Color.rgb(255, 255, 255)
    private val DARK_BG = Color.rgb(36, 39, 44) // #24272C
    private val LIGHT_TEXT = Color.rgb(21, 23, 27)
    private val DARK_TEXT = Color.rgb(241, 242, 245)
    private val LIGHT_DANGER = Color.rgb(201, 39, 30) // #C9271E
    private val DARK_DANGER = Color.rgb(255, 140, 131) // #FF8C83
    private val LIGHT_DIVIDER = Color.argb(20, 21, 23, 27) // 0.08
    private val DARK_DIVIDER = Color.argb(26, 255, 255, 255) // 0.10
    private val LIGHT_PRESSED = Color.argb(26, 21, 23, 27)
    private val DARK_PRESSED = Color.argb(41, 255, 255, 255)

    @JvmStatic
    fun getBackgroundColor(context: Context): Int {
        val isNight =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return if (isNight) DARK_BG else LIGHT_BG
    }

    @JvmStatic
    fun getContainerWidthPx(container: View, defaultWidthPx: Int): Int {
        if (!ExtLauncherConfig.isLauncherStyleEnabled(container.context)) {
            return defaultWidthPx
        }
        return (WIDTH_DP * container.resources.displayMetrics.density).toInt()
    }

    @JvmStatic
    fun apply(container: ViewGroup) {
        val ctx = container.context
        if (!ExtLauncherConfig.isLauncherStyleEnabled(ctx)) return

        val density = ctx.resources.displayMetrics.density
        val isNight =
            (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val widthPx = (WIDTH_DP * density).toInt()

        val pad = (PAD_DP * density).toInt()
        container.setPadding(pad, pad, pad, pad)
        container.background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = CORNER_DP * density
                setColor(if (isNight) DARK_BG else LIGHT_BG)
            }
        container.elevation = 16f * density

        val dividerColor = if (isNight) DARK_DIVIDER else LIGHT_DIVIDER
        val dividerHeight = max(1, (0.5f * density).toInt())
        val rowHeight = (ROW_HEIGHT_DP * density).toInt()
        val rowPadH = (ROW_PAD_H_DP * density).toInt()
        val iconSize = (ICON_DP * density).toInt()
        val textColor = if (isNight) DARK_TEXT else LIGHT_TEXT
        val dangerColor = if (isNight) DARK_DANGER else LIGHT_DANGER

        // 统一每个分组容器及直属 DeepShortcutView 的行样式
        val groups = ArrayList<ViewGroup>()
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child is DeepShortcutView) {
                styleRow(
                    child,
                    widthPx,
                    rowHeight,
                    rowPadH,
                    iconSize,
                    textColor,
                    dangerColor,
                )
            } else if (child is ViewGroup) {
                child.background = null
                child.elevation = 0f
                groups.add(child)
                for (j in 0 until child.childCount) {
                    val row = child.getChildAt(j)
                    if (row is DeepShortcutView) {
                        styleRow(
                            row,
                            widthPx,
                            rowHeight,
                            rowPadH,
                            iconSize,
                            textColor,
                            dangerColor,
                        )
                    }
                }
            }
        }

        // 在分组间插入 0.5dp 细分隔线
        if (groups.size > 1 && container is LinearLayout) {
            container.showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
            container.dividerDrawable =
                InsetDrawable(
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setSize(0, dividerHeight)
                        setColor(dividerColor)
                    },
                    rowPadH,
                    pad,
                    rowPadH,
                    pad,
                )
        }
    }

    /** 按下时整行的圆角底色。 */
    private fun pressedBackground(row: View): RippleDrawable {
        val isNight =
            (row.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val mask =
            GradientDrawable().apply {
                cornerRadius = ROW_CORNER_DP * row.resources.displayMetrics.density
                setColor(Color.WHITE)
            }
        val color = if (isNight) DARK_PRESSED else LIGHT_PRESSED
        return RippleDrawable(ColorStateList.valueOf(color), null, mask)
    }

    private fun styleRow(
        row: DeepShortcutView,
        rowWidth: Int,
        rowHeight: Int,
        rowPadH: Int,
        iconSize: Int,
        textColor: Int,
        dangerColor: Int,
    ) {
        row.minimumHeight = rowHeight
        row.background = null
        row.elevation = 0f
        val rowLp = row.layoutParams
        if (rowLp != null && rowLp.width != rowWidth) {
            rowLp.width = rowWidth
            row.layoutParams = rowLp
        }

        val tag = row.tag
        // 按文案资源判断，类名在正式包里会被混淆
        val isDanger =
            when (tag) {
                is SystemShortcut<*> -> tag.mLabelResId in DANGER_LABELS
                is PopupData -> tag.labelResId in DANGER_LABELS
                else -> false
            }
        val color = if (isDanger) dangerColor else textColor

        val textView = row.findViewById<TextView>(R.id.bubble_text)
        if (textView != null) {
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
            textView.setTextColor(color)
            textView.typeface =
                Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 500, false)
            textView.background = pressedBackground(row)
            textView.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            textView.setPaddingRelative(rowPadH, 0, rowPadH + iconSize + rowPadH / 2, 0)
        }

        val iconView = row.findViewById<View>(R.id.icon)
        if (iconView != null) {
            val lp = iconView.layoutParams
            if (lp is android.widget.FrameLayout.LayoutParams) {
                lp.width = iconSize
                lp.height = iconSize
                lp.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                lp.marginStart = 0
                lp.marginEnd = rowPadH
                iconView.layoutParams = lp
            }
            iconView.backgroundTintList = ColorStateList.valueOf(color)
            if (iconView is ImageView) {
                iconView.imageTintList = ColorStateList.valueOf(color)
            }
        }
    }
}
