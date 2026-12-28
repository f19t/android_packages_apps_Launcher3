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

import android.graphics.Color
import com.android.launcher3.ext.ExtLauncherConfig
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * 最近任务 iOS 风格堆叠算法。
 *
 * 参考 crDroid 17.0 的 RecentsStyle.java（Apache 2.0）堆叠思路，并严格采用本 ROM
 * 视觉规范中的参数（与 docs/效果图/桌面.html 的 stack(d) 一致）。
 */
object ExtRecentsStack {
    private const val SQUISH = 0.10f
    private const val MIN_SCALE = 0.94f
    private const val DEPTH_SCALE = 0.08f
    private const val MAX_DIM = 0.14f

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    @JvmStatic
    fun apply(recentsView: RecentsView<*, *>) {
        val enabled =
            ExtLauncherConfig.isRecentsStackEnabled() &&
                !recentsView.showAsGrid() &&
                recentsView.pageCount > 0

        if (!enabled) {
            resetAll(recentsView)
            return
        }

        val overviewWeight = (1f - recentsView.mFullscreenProgress).coerceIn(0f, 1f)
        val scroll = recentsView.pagedOrientationHandler.getPrimaryScroll(recentsView)
        val lastTaskWidth = recentsView.lastComputedTaskSize.width().toFloat()
        val pageSpacing = recentsView.pageSpacing.toFloat()
        val isRtl = recentsView.isRtl

        for (i in 0 until recentsView.childCount) {
            val child = recentsView.getChildAt(i)
            if (child !is TaskView || child is DesktopTaskView) continue

            val cardWidth =
                max(1f, if (lastTaskWidth > 0f) lastTaskWidth else child.measuredWidth.toFloat())
            val step = max(1f, cardWidth + pageSpacing)
            val pageScroll = recentsView.getScrollForPage(i)
            // LTR 系统下 RecentsView 内部使用 RTL 布局，旧卡片位于左侧（pageScroll < scroll）。
            val rawDelta = if (isRtl) (scroll - pageScroll) else (pageScroll - scroll)
            val d = rawDelta / step
            val absD = abs(d)

            var scale = 1f - (1f - MIN_SCALE) * smooth(absD)
            var pull = 0f
            var dim = 0f
            if (d > 0f) {
                val dist = d * step
                val excess = max(0f, dist - cardWidth * 0.10f)
                val squish = cardWidth * SQUISH
                pull = excess - squish * ln(1f + excess / squish)
                val depth = smooth(excess / (cardWidth * 1.5f))
                scale *= (1f - depth * DEPTH_SCALE)
                dim = MAX_DIM * depth
            }

            pull *= overviewWeight
            val finalScale = 1f - (1f - scale) * overviewWeight
            val finalDim = dim * overviewWeight

            child.extStackTranslationX = if (isRtl) pull else -pull
            child.extStackScale = finalScale
            child.translationZ =
                if (d > 0f) {
                    -d * 2f * overviewWeight
                } else {
                    (1f - min(1f, absD)) * 2f * overviewWeight
                }
            if (child.modalness == 0f) {
                child.setColorTint(finalDim, Color.BLACK)
            }
            val headerAlpha =
                if (d > 0f) {
                    val target = max(0f, 1f - max(0f, d - 1f) * 3f)
                    1f - (1f - target) * overviewWeight
                } else {
                    1f
                }
            child.setExtStackHeaderAlpha(headerAlpha)
            child.extStackApplied = true
        }
    }

    private fun resetAll(recentsView: RecentsView<*, *>) {
        for (i in 0 until recentsView.childCount) {
            val child = recentsView.getChildAt(i)
            if (child !is TaskView || !child.extStackApplied) continue
            child.extStackTranslationX = 0f
            child.extStackScale = 1f
            child.translationZ = 0f
            child.setExtStackHeaderAlpha(1f)
            if (child.modalness == 0f) {
                child.setColorTint(0f, Color.BLACK)
            }
            child.extStackApplied = false
        }
    }
}
