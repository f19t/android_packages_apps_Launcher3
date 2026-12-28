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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import com.android.launcher3.Launcher

/**
 * 文件夹展开动画与桌面联动参数。
 *
 * 展开 400ms / 收起 320ms，桌面与常驻栏联动缩至 94%，名称在展开 80% 后淡入。
 */
object ExtFolderAnimation {
    const val OPEN_DURATION_MS = 400
    const val CLOSE_DURATION_MS = 320
    const val WORKSPACE_TARGET_SCALE = 0.94f
    const val NAME_DELAY_FRACTION = 0.80f

    @JvmField
    val OPEN_INTERPOLATOR: Interpolator = PathInterpolator(0.18f, 0.90f, 0.16f, 1.0f)

    @JvmField
    val CLOSE_INTERPOLATOR: Interpolator = PathInterpolator(0.22f, 0.92f, 0.18f, 1.0f)

    @JvmStatic
    fun getInterpolator(isOpening: Boolean): Interpolator =
        if (isOpening) OPEN_INTERPOLATOR else CLOSE_INTERPOLATOR

    @JvmStatic
    fun attachWorkspaceScale(
        folder: Folder,
        isOpening: Boolean,
        animSet: AnimatorSet,
        durationMs: Int,
    ) {
        val launcher =
            try {
                Launcher.getLauncher(folder.context)
            } catch (_: Throwable) {
                return
            }
        val workspace: View = launcher.workspace ?: return
        val hotseat: View? = launcher.hotseat
        val targetScale = if (isOpening) WORKSPACE_TARGET_SCALE else 1f
        val interpolator = getInterpolator(isOpening)

        val targets = if (hotseat != null) listOf(workspace, hotseat) else listOf(workspace)
        for (view in targets) {
            val sx =
                ObjectAnimator.ofFloat(view, View.SCALE_X, view.scaleX, targetScale).apply {
                    duration = durationMs.toLong()
                    this.interpolator = interpolator
                }
            val sy =
                ObjectAnimator.ofFloat(view, View.SCALE_Y, view.scaleY, targetScale).apply {
                    duration = durationMs.toLong()
                    this.interpolator = interpolator
                }
            animSet.play(sx)
            animSet.play(sy)
        }

        if (!isOpening) {
            animSet.addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        resetViews(targets)
                    }

                    override fun onAnimationCancel(animation: Animator) {
                        resetViews(targets)
                    }
                }
            )
        }
    }

    @JvmStatic
    fun resetWorkspaceScale(folder: Folder) {
        val launcher =
            try {
                Launcher.getLauncher(folder.context)
            } catch (_: Throwable) {
                return
            }
        val targets = listOfNotNull<View>(launcher.workspace, launcher.hotseat)
        resetViews(targets)
    }

    private fun resetViews(views: List<View>) {
        for (view in views) {
            if (view.scaleX != 1f) view.scaleX = 1f
            if (view.scaleY != 1f) view.scaleY = 1f
        }
    }
}
