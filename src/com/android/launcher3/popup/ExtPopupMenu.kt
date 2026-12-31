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

package com.android.launcher3.popup

import android.content.ComponentName
import android.content.Context
import android.view.View
import com.android.launcher3.R
import com.android.launcher3.SecondaryDropTarget
import com.android.launcher3.ext.ExtLauncherConfig
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.views.ActivityContext
import kotlin.math.max

/**
 * 应用图标长按菜单的内容和顺序（受 `ext_launcher_style` 控制）。固定三组，每项都带文字：
 * 1. 应用自己的快捷方式；
 * 2. 小窗打开、后台策略、应用信息；
 * 3. 移除、卸载。
 *
 * 没有对应功能的项目不出现。小部件、暂停应用不在菜单里，前者从桌面空白处进入。
 */
object ExtPopupMenu {
    private const val ROW_HEIGHT_DP = 48f
    /** 菜单内边距、分隔线和离图标的距离。 */
    private const val EXTRA_HEIGHT_DP = 64f

    private val MAIN_ORDER =
        listOf(
            R.string.ext_shortcut_freeform,
            R.string.ext_shortcut_policy,
            R.string.app_info_drop_target_label,
        )

    private val REMOVE_ORDER =
        listOf(
            R.string.remove_system_shortcut_label,
            R.string.uninstall_drop_target_label,
            R.string.uninstall_private_system_shortcut_label,
        )

    @JvmStatic
    fun isStyled(context: Context): Boolean = ExtLauncherConfig.isLauncherStyleEnabled(context)

    /** 把系统菜单项分成第二、三组，空的组不返回。 */
    fun group(
        target: ActivityContext,
        itemInfo: ItemInfo,
        icon: View,
        shortcuts: List<SystemShortcut<*>>,
    ): List<List<SystemShortcut<*>>> {
        // 隐私空间等场合本来就不显示系统菜单项
        if (shortcuts.isEmpty()) return emptyList()
        val shown =
            shortcuts.filter { it !is SystemShortcut.Widgets<*> && it !is RemoteActionShortcut<*> }
        val (remove, others) = shown.partition { it.labelResId in REMOVE_ORDER }

        val removeGroup = ArrayList<SystemShortcut<*>>(remove)
        if (remove.none { it.labelResId == R.string.uninstall_private_system_shortcut_label }) {
            SecondaryDropTarget.getUninstallTarget(icon.context, itemInfo)?.let {
                removeGroup.add(UninstallShortcut(target, itemInfo, icon, it))
            }
        }
        return listOf(
                // “不再推荐”“安装”等只在特定场合出现的，排在应用信息后面
                others.sortedBy { rank(MAIN_ORDER, it) },
                removeGroup.sortedBy { rank(REMOVE_ORDER, it) },
            )
            .filter { it.isNotEmpty() }
    }

    private fun rank(order: List<Int>, shortcut: SystemShortcut<*>): Int =
        order.indexOf(shortcut.labelResId).let { if (it < 0) order.size else it }

    /** 菜单要整个放在图标的上方或下方，放不下时少显示几个应用快捷方式。 */
    fun fitShortcutCount(count: Int, systemCount: Int, spacePx: Int, density: Float): Int {
        val rows = ((spacePx - EXTRA_HEIGHT_DP * density) / (ROW_HEIGHT_DP * density)).toInt()
        return minOf(count, PopupPopulator.MAX_SHORTCUTS, max(0, rows - systemCount))
    }

    private class UninstallShortcut(
        target: ActivityContext,
        itemInfo: ItemInfo,
        originalView: View,
        private val uninstallTarget: ComponentName,
    ) :
        SystemShortcut<ActivityContext>(
            R.drawable.ic_uninstall_no_shadow,
            R.string.uninstall_drop_target_label,
            target,
            itemInfo,
            originalView,
        ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            SecondaryDropTarget.performUninstall(view.context, uninstallTarget, mItemInfo)
        }
    }
}
