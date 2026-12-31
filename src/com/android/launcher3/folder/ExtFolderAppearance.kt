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

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import com.android.launcher3.DeviceProfile
import com.android.launcher3.R
import com.android.launcher3.ext.ExtLauncherConfig
import com.android.launcher3.graphics.ShapeDelegate

/**
 * 文件夹展开外观（受 `ext_launcher_style` 开关控制）：
 * - 圆角 32dp 半透明卡片（浅色 rgba(255,255,255,0.78) / 深色 rgba(44,48,56,0.80)）
 * - 名称 20sp / 600 字重居中显示，位置和面板内边距见 [ExtFolderLayout]
 * - 分页强制 3×3
 *
 * 开关关闭时完整恢复默认样式。
 */
object ExtFolderAppearance {
    private const val CARD_CORNER_DP = 32f
    private const val TITLE_SP = 20f

    /** 未展开的文件夹 60dp：内边距 9、间距 4，每个小图标 19。 */
    private const val PREVIEW_PAD = 9f / 60f
    private const val PREVIEW_GAP = 4f / 60f
    private const val PREVIEW_ICON = 19f / 60f

    private val LIGHT_ICON_BG = Color.argb(128, 255, 255, 255) // 0.5
    private val DARK_ICON_BG = Color.argb(41, 255, 255, 255) // 0.16

    /** 圆角 18dp，对应 60dp 边长。 */
    private val iconShape = ShapeDelegate.RoundedSquare(18f / 30f)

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
            bg.setColor(cardColorOr(ctx, 0))
        }

        ExtFolderLayout.install(folder, content, folderName)

        folderName.gravity = Gravity.CENTER
        folderName.setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
        folderName.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false))
        val textColor = if (isNight) DARK_TEXT_COLOR else LIGHT_TEXT_COLOR
        folderName.setTextColor(textColor)
        // “修改名称”只是提示，不能和真正的名称一样醒目
        folderName.setHintTextColor((textColor and 0x00FFFFFF) or (0x73 shl 24))
    }

    @JvmStatic fun isStyled(): Boolean = ExtLauncherConfig.isLauncherStyleEnabled()

    /** 面板底色。展开动画的终点色也用它，否则会被主题色盖掉。 */
    @JvmStatic
    fun cardColorOr(context: Context, default: Int): Int {
        if (!ExtLauncherConfig.isLauncherStyleEnabled(context)) return default
        val isNight =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return if (isNight) DARK_CARD_COLOR else LIGHT_CARD_COLOR
    }

    /** 预览图标按 2×2 排列。原生沿圆周摆放，圆角方形底上会超出边缘。 */
    @JvmStatic
    fun getPreviewPosition(index: Int, space: Float, isRtl: Boolean, out: FloatArray): Boolean {
        if (!ExtLauncherConfig.isLauncherStyleEnabled()) return false
        val column = (index % 2).let { if (isRtl) 1 - it else it }
        val step = (PREVIEW_ICON + PREVIEW_GAP) * space
        out[0] = PREVIEW_PAD * space + column * step
        out[1] = PREVIEW_PAD * space + (index / 2) * step
        return true
    }

    /** 预览图标相对文件夹边长的比例，0 表示用原生的。 */
    @JvmStatic
    fun getPreviewScale(): Float =
        if (ExtLauncherConfig.isLauncherStyleEnabled()) PREVIEW_ICON else 0f

    @JvmStatic
    fun iconShapeOr(default: ShapeDelegate): ShapeDelegate =
        if (ExtLauncherConfig.isLauncherStyleEnabled()) iconShape else default

    @JvmStatic
    fun iconBackgroundOr(context: Context, default: Int): Int {
        if (!ExtLauncherConfig.isLauncherStyleEnabled(context)) return default
        val isNight =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return if (isNight) DARK_ICON_BG else LIGHT_ICON_BG
    }

    /** 没有起名的文件夹，桌面上显示“文件夹”，不留空白。只影响显示，不写入数据库。 */
    @JvmStatic
    fun displayTitle(context: Context, title: CharSequence?): CharSequence? =
        if (title.isNullOrEmpty() && ExtLauncherConfig.isLauncherStyleEnabled(context)) {
            context.getString(R.string.ext_folder_default_name)
        } else {
            title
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
