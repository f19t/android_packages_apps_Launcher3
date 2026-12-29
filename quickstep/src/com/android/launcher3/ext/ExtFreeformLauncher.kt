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

import android.app.ActivityOptions
import android.app.WindowConfiguration.WINDOWING_MODE_FREEFORM
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.UserHandle
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.android.launcher3.R
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.views.ActivityContext

/**
 * 桌面侧自研小窗辅助：
 * - 开关判断（ext_features_enabled != 0 && ext_freeform == 1）；
 * - 全屏上滑拖至右上角进入迷你小窗（虚线框提示 + 显式受权限保护广播通知 SystemUI）；
 * - 最近任务底部「小窗」按钮与桌面图标长按菜单「小窗打开」。
 */
object ExtFreeformLauncher {
    private const val KEY_MASTER = "ext_features_enabled"
    private const val KEY_FREEFORM = "ext_freeform"
    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    private const val STATUS_BAR_PERMISSION = "android.permission.STATUS_BAR"
    private const val ACTION_ENTER_MINI_FROM_GESTURE =
        "com.android.systemui.ext.ACTION_ENTER_MINI_FROM_GESTURE"
    private const val ACTION_OPEN_TASK_FREEFORM =
        "com.android.systemui.ext.ACTION_OPEN_TASK_FREEFORM"

    private const val MINI_HOT_ZONE_Y_DP = 120f
    private const val MINI_HOT_ZONE_X_DP = 90f
    private const val MINI_TARGET_WIDTH_DP = 120f
    private const val MINI_TARGET_HEIGHT_DP = 234f
    private const val MINI_EDGE_MARGIN_DP = 12f
    private const val MINI_TOP_MARGIN_DP = 56f

    private var targetOverlay: View? = null
    private var inHotZone = false

    @JvmStatic
    fun isEnabled(context: Context): Boolean {
        val resolver = context.contentResolver
        val master = Settings.Secure.getInt(resolver, KEY_MASTER, 1) != 0
        val freeform = Settings.Secure.getInt(resolver, KEY_FREEFORM, 0) == 1
        return master && freeform
    }

    @JvmStatic
    fun isInMiniHotZone(context: Context, rawX: Float, rawY: Float): Boolean {
        if (!isEnabled(context)) return false
        val dm = context.resources.displayMetrics
        val hotY = MINI_HOT_ZONE_Y_DP * dm.density
        val hotX = MINI_HOT_ZONE_X_DP * dm.density
        return rawY < hotY && rawX > dm.widthPixels - hotX
    }

    @JvmStatic
    fun updateMiniTargetIndicator(context: Context, anchorView: View?, show: Boolean) {
        if (show == inHotZone && (show == (targetOverlay != null))) return
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        if (show) {
            if (!inHotZone) {
                anchorView?.performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
            }
            inHotZone = true
            if (targetOverlay != null) return
            val dm = context.resources.displayMetrics
            val w = (MINI_TARGET_WIDTH_DP * dm.density).toInt()
            val h = (MINI_TARGET_HEIGHT_DP * dm.density).toInt()
            val dash = (6f * dm.density)
            val gap = (4f * dm.density)
            val stroke = (2f * dm.density).toInt().coerceAtLeast(2)
            val tv =
                TextView(context).apply {
                    text = context.getString(R.string.ext_mini_drop_hint)
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setPadding((8f * dm.density).toInt(), 0, (8f * dm.density).toInt(), 0)
                    background =
                        GradientDrawable().apply {
                            setColor(0x401761E0)
                            cornerRadius = 20f * dm.density
                            setStroke(stroke, 0xCCFFFFFF.toInt(), dash, gap)
                        }
                }
            val lp =
                WindowManager.LayoutParams(
                    w,
                    h,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                    x = (MINI_EDGE_MARGIN_DP * dm.density).toInt()
                    y = (MINI_TOP_MARGIN_DP * dm.density).toInt()
                }
            try {
                wm.addView(tv, lp)
                targetOverlay = tv
            } catch (_: Exception) {
                targetOverlay = null
            }
        } else {
            inHotZone = false
            val v = targetOverlay ?: return
            targetOverlay = null
            try {
                wm.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
    }

    @JvmStatic
    fun enterMiniFromSwipeUp(context: Context, taskId: Int, startRect: RectF? = null) {
        updateMiniTargetIndicator(context, null, false)
        if (!isEnabled(context) || taskId == -1) return
        val intent =
            Intent(ACTION_ENTER_MINI_FROM_GESTURE)
                .setPackage(SYSTEM_UI_PACKAGE)
                .putExtra("task_id", taskId)
        if (startRect != null) {
            intent
                .putExtra("has_rect", true)
                .putExtra("left", startRect.left)
                .putExtra("top", startRect.top)
                .putExtra("right", startRect.right)
                .putExtra("bottom", startRect.bottom)
        }
        context.sendBroadcastAsUser(intent, UserHandle.CURRENT, STATUS_BAR_PERMISSION)
    }

    @JvmStatic
    fun openTaskInFreeform(context: Context, taskId: Int) {
        if (!isEnabled(context) || taskId == -1) return
        val intent =
            Intent(ACTION_OPEN_TASK_FREEFORM)
                .setPackage(SYSTEM_UI_PACKAGE)
                .putExtra("task_id", taskId)
        context.sendBroadcastAsUser(intent, UserHandle.CURRENT, STATUS_BAR_PERMISSION)
    }

    @JvmStatic
    fun openAppInFreeform(context: Context, intent: Intent?) {
        if (!isEnabled(context) || intent == null) return
        val launchIntent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options =
            ActivityOptions.makeBasic().apply {
                launchWindowingMode = WINDOWING_MODE_FREEFORM
                launchDisplayId = Display.DEFAULT_DISPLAY
            }
        try {
            context.startActivity(launchIntent, options.toBundle())
        } catch (_: Exception) {
        }
    }

    /** 桌面图标长按菜单「小窗打开」快捷项工厂。 */
    @JvmField
    val SHORTCUT_FACTORY: SystemShortcut.Factory<ActivityContext> =
        SystemShortcut.Factory { target, itemInfo, originalView ->
            val context = target.asContext()
            if (!isEnabled(context) || itemInfo.intent == null) {
                null
            } else {
                FreeformShortcut(target, itemInfo, originalView)
            }
        }

    private class FreeformShortcut(
        target: ActivityContext,
        itemInfo: ItemInfo,
        originalView: View,
    ) : SystemShortcut<ActivityContext>(
        R.drawable.ic_ext_freeform_action,
        R.string.ext_shortcut_freeform,
        target,
        itemInfo,
        originalView,
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            openAppInFreeform(mTarget.asContext(), mItemInfo.intent)
        }
    }
}
