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
import android.graphics.Rect
import com.android.launcher3.DeviceProfile
import com.android.launcher3.ext.ExtLauncherConfig
import com.android.quickstep.orientation.RecentsPagedOrientationHandler
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 堆叠样式下当前卡片的位置：靠右放，左边留出空间露出后面的卡片（受 `ext_recents_stack` 控制）。
 *
 * [com.android.quickstep.BaseContainerInterface.calculateTaskSize] 同时供最近任务界面和窗口动画使用，
 * 在那里接入，两边算出来的位置才一致。
 */
object ExtRecentsLayout {
    private const val CARD_SCALE = 0.7f
    private const val SIDE_MARGIN_DP = 24f
    private const val TOP_MARGIN_DP = 8f
    private const val BOTTOM_GAP_DP = 16f

    /** 不适用时返回 false，由调用方按原来的方式计算。 */
    @JvmStatic
    fun calculateTaskRect(
        context: Context,
        dp: DeviceProfile,
        outRect: Rect,
        orientationHandler: RecentsPagedOrientationHandler,
    ): Boolean {
        val properties = dp.deviceProperties
        val width = properties.widthPx
        val height = properties.heightPx
        if (
            properties.isLargeScreen ||
                width >= height ||
                !orientationHandler.isLayoutNaturalToLauncher ||
                !ExtLauncherConfig.isRecentsStackEnabled(context)
        ) {
            return false
        }

        val density = context.resources.displayMetrics.density
        val insets = dp.insets
        val hasExtStyle = ExtLauncherConfig.isLauncherStyleEnabled(context)
        val headerHeight = if (hasExtStyle) ExtRecentsHeader.reservedHeightPx(context) else 0
        val top = insets.top + (TOP_MARGIN_DP * density).roundToInt() + headerHeight
        val bottomSpace =
            if (hasExtStyle) {
                ExtRecentsAppearance.getActionsClaimedSpacePx(context, insets.bottom) +
                    (BOTTOM_GAP_DP * density).roundToInt()
            } else {
                dp.overviewActionsClaimedSpace
            }
        val availableHeight = height - top - bottomSpace
        if (availableHeight <= 0) return false

        val scale = min(CARD_SCALE, availableHeight / height.toFloat())
        val cardWidth = (width * scale).roundToInt()
        val cardHeight = (height * scale).roundToInt()
        val sideMargin = (SIDE_MARGIN_DP * density).roundToInt()
        // 系统是从左到右时，最近任务内部按从右到左排，旧卡片在左边
        val left =
            if (orientationHandler.getRecentsRtlSetting(context.resources)) {
                width - insets.right - sideMargin - cardWidth
            } else {
                insets.left + sideMargin
            }
        val cardTop = top + (availableHeight - cardHeight) / 2
        outRect.set(left, cardTop, left + cardWidth, cardTop + cardHeight)
        return true
    }
}
