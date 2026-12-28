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

import android.animation.ValueAnimator
import android.graphics.Rect
import android.view.View
import android.view.animation.PathInterpolator
import com.android.launcher3.CellLayout
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.quickstep.SystemUiProxy
import com.android.systemui.shared.system.smartspace.ILauncherUnlockAnimationController
import java.lang.ref.WeakReference
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 解锁进桌面图标环状错峰落位控制器。
 *
 * 通过 Android 17 原生 ILauncherUnlockAnimationController 通道与 SystemUI 配合：
 * 按图标距屏幕中心距离分为 0..4 环错峰落位。仅在 ext_unlock_animation 开启时向
 * SystemUI 注册；关闭时立即解绑并复位，100% 回退原生解锁。
 */
class ExtLauncherUnlockController(launcher: QuickstepLauncher) :
    ILauncherUnlockAnimationController.Stub() {

    private val launcherRef = WeakReference(launcher)
    private val trackedTargets = ArrayList<Pair<View, Int>>()
    private val tmpRect = Rect()
    private var safetyResetRunnable: Runnable? = null
    private var registered = false

    fun syncRegistration() {
        val launcher = launcherRef.get() ?: return
        val wantRegister = ExtLauncherConfig.isUnlockAnimEnabled()
        if (wantRegister && !registered) {
            try {
                SystemUiProxy.INSTANCE.get(launcher)
                    .setLauncherUnlockAnimationController(launcher.componentName.className, this)
                registered = true
            } catch (_: Throwable) {
                registered = false
            }
        } else if (!wantRegister && registered) {
            unregister(launcher)
            resetAll()
        }
    }

    fun destroy() {
        val launcher = launcherRef.get()
        if (launcher != null && registered) {
            unregister(launcher)
        }
        resetAll()
        launcherRef.clear()
    }

    private fun unregister(launcher: QuickstepLauncher) {
        try {
            SystemUiProxy.INSTANCE.get(launcher).setLauncherUnlockAnimationController(null, null)
        } catch (_: Throwable) {
            // 忽略断开时的异常。
        }
        registered = false
    }

    override fun prepareForUnlock(
        animateSmartspace: Boolean,
        lockscreenSmartspaceBounds: Rect?,
        selectedPage: Int,
    ) {
        MAIN_EXECUTOR.execute {
            val launcher = launcherRef.get() ?: return@execute
            if (!ExtLauncherConfig.isUnlockAnimEnabled() || !ValueAnimator.areAnimatorsEnabled()) {
                return@execute
            }
            cancelSafetyReset()
            collectTargets(launcher)
            if (trackedTargets.isEmpty()) return@execute

            val density = launcher.resources.displayMetrics.density
            val baseOffsetY = START_TRANSLATION_Y_DP * density
            for ((view, ring) in trackedTargets) {
                view.animate().cancel()
                view.scaleX = START_SCALE
                view.scaleY = START_SCALE
                view.alpha = 0f
                view.translationY = baseOffsetY * (0.6f + 0.15f * ring)
            }

            // 兜底保护：若 SystemUI 异常中断未调 playUnlockAnimation，1.5 秒后自动复位防止桌面空白。
            val reset = Runnable { resetAll() }
            safetyResetRunnable = reset
            MAIN_EXECUTOR.handler.postDelayed(reset, SAFETY_RESET_DELAY_MS)
        }
    }

    override fun setUnlockAmount(amount: Float, forceIfAnimating: Boolean) {
        MAIN_EXECUTOR.execute {
            val launcher = launcherRef.get() ?: return@execute
            val clamped = amount.coerceIn(0f, 1f)
            if (clamped >= 0.999f) {
                cancelSafetyReset()
                resetAll()
                return@execute
            }
            if (trackedTargets.isEmpty()) {
                collectTargets(launcher)
            }
            val density = launcher.resources.displayMetrics.density
            val baseOffsetY = START_TRANSLATION_Y_DP * density
            for ((view, ring) in trackedTargets) {
                if (forceIfAnimating) {
                    view.animate().cancel()
                }
                val startY = baseOffsetY * (0.6f + 0.15f * ring)
                val s = START_SCALE + (1f - START_SCALE) * clamped
                view.scaleX = s
                view.scaleY = s
                view.alpha = clamped
                view.translationY = startY * (1f - clamped)
            }
        }
    }

    override fun playUnlockAnimation(unlocked: Boolean, duration: Long, startDelay: Long) {
        MAIN_EXECUTOR.execute {
            cancelSafetyReset()
            val launcher = launcherRef.get()
            if (launcher == null || !unlocked || !ValueAnimator.areAnimatorsEnabled()) {
                resetAll()
                return@execute
            }
            if (trackedTargets.isEmpty()) {
                collectTargets(launcher)
            }
            if (trackedTargets.isEmpty()) return@execute

            val safeDuration = max(MIN_ICON_DURATION_MS, duration)
            val lastIndex = trackedTargets.lastIndex
            for ((index, pair) in trackedTargets.withIndex()) {
                val (view, ring) = pair
                val ringDelay = min(MAX_RING_DELAY_MS, ring * RING_STAGGER_MS)
                val iconDuration = max(MIN_ICON_DURATION_MS, safeDuration - ringDelay)
                view.animate().cancel()
                val anim =
                    view
                        .animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(max(0L, startDelay) + ringDelay)
                        .setDuration(iconDuration)
                        .setInterpolator(SETTLE_INTERPOLATOR)
                if (index == lastIndex) {
                    anim.withEndAction { resetAll() }
                }
                anim.start()
            }
        }
    }

    override fun setSmartspaceSelectedPage(selectedPage: Int) {
        // 不干扰原生 Smartspace。
    }

    override fun setSmartspaceVisibility(visibility: Int) {
        // 不干扰原生 Smartspace。
    }

    override fun dispatchSmartspaceStateToSysui() {
        // 不干扰原生 Smartspace。
    }

    private fun collectTargets(launcher: QuickstepLauncher) {
        trackedTargets.clear()
        val workspace = launcher.workspace ?: return
        val dm = launcher.resources.displayMetrics
        val centerX = dm.widthPixels / 2f
        val centerY = dm.heightPixels / 2f

        val rawViews = ArrayList<Pair<View, Float>>()
        val currentPage = workspace.currentPage
        val pageView = workspace.getPageAt(currentPage)
        if (pageView is CellLayout) {
            addContainerChildren(pageView.shortcutsAndWidgets, centerX, centerY, rawViews)
        }
        launcher.hotseat?.let { hotseat ->
            addContainerChildren(hotseat.shortcutsAndWidgets, centerX, centerY, rawViews)
        }
        if (rawViews.isEmpty()) return

        rawViews.sortBy { it.second }
        val maxDist = max(1f, rawViews.last().second)
        for ((view, dist) in rawViews) {
            val ring = ((dist / maxDist) * 4f).toInt().coerceIn(0, 4)
            trackedTargets.add(view to ring)
        }
    }

    private fun addContainerChildren(
        container: View?,
        centerX: Float,
        centerY: Float,
        out: MutableList<Pair<View, Float>>,
    ) {
        if (container !is android.view.ViewGroup) return
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i) ?: continue
            if (child.visibility != View.VISIBLE) continue
            child.getGlobalVisibleRect(tmpRect)
            val dx = tmpRect.exactCenterX() - centerX
            val dy = tmpRect.exactCenterY() - centerY
            out.add(child to hypot(dx, dy))
        }
    }

    private fun cancelSafetyReset() {
        safetyResetRunnable?.let { MAIN_EXECUTOR.handler.removeCallbacks(it) }
        safetyResetRunnable = null
    }

    private fun resetAll() {
        cancelSafetyReset()
        for ((view, _) in trackedTargets) {
            view.animate().cancel()
            view.scaleX = 1f
            view.scaleY = 1f
            view.alpha = 1f
            view.translationY = 0f
        }
        trackedTargets.clear()
    }

    companion object {
        private const val START_SCALE = 0.86f
        private const val START_TRANSLATION_Y_DP = 24f
        private const val RING_STAGGER_MS = 28L
        private const val MAX_RING_DELAY_MS = 140L
        private const val MIN_ICON_DURATION_MS = 220L
        private const val SAFETY_RESET_DELAY_MS = 1500L

        private val SETTLE_INTERPOLATOR = PathInterpolator(0.18f, 0.92f, 0.16f, 1.0f)
    }
}
