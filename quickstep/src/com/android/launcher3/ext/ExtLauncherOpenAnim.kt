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

package com.android.launcher3.ext

import android.view.animation.Interpolator
import android.view.animation.PathInterpolator

/**
 * 桌面打开应用动画与返回桌面时长修复参数。
 *
 * 对应视觉规范中的展开/收起曲线：开应用桌面缩至 92% 且不加模糊，支持途中打断；
 * 返回桌面修复原生 ScalingWorkspaceRevealAnim 与任务栏慢速返桌的 1 秒写死时长。
 */
object ExtLauncherOpenAnim {
    const val OPEN_DURATION_MS = 440L
    const val OPEN_CONTENT_DURATION_MS = 400L
    const val OPEN_WORKSPACE_SCALE = 0.92f
    const val OPEN_WORKSPACE_ALPHA = 0.72f

    const val RETURN_SCALE_DURATION_MS = 380L
    const val RETURN_FADE_DURATION_MS = 140L
    const val RETURN_MIN_SIZE = 0.92f
    const val TASKBAR_TO_HOME_FAST_MS = 380

    @JvmField
    val OPEN_INTERPOLATOR: Interpolator = PathInterpolator(0.18f, 0.90f, 0.16f, 1.0f)

    @JvmField
    val OPEN_X_INTERPOLATOR: Interpolator = PathInterpolator(0.16f, 0.92f, 0.18f, 1.0f)

    @JvmField
    val RETURN_INTERPOLATOR: Interpolator = PathInterpolator(0.20f, 0.90f, 0.16f, 1.0f)
}
