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

package com.android.quickstep.views

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.android.launcher3.Utilities
import com.android.launcher3.ext.ExtLauncherConfig
import com.android.quickstep.util.RecentsOrientedState
import kotlin.math.hypot

/**
 * 最近任务卡片上方的应用图标和名称（受 `ext_launcher_style` 控制）。
 *
 * 沿用系统的 [IconAppChipView]：收起时去掉胶囊底色、移到卡片上方，点开后恢复成胶囊再展开菜单。
 * 只用于手机竖屏的单个应用卡片，分屏组合和横屏保持原样。
 */
object ExtRecentsHeader {
    private const val ICON_DP = 36f
    private const val ROW_HEIGHT_DP = 44f
    private const val CARD_GAP_DP = 10f
    private const val START_DP = 4f
    private const val TITLE_GAP_DP = 10f
    const val TITLE_SP = 16f

    private val LIGHT_TEXT = Color.rgb(21, 23, 27)
    private val DARK_TEXT = Color.rgb(241, 242, 245)

    fun shouldShow(
        taskView: TaskView,
        orientationState: RecentsOrientedState,
        isLargeScreen: Boolean,
    ): Boolean =
        taskView !is DesktopTaskView &&
            taskView.taskContainers.size == 1 &&
            orientationState.orientationHandler.isLayoutNaturalToLauncher &&
            !isLargeScreen &&
            ExtLauncherConfig.isLauncherStyleEnabled(taskView.context)

    /** 卡片上方要给标题留多高。 */
    fun reservedHeightPx(context: Context): Int =
        context.dp(ROW_HEIGHT_DP + CARD_GAP_DP).toInt()

    /** 收起状态下图标相对原尺寸的倍数。 */
    fun iconScale(context: Context, iconSizePx: Int): Float = context.dp(ICON_DP) / iconSizePx

    /** 名称要让开放大后的图标。[titleGapPx] 是原来图标和名称的间距。 */
    fun titleOffset(context: Context, iconSizePx: Int, titleGapPx: Int): Float =
        (context.dp(ICON_DP) - iconSizePx) / 2f + context.dp(TITLE_GAP_DP) - titleGapPx

    /** 图标中心原来在卡片内 [iconCenterPx] 处，移到卡片上方标题行的正中。 */
    fun offsetY(context: Context, iconCenterPx: Float): Float =
        -(iconCenterPx + context.dp(CARD_GAP_DP) + context.dp(ROW_HEIGHT_DP) / 2f)

    /** 图标左边原来离卡片 [iconStartPx]（按原尺寸算），移到标题行的起点。 */
    fun offsetX(context: Context, iconStartPx: Float, iconSizePx: Int): Float =
        context.dp(START_DP) - (iconStartPx - (context.dp(ICON_DP) - iconSizePx) / 2f)

    fun textColor(context: Context): Int {
        val isNight =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return if (isNight) DARK_TEXT else LIGHT_TEXT
    }

    fun typeface(): Typeface =
        Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 500, false)

    private fun Context.dp(value: Float): Float = value * resources.displayMetrics.density

    /**
     * 标题在卡片范围之外，收不到系统分发给卡片的触摸，由 [RecentsView] 转交过来。
     * 点当前卡片的标题打开菜单，点后面卡片的图标切换到那张卡片。
     */
    class TouchHandler(private val recentsView: RecentsView<*, *>) {
        private val slop = ViewConfiguration.get(recentsView.context).scaledTouchSlop
        private val points = FloatArray(4)
        private val bounds = RectF()
        private var target: IconAppChipView? = null
        private var targetTask: TaskView? = null
        private var downX = 0f
        private var downY = 0f

        /** 返回 true 表示这次触摸归标题处理。 */
        fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    clear()
                    if (recentsView.isHandlingTouch) return false
                    if (!findTarget(ev.x, ev.y)) return false
                    downX = ev.x
                    downY = ev.y
                    target?.setExtPressed(true)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (target == null) return false
                    if (
                        recentsView.isHandlingTouch ||
                            hypot(ev.x - downX, ev.y - downY) > slop
                    ) {
                        clear()
                        return false
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val icon = target ?: return false
                    val task = targetTask
                    clear()
                    if (task == null || task === recentsView.currentPageTaskView) {
                        icon.performClick()
                    } else {
                        recentsView.snapToPage(recentsView.indexOfChild(task))
                    }
                    return true
                }
                else -> {
                    val handled = target != null
                    clear()
                    return handled
                }
            }
        }

        private fun clear() {
            target?.setExtPressed(false)
            target = null
            targetTask = null
        }

        private fun findTarget(x: Float, y: Float): Boolean {
            val current = recentsView.currentPageTaskView
            if (current != null && hit(current, x, y)) return true
            for (i in 0 until recentsView.childCount) {
                val child = recentsView.getChildAt(i)
                if (child is TaskView && child !== current && hit(child, x, y)) return true
            }
            return false
        }

        private fun hit(taskView: TaskView, x: Float, y: Float): Boolean {
            val icon = taskView.getTaskIcons().firstOrNull()?.first ?: return false
            if (!icon.isExtHeader || !icon.isShown || taskView.alpha == 0f) return false
            points[0] = 0f
            points[1] = 0f
            points[2] = icon.getExtTouchWidth()
            points[3] = icon.height.toFloat()
            if (icon.isLayoutRtl) {
                points[0] = icon.width - points[2]
                points[2] = icon.width.toFloat()
            }
            Utilities.getDescendantCoordRelativeToAncestor(icon, recentsView, points, false)
            bounds.set(points[0], points[1], points[2], points[3])
            bounds.offset(-recentsView.scrollX.toFloat(), -recentsView.scrollY.toFloat())
            if (!bounds.contains(x, y)) return false
            target = icon
            targetTask = taskView
            return true
        }
    }
}
