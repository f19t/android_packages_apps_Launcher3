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
import android.animation.ValueAnimator
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.View
import android.view.WindowManager
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherAnimUtils.HOTSEAT_SCALE_PROPERTY_FACTORY
import com.android.launcher3.LauncherAnimUtils.SCALE_INDEX_FOLDER_ANIM
import com.android.launcher3.LauncherAnimUtils.WORKSPACE_SCALE_PROPERTY_FACTORY
import com.android.launcher3.ext.ExtLauncherConfig

/**
 * 文件夹展开动画与桌面联动参数。
 *
 * - `ext_folder_anim`：展开 400ms / 收起 320ms，桌面与常驻栏联动缩至 94%，名称在展开 80% 后淡入。
 * - `ext_launcher_style`：展开时背后的桌面和壁纸一起模糊，并盖一层遮罩色。
 */
object ExtFolderAnimation {
    const val OPEN_DURATION_MS = 400
    const val CLOSE_DURATION_MS = 320
    const val WORKSPACE_TARGET_SCALE = 0.94f
    const val NAME_DELAY_FRACTION = 0.80f

    private const val BLUR_RADIUS_DP = 20f
    /** BaseDepthControllerImpl 在 0.3 处达到最大模糊 30dp，20dp 对应 0.2。 */
    private const val WALLPAPER_DEPTH = 0.2f
    private const val LIGHT_SCRIM = 0xECEFF5
    private const val DARK_SCRIM = 0x08090C
    private const val LIGHT_SCRIM_ALPHA = 0.58f
    private const val DARK_SCRIM_ALPHA = 0.56f
    /** 系统停用模糊时加深遮罩，保证文字清楚。 */
    private const val NO_BLUR_SCRIM_ALPHA = 0.92f

    @JvmField
    val OPEN_INTERPOLATOR: Interpolator = PathInterpolator(0.18f, 0.90f, 0.16f, 1.0f)

    @JvmField
    val CLOSE_INTERPOLATOR: Interpolator = PathInterpolator(0.22f, 0.92f, 0.18f, 1.0f)

    /** 桌面因文件夹展开而缩小的比例。 */
    private var desktopScale = 1f

    /** 背景模糊当前的程度，以及是哪个文件夹打开的。 */
    private var backdropProgress = 0f
    private var backdropOwner: Folder? = null

    @JvmStatic
    fun getInterpolator(isOpening: Boolean): Interpolator =
        if (isOpening) OPEN_INTERPOLATOR else CLOSE_INTERPOLATOR

    /** 是否改用 [FolderAnimationManager]。原生的弹簧动画自带黑色遮罩和桌面缩放，与这里的冲突。 */
    @JvmStatic
    fun isActive(): Boolean =
        ExtLauncherConfig.isFolderAnimEnabled() || ExtLauncherConfig.isLauncherStyleEnabled()

    private fun launcherOf(folder: Folder): Launcher? =
        folder.mActivityContext as? Launcher

    /** 临时还原桌面缩放，用来取图标的真实位置。返回原来的缩放，之后要调用 [endMeasure]。 */
    @JvmStatic
    fun beginMeasure(folder: Folder): Float {
        if (!isActive()) return 1f
        val launcher = launcherOf(folder) ?: return 1f
        val scale = desktopScale
        if (scale != 1f) setScale(launcher, 1f)
        return scale
    }

    @JvmStatic
    fun endMeasure(folder: Folder, scale: Float) {
        if (scale == 1f) return
        val launcher = launcherOf(folder) ?: return
        setScale(launcher, scale)
    }

    /** 把桌面的缩放和背景模糊加进展开、收起动画。 */
    @JvmStatic
    fun attachDesktop(
        folder: Folder,
        isOpening: Boolean,
        animSet: AnimatorSet,
        durationMs: Int,
    ) {
        val launcher = launcherOf(folder) ?: return
        if (ExtLauncherConfig.isFolderAnimEnabled()) {
            attachScale(launcher, isOpening, animSet, durationMs)
        }
        if (ExtLauncherConfig.isLauncherStyleEnabled() || backdropOwner === folder) {
            attachBackdrop(launcher, folder, isOpening, animSet, durationMs)
        }
    }

    private fun attachScale(
        launcher: Launcher,
        isOpening: Boolean,
        animSet: AnimatorSet,
        durationMs: Int,
    ) {
        val workspace = launcher.workspace ?: return
        // 常驻栏绕桌面的中心缩放，两者看起来是一个整体
        launcher.hotseat?.let { workspace.setPivotToScaleWithSelf(it) }
        animSet.play(
            ValueAnimator.ofFloat(desktopScale, if (isOpening) WORKSPACE_TARGET_SCALE else 1f)
                .apply {
                    duration = durationMs.toLong()
                    addUpdateListener { setScale(launcher, it.animatedValue as Float) }
                }
        )
        if (!isOpening) {
            animSet.addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        setScale(launcher, 1f)
                    }
                }
            )
        }
    }

    private fun attachBackdrop(
        launcher: Launcher,
        folder: Folder,
        isOpening: Boolean,
        animSet: AnimatorSet,
        durationMs: Int,
    ) {
        if (isOpening) backdropOwner = folder
        val blurEnabled =
            launcher.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
        animSet.play(
            ValueAnimator.ofFloat(backdropProgress, if (isOpening) 1f else 0f).apply {
                duration = durationMs.toLong()
                addUpdateListener {
                    if (backdropOwner === folder) {
                        applyBackdrop(launcher, it.animatedValue as Float, blurEnabled)
                    }
                }
            }
        )
    }

    private fun applyBackdrop(launcher: Launcher, progress: Float, blurEnabled: Boolean) {
        backdropProgress = progress
        val isNight =
            (launcher.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val maxAlpha =
            when {
                !blurEnabled -> NO_BLUR_SCRIM_ALPHA
                isNight -> DARK_SCRIM_ALPHA
                else -> LIGHT_SCRIM_ALPHA
            }
        val alpha = (255 * maxAlpha * progress.coerceIn(0f, 1f)).toInt()
        launcher.scrimView?.setBackgroundColor(
            if (alpha == 0) Color.TRANSPARENT
            else (alpha shl 24) or (if (isNight) DARK_SCRIM else LIGHT_SCRIM)
        )

        // 改壁纸深度时，LauncherDepthController 会清掉桌面上的模糊，所以要先改它
        launcher.depthController?.widgetDepth?.value =
            if (blurEnabled) WALLPAPER_DEPTH * progress.coerceIn(0f, 1f) else 0f
        val radius = BLUR_RADIUS_DP * launcher.resources.displayMetrics.density * progress
        val effect =
            if (blurEnabled && radius >= 1f) {
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)
            } else {
                null
            }
        for (view in blurTargets(launcher)) view.setRenderEffect(effect)
    }

    private fun blurTargets(launcher: Launcher): List<View> =
        launcher.depthBlurTargets + listOfNotNull(launcher.workspace?.pageIndicator as? View)

    /** 文件夹关掉后把桌面恢复原样。没有动过时什么也不做。 */
    @JvmStatic
    fun resetDesktop(folder: Folder) {
        val launcher = launcherOf(folder) ?: return
        if (desktopScale != 1f) setScale(launcher, 1f)
        if (backdropOwner === folder) {
            applyBackdrop(launcher, 0f, false)
            backdropOwner = null
        }
    }

    /** 只改文件夹动画自己的那一份缩放，编辑桌面等状态的缩放不受影响。 */
    private fun setScale(launcher: Launcher, scale: Float) {
        desktopScale = scale
        launcher.workspace?.let {
            WORKSPACE_SCALE_PROPERTY_FACTORY.get(SCALE_INDEX_FOLDER_ANIM).set(it, scale)
        }
        launcher.hotseat?.let {
            HOTSEAT_SCALE_PROPERTY_FACTORY.get(SCALE_INDEX_FOLDER_ANIM).set(it, scale)
        }
    }
}
