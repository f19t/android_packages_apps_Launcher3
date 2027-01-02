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

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.graphics.Color
import android.view.View
import android.view.animation.Interpolator
import com.android.app.animation.Interpolators.OVERSHOOT_1_2
import com.android.launcher3.Launcher
import com.android.launcher3.anim.AnimatedFloat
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
    private const val TITLE_FADE_RATE = 2f
    private const val Z_STEP_PX = 2f
    private const val MAX_Z_DEPTH = 10f

    /** 进入最近任务时，每往后一张晚多少才开始展开。 */
    private const val ENTER_LAG = 0.35f
    private const val MAX_ENTER_LAG_DEPTH = 3f
    private const val ACTIONS_ENTER_START = 0.5f
    private const val WORKSPACE_ENTER_END = 0.45f

    private val workspaceEnterFadeInterpolator =
        Interpolator { progress ->
            OVERSHOOT_1_2.getInterpolation(
                    (progress / WORKSPACE_ENTER_END).coerceIn(0f, 1f)
                )
                .coerceIn(0f, 1f)
        }

    /** 当前卡片后面最多有几张看得见。 */
    const val VISIBLE_BEHIND = 3

    /** 划掉的卡片移出自身高度的这个比例后，其余卡片就开始补位。 */
    const val REFLOW_START_FRACTION = 0.3f

    /** 全部清除时，前一张移出总距离的这个比例后，下一张开始飞出。 */
    const val CLEAR_ALL_STAGGER_FRACTION = 0.1f

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    @JvmStatic
    fun isActive(recentsView: RecentsView<*, *>): Boolean =
        ExtLauncherConfig.isRecentsStackEnabled() &&
            !recentsView.showAsGrid() &&
            recentsView.pagedOrientationHandler.isLayoutNaturalToLauncher &&
            recentsView.pageCount > 0

    @JvmStatic
    fun shouldUseBackgroundScrim(launcher: Launcher): Boolean {
        val deviceProperties = launcher.deviceProfile.deviceProperties
        return ExtLauncherConfig.isRecentsStackEnabled(launcher) &&
            deviceProperties.isPhone &&
            !deviceProperties.isLandscape &&
            !launcher.areDesktopTasksVisible()
    }

    @JvmStatic
    fun getWorkspaceEnterFadeInterpolator(): Interpolator = workspaceEnterFadeInterpolator

    /** 堆叠时后面的几张也露在外面，不能只算相邻的一张。 */
    @JvmStatic
    fun isCardVisible(recentsView: RecentsView<*, *>, taskView: TaskView): Boolean {
        val index = recentsView.indexOfChild(taskView)
        return index >= 0 && (index - recentsView.nextPage) in -1..VISIBLE_BEHIND
    }

    @JvmStatic
    fun apply(recentsView: RecentsView<*, *>) {
        if (!isActive(recentsView)) {
            resetAll(recentsView)
            return
        }

        val overviewWeight = (1f - recentsView.mFullscreenProgress).coerceIn(0f, 1f)
        val scroll = recentsView.pagedOrientationHandler.getPrimaryScroll(recentsView)
        val lastTaskWidth = recentsView.lastComputedTaskSize.width().toFloat()
        val pageSpacing = recentsView.pageSpacing.toFloat()
        val isRtl = recentsView.isRtl
        val adjacentOffset: Float = RecentsView.ADJACENT_PAGE_HORIZONTAL_OFFSET.get(recentsView)
        val entered = 1f - adjacentOffset.coerceIn(0f, 1f)
        recentsView.actionsView.setExtEnterAlpha(
            ((entered - ACTIONS_ENTER_START) / (1f - ACTIONS_ENTER_START)).coerceIn(0f, 1f)
        )

        for (i in 0 until recentsView.childCount) {
            val child = recentsView.getChildAt(i)
            if (child !is TaskView || child is DesktopTaskView) continue

            val cardWidth =
                max(1f, if (lastTaskWidth > 0f) lastTaskWidth else child.measuredWidth.toFloat())
            val step = max(1f, cardWidth + pageSpacing)
            val pageScroll = recentsView.getScrollForPage(i)
            // 划掉一张后，其余卡片靠这个平移补位；算进深度里，补位过程才会沿着堆叠的轨迹走
            val reflow = child.extDismissTranslationX
            // LTR 系统下 RecentsView 内部使用 RTL 布局，旧卡片位于左侧（pageScroll < scroll）。
            val rawDelta =
                if (isRtl) (scroll - pageScroll) - reflow else (pageScroll - scroll) + reflow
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
            var translationX = if (isRtl) pull else -pull
            if (d > 0f && adjacentOffset > 0f) {
                // 进入时从屏幕外逐张展开。系统给后面所有卡片加的是同一个平移（offset 从 1 到 0），
                // 这里让越靠后的越晚开始；offset 为 1 时仍然全部在屏幕外
                val lagDepth = (d - 1f).coerceIn(0f, MAX_ENTER_LAG_DEPTH)
                val hidden = min(1f, adjacentOffset * (1f + ENTER_LAG * lagDepth))
                val fullOffset = child.extOffsetTranslationX / adjacentOffset
                translationX =
                    translationX * (1f - hidden) + fullOffset * (hidden - adjacentOffset)
            }

            child.extStackTranslationX = translationX
            child.extStackScale = finalScale
            child.translationZ =
                if (d > 0f) {
                    -min(d, MAX_Z_DEPTH) * Z_STEP_PX * overviewWeight
                } else {
                    (1f - min(1f, absD)) * Z_STEP_PX * overviewWeight
                }
            child.setExtStackDim(finalDim, Color.BLACK)
            val headerAlpha =
                if (d > 0f) {
                    val target = max(0f, 1f - max(0f, d - 1f) * 3f)
                    1f - (1f - target) * overviewWeight
                } else {
                    1f
                }
            // 名称只在最前面的卡片上显示，图标到第二张为止
            val titleAlpha =
                if (d > 0f) 1f - min(1f, d * TITLE_FADE_RATE) * overviewWeight else 1f
            child.setExtStackHeaderAlpha(headerAlpha, titleAlpha)
            child.extCard.apply(overviewWeight)
            child.extStackApplied = true
            if (child.isRunningTask) syncLiveTile(recentsView, translationX, finalScale)
        }
    }

    /** 正在运行的应用显示的是真实窗口，要和卡片用同样的位置和大小。 */
    private fun syncLiveTile(recentsView: RecentsView<*, *>, translationX: Float, scale: Float) {
        recentsView.runActionOnRemoteHandles { handle ->
            handle.taskViewSimulator.extStackTranslation.value = translationX
            handle.taskViewSimulator.extStackScale.value = scale
        }
    }

    /**
     * 点开后面的卡片时，压在它上面的卡片往旧卡片的反方向滑出屏幕。被点开的窗口从堆叠里的位置直接放大，
     * 见 `TaskViewUtils.initTaskViewSimulatorsForRemoteTargetHandles`。
     */
    @JvmStatic
    fun addSideLaunchAnimation(
        recentsView: RecentsView<*, *>,
        launchingTaskView: TaskView,
        anim: AnimatorSet,
    ) {
        val launchingIndex = recentsView.indexOfChild(launchingTaskView)
        val distance = if (recentsView.isRtl) recentsView.width else -recentsView.width
        for (i in 0 until launchingIndex) {
            val child = recentsView.getChildAt(i)
            if (child !is TaskView || !isCardVisible(recentsView, child)) continue
            anim.play(
                ObjectAnimator.ofFloat(child, View.TRANSLATION_X, child.translationX + distance)
            )
            if (!child.isRunningTask) continue
            recentsView.runActionOnRemoteHandles { handle ->
                val translation = handle.taskViewSimulator.taskPrimaryTranslation
                anim.play(
                    ObjectAnimator.ofFloat(
                        translation,
                        AnimatedFloat.VALUE,
                        translation.value + distance,
                    )
                )
            }
        }
    }

    private fun resetAll(recentsView: RecentsView<*, *>) {
        recentsView.actionsView.setExtEnterAlpha(1f)
        for (i in 0 until recentsView.childCount) {
            val child = recentsView.getChildAt(i)
            if (child !is TaskView) continue
            child.extCard.clear()
            if (!child.extStackApplied) continue
            child.extStackTranslationX = 0f
            child.extStackScale = 1f
            child.translationZ = 0f
            child.setExtStackHeaderAlpha(1f, 1f)
            child.setExtStackDim(0f, Color.BLACK)
            child.extStackApplied = false
            if (child.isRunningTask) syncLiveTile(recentsView, 0f, 1f)
        }
    }
}
