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

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import kotlin.math.max
import kotlin.math.roundToInt

/** 堆叠样式下卡片的阴影和描边。[TaskView] 本身没有背景，所以轮廓要自己给。 */
class ExtRecentsCard(private val taskView: TaskView) {
    private val density = taskView.resources.displayMetrics.density
    private val bounds = Rect()
    private var cornerRadius = 0f
    private var applied = false

    private val cardOutline =
        object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                taskView.getThumbnailBounds(bounds)
                if (!bounds.isEmpty) outline.setRoundRect(bounds, cornerRadius)
            }
        }

    /** @param weight 0 为全屏，不显示；1 为停在最近任务里 */
    fun apply(weight: Float) {
        if (!applied) {
            applied = true
            taskView.outlineProvider = cardOutline
            taskView.outlineSpotShadowColor = SHADOW_COLOR
            taskView.outlineAmbientShadowColor = SHADOW_COLOR
        }
        val elevation = ELEVATION_DP * density * weight
        if (taskView.elevation != elevation) taskView.elevation = elevation

        val alpha = (weight * 255).roundToInt()
        taskView.taskContainers.forEach { container ->
            val content = container.taskContentView
            val stroke =
                content.foreground as? StrokeDrawable
                    ?: StrokeDrawable(strokeColor(), max(1, density.roundToInt())).also {
                        content.foreground = it
                    }
            if (stroke.cornerRadius != content.cornerRadius) {
                stroke.cornerRadius = content.cornerRadius
            }
            if (stroke.alpha != alpha) stroke.alpha = alpha
        }
        val radius = taskView.taskContainers.firstOrNull()?.taskContentView?.cornerRadius ?: 0f
        if (radius != cornerRadius) {
            cornerRadius = radius
            taskView.invalidateOutline()
        }
    }

    fun clear() {
        if (!applied) return
        applied = false
        taskView.elevation = 0f
        taskView.outlineProvider = ViewOutlineProvider.BACKGROUND
        taskView.outlineSpotShadowColor = Color.BLACK
        taskView.outlineAmbientShadowColor = Color.BLACK
        taskView.taskContainers.forEach { container ->
            if (container.taskContentView.foreground is StrokeDrawable) {
                container.taskContentView.foreground = null
            }
        }
    }

    private fun strokeColor(): Int {
        val isNight =
            (taskView.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return if (isNight) DARK_STROKE else LIGHT_STROKE
    }

    private class StrokeDrawable(color: Int, widthPx: Int) : GradientDrawable() {
        init {
            setStroke(widthPx, color)
        }
    }

    private companion object {
        const val ELEVATION_DP = 14f
        val SHADOW_COLOR = Color.argb(150, 0, 0, 0)
        val LIGHT_STROKE = Color.argb(15, 21, 23, 27)
        val DARK_STROKE = Color.argb(31, 255, 255, 255)
    }
}
