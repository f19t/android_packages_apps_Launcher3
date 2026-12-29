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

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import com.android.launcher3.DeviceProfile
import com.android.launcher3.ext.ExtLauncherConfig

/**
 * 文件夹展开外观（受 `ext_launcher_style` 开关控制）：
 * - 圆角 32dp 半透明卡片（浅色 rgba(255,255,255,0.78) / 深色 rgba(44,48,56,0.80)）
 * - 内边距：上 26dp、左右 14dp、下 20dp
 * - 名称 26sp / 600 字重居中显示
 * - 分页强制 3×3
 *
 * 开关关闭时完整恢复默认样式。
 */
object ExtFolderAppearance {
    private const val CARD_CORNER_DP = 32f
    private const val PAD_TOP_DP = 26f
    private const val PAD_HORIZ_DP = 14f
    private const val PAD_BOTTOM_DP = 20f
    private const val TITLE_SP = 26f

    private val LIGHT_CARD_COLOR = Color.argb(199, 255, 255, 255) // 0.78
    private val DARK_CARD_COLOR = Color.argb(204, 44, 48, 56) // 0.80
    private val LIGHT_TEXT_COLOR = Color.rgb(21, 23, 27) // #15171B
    private val DARK_TEXT_COLOR = Color.rgb(241, 242, 245) // #F1F2F5

    @JvmStatic
    fun apply(folder: Folder, content: FolderPagedView, folderName: FolderNameEditText) {
        val ctx = folder.context
        if (!ExtLauncherConfig.isLauncherStyleEnabled(ctx)) return

        val dm = ctx.resources.displayMetrics
        val density = dm.density
        val isNight =
            (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

        val bg = folder.background
        if (bg is GradientDrawable) {
            bg.shape = GradientDrawable.RECTANGLE
            bg.cornerRadius = CARD_CORNER_DP * density
            bg.setColor(if (isNight) DARK_CARD_COLOR else LIGHT_CARD_COLOR)
        }

        val padH = (PAD_HORIZ_DP * density).toInt()
        val padTop = (PAD_TOP_DP * density).toInt()
        val padBottom = (PAD_BOTTOM_DP * density).toInt()
        content.setPadding(padH, padTop, padH, padBottom)

        folderName.gravity = Gravity.CENTER
        folderName.setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
        folderName.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        folderName.setTextColor(if (isNight) DARK_TEXT_COLOR else LIGHT_TEXT_COLOR)
    }

    @JvmStatic
    fun createOrganizerIfStyled(profile: DeviceProfile): FolderGridOrganizer? {
        return if (ExtLauncherConfig.isLauncherStyleEnabled()) {
            FolderGridOrganizer(3, 3)
        } else {
            null
        }
    }
}
