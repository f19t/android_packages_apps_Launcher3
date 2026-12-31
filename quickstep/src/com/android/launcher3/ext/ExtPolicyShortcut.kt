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

import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import com.android.launcher3.R
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.views.ActivityContext

/** 桌面长按菜单的“后台策略”，打开设置 App 里这个应用的控制台页面。 */
object ExtPolicyShortcut {
    private const val TAG = "ExtPolicyShortcut"
    private const val SETTINGS_PACKAGE = "org.f19t.settings"
    private const val ACTION_APP_POLICY = "org.f19t.settings.action.APP_POLICY"

    /** 设置 App 没有提供入口时不显示。 */
    @JvmField
    val FACTORY: SystemShortcut.Factory<ActivityContext> =
        SystemShortcut.Factory { target, itemInfo, originalView ->
            val context = target.asContext()
            val intent = policyIntent(itemInfo)
            if (
                intent == null ||
                    !ExtLauncherConfig.isLauncherStyleEnabled(context) ||
                    context.packageManager.resolveActivity(intent, 0) == null
            ) {
                null
            } else {
                PolicyShortcut(target, itemInfo, originalView)
            }
        }

    private fun policyIntent(itemInfo: ItemInfo): Intent? {
        val packageName = itemInfo.targetPackage ?: return null
        return Intent(ACTION_APP_POLICY)
            .setPackage(SETTINGS_PACKAGE)
            .putExtra(Intent.EXTRA_PACKAGE_NAME, packageName)
            .putExtra(Intent.EXTRA_USER_ID, itemInfo.user.identifier)
            // 两个应用的 Intent 只有附加参数不同，不清掉旧任务的话，会直接切回上一个应用的页面
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    private fun open(context: Context, itemInfo: ItemInfo) {
        try {
            policyIntent(itemInfo)?.let { context.startActivity(it) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "打开后台策略失败", e)
        }
    }

    private class PolicyShortcut(
        target: ActivityContext,
        itemInfo: ItemInfo,
        originalView: View,
    ) :
        SystemShortcut<ActivityContext>(
            R.drawable.ic_ext_policy,
            R.string.ext_shortcut_policy,
            target,
            itemInfo,
            originalView,
        ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            open(mTarget.asContext(), mItemInfo)
        }
    }
}
