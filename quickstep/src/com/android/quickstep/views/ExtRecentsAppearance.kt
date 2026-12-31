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

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import com.android.launcher3.ext.ExtLauncherConfig
import java.util.WeakHashMap
import kotlin.math.max

/**
 * 最近任务底部操作栏外观（受 `ext_launcher_style` 开关控制）：
 * - 居中显示「分屏」「小窗」胶囊按钮 + 48dp 圆形「全部清除」按钮
 * - 距屏幕底部 40dp，按钮高 48dp，间距 12dp
 * - 半透明卡片底色（浅色 rgba(255,255,255,0.78) / 深色 rgba(44,48,56,0.80)）
 * - 开启时隐藏原生右侧「全部清除」与底部截图按钮；关闭时完整恢复原生
 */
object ExtRecentsAppearance {
    private const val BAR_HEIGHT_DP = 48f
    private const val BAR_BOTTOM_MARGIN_DP = 40f
    private const val NAV_CLEARANCE_DP = 8f
    private const val GAP_DP = 12f
    private const val HORIZ_PAD_DP = 20f
    private const val PRESSED_SCALE = 0.96f

    private val LIGHT_CARD = Color.argb(199, 255, 255, 255)
    private val DARK_CARD = Color.argb(204, 44, 48, 56)
    private val LIGHT_TEXT = Color.rgb(21, 23, 27)
    private val DARK_TEXT = Color.rgb(241, 242, 245)
    private val LIGHT_PRESSED = Color.argb(26, 21, 23, 27)
    private val DARK_PRESSED = Color.argb(41, 255, 255, 255)

    private data class SplitOriginalState(
        val background: Drawable?,
        val textColors: ColorStateList?,
        val compoundDrawableTintList: ColorStateList?,
        val paddingStart: Int,
        val paddingTop: Int,
        val paddingEnd: Int,
        val paddingBottom: Int,
        val minHeight: Int,
        val lpHeight: Int?,
        val marginStart: Int?,
        val stateListAnimator: StateListAnimator?,
    )

    private val origBarHeights = WeakHashMap<LinearLayout, Int>()
    private val origSplitStates = WeakHashMap<Button, SplitOriginalState>()

    @JvmStatic
    fun getBottomMarginPx(context: Context, bottomInsetPx: Int): Int {
        val density = context.resources.displayMetrics.density
        return max(
            (BAR_BOTTOM_MARGIN_DP * density).toInt(),
            bottomInsetPx + (NAV_CLEARANCE_DP * density).toInt(),
        )
    }

    /** 底部按钮连同下边距一共占多高。 */
    fun getActionsClaimedSpacePx(context: Context, bottomInsetPx: Int): Int =
        getBottomMarginPx(context, bottomInsetPx) +
            (BAR_HEIGHT_DP * context.resources.displayMetrics.density).toInt()

    @JvmStatic
    fun applyActionsBar(
        actionButtons: LinearLayout,
        screenshotButton: View?,
        splitButton: Button?,
        clearAllButton: ImageButton?,
        freeformButton: Button? = null,
    ) {
        val textButtons = listOfNotNull(splitButton, freeformButton)
        val ctx = actionButtons.context
        val enabled = ExtLauncherConfig.isLauncherStyleEnabled(ctx)
        if (!enabled) {
            origBarHeights[actionButtons]?.let { origHeight ->
                val barLp = actionButtons.layoutParams
                if (barLp is ViewGroup.MarginLayoutParams && barLp.height != origHeight) {
                    barLp.height = origHeight
                    actionButtons.layoutParams = barLp
                }
            }
            textButtons.forEach { btn ->
                origSplitStates[btn]?.let { orig ->
                    btn.background = orig.background
                    if (orig.textColors != null) {
                        btn.setTextColor(orig.textColors)
                    }
                    btn.compoundDrawableTintList = orig.compoundDrawableTintList
                    btn.setPaddingRelative(
                        orig.paddingStart,
                        orig.paddingTop,
                        orig.paddingEnd,
                        orig.paddingBottom,
                    )
                    btn.minHeight = orig.minHeight
                    btn.stateListAnimator = orig.stateListAnimator
                    val lp = btn.layoutParams as? ViewGroup.MarginLayoutParams
                    if (lp != null) {
                        if (orig.lpHeight != null) lp.height = orig.lpHeight
                        if (orig.marginStart != null) lp.marginStart = orig.marginStart
                        btn.layoutParams = lp
                    }
                }
            }
            screenshotButton?.visibility = View.VISIBLE
            clearAllButton?.visibility = View.GONE
            return
        }

        val density = ctx.resources.displayMetrics.density
        val isNight =
            (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val cardColor = if (isNight) DARK_CARD else LIGHT_CARD
        val textColor = if (isNight) DARK_TEXT else LIGHT_TEXT
        val heightPx = (BAR_HEIGHT_DP * density).toInt()
        val gapPx = (GAP_DP * density).toInt()
        val padH = (HORIZ_PAD_DP * density).toInt()

        val barLp = actionButtons.layoutParams
        if (barLp is ViewGroup.MarginLayoutParams) {
            if (!origBarHeights.containsKey(actionButtons)) {
                origBarHeights[actionButtons] = barLp.height
            }
            barLp.height = heightPx
            actionButtons.layoutParams = barLp
        }

        screenshotButton?.visibility = View.GONE

        for (button in textButtons) button.apply {
            if (!origSplitStates.containsKey(this)) {
                val lp = layoutParams as? ViewGroup.MarginLayoutParams
                origSplitStates[this] =
                    SplitOriginalState(
                        background = background,
                        textColors = textColors,
                        compoundDrawableTintList = compoundDrawableTintList,
                        paddingStart = paddingStart,
                        paddingTop = paddingTop,
                        paddingEnd = paddingEnd,
                        paddingBottom = paddingBottom,
                        minHeight = minHeight,
                        lpHeight = lp?.height,
                        marginStart = lp?.marginStart,
                        stateListAnimator = stateListAnimator,
                    )
            }
            minHeight = heightPx
            layoutParams =
                (layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    height = heightPx
                    marginStart = if (button === splitButton) 0 else gapPx
                } ?: layoutParams
            setPaddingRelative(padH, 0, padH, 0)
            setTextColor(textColor)
            compoundDrawableTintList = ColorStateList.valueOf(textColor)
            background = pressableBackground(cardColor, heightPx / 2f, isNight)
            stateListAnimator = pressAnimator()
        }

        clearAllButton?.apply {
            visibility = View.VISIBLE
            layoutParams =
                (layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    width = heightPx
                    height = heightPx
                    marginStart = gapPx
                } ?: layoutParams
            imageTintList = ColorStateList.valueOf(textColor)
            background = pressableBackground(cardColor, heightPx / 2f, isNight)
            stateListAnimator = pressAnimator()
        }
    }

    private fun pressableBackground(color: Int, radius: Float, isNight: Boolean): Drawable {
        val content =
            GradientDrawable().apply {
                cornerRadius = radius
                setColor(color)
            }
        val ripple = ColorStateList.valueOf(if (isNight) DARK_PRESSED else LIGHT_PRESSED)
        return RippleDrawable(ripple, content, null)
    }

    /** 按住时缩到 96%，松手弹回。 */
    private fun pressAnimator(): StateListAnimator {
        fun scaleTo(scale: Float, duration: Long) =
            ObjectAnimator.ofPropertyValuesHolder(
                    null as Any?,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, scale),
                )
                .setDuration(duration)
        return StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed), scaleTo(PRESSED_SCALE, 100L))
            addState(intArrayOf(), scaleTo(1f, 200L))
        }
    }

    @JvmStatic
    fun shouldHideSideClearAll(recentsView: View): Boolean {
        return ExtLauncherConfig.isLauncherStyleEnabled(recentsView.context)
    }
}
