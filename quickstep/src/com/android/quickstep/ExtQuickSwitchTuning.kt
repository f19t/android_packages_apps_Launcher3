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

package com.android.quickstep

import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator

/**
 * 底部小白条横滑快切微调参数与越阈触感。
 *
 * 手机端横滑快切时叠加 4.5% 呼吸微缩、柔和落位曲线与收紧时长 [240, 380]ms。
 */
object ExtQuickSwitchTuning {
    const val PHONE_MAX_SCALE_PROGRESS = 0.045f
    private const val MIN_SETTLE_DURATION_MS = 240L
    private const val MAX_SETTLE_DURATION_MS = 380L

    @JvmField
    val SETTLE_INTERPOLATOR: Interpolator = PathInterpolator(0.20f, 0.90f, 0.16f, 1.0f)

    @JvmStatic
    fun adjustSettleDuration(stockDurationMs: Long): Long =
        stockDurationMs.coerceIn(MIN_SETTLE_DURATION_MS, MAX_SETTLE_DURATION_MS)

    @JvmStatic
    fun performThresholdHaptic(view: View?) {
        if (view == null) return
        try {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } catch (_: Throwable) {
            // 忽略异常。
        }
    }
}
