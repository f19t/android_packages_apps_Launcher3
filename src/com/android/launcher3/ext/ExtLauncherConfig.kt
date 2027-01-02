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
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.android.launcher3.R
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 桌面侧自研动画功能开关集中管理。
 *
 * 所有功能默认关闭；关闭总开关或对应子开关时，桌面行为与原版完全一致。
 * 作为应用进程，仅使用普通 3 参 registerContentObserver 与 Settings.Secure.getInt。
 */
object ExtLauncherConfig {
    private const val KEY_MASTER = "ext_features_enabled"
    private const val KEY_OPEN_ANIM = "ext_launcher_open_anim"
    private const val KEY_RECENTS_STACK = "ext_recents_stack"
    private const val KEY_FOLDER_ANIM = "ext_folder_anim"
    private const val KEY_QUICK_SWITCH = "ext_quick_switch"
    private const val KEY_UNLOCK_ANIM = "ext_unlock_animation"
    private const val KEY_LAUNCHER_STYLE = "ext_launcher_style"
    private const val NATIVE_SCRIM_THRESHOLD = 0.9f
    private const val EXT_SCRIM_THRESHOLD = 0.4f

    @Volatile private var initialized = false
    @Volatile private var appContext: Context? = null

    @Volatile private var openAnimEnabled = false
    @Volatile private var recentsStackEnabled = false
    @Volatile private var folderAnimEnabled = false
    @Volatile private var quickSwitchEnabled = false
    @Volatile private var unlockAnimEnabled = false
    @Volatile private var launcherStyleEnabled = false

    private val unlockAnimListeners = CopyOnWriteArrayList<Runnable>()
    private val launcherStyleListeners = CopyOnWriteArrayList<Runnable>()
    private val recentsLayoutListeners = CopyOnWriteArrayList<Runnable>()

    @JvmStatic
    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val ctx = context.applicationContext ?: context
            appContext = ctx
            // 读取全部登记资源，避免 shrink_resources 裁剪导致设置 App 检测不到。
            try {
                ctx.resources.getBoolean(R.bool.config_ext_launcher_open_anim)
                ctx.resources.getBoolean(R.bool.config_ext_recents_stack)
                ctx.resources.getBoolean(R.bool.config_ext_folder_anim)
                ctx.resources.getBoolean(R.bool.config_ext_quick_switch)
                ctx.resources.getBoolean(R.bool.config_ext_launcher_style)
            } catch (_: Throwable) {
                // 忽略资源读取异常。
            }
            updateAll(ctx)
            try {
                val mainLooper = Looper.getMainLooper()
                if (mainLooper != null) {
                    val resolver = ctx.contentResolver
                    val observer =
                        object : ContentObserver(Handler(mainLooper)) {
                            override fun onChange(selfChange: Boolean) {
                                val prevUnlock = unlockAnimEnabled
                                val prevLauncherStyle = launcherStyleEnabled
                                val prevRecentsStack = recentsStackEnabled
                                updateAll(ctx)
                                if (prevUnlock != unlockAnimEnabled) {
                                    for (listener in unlockAnimListeners) {
                                        listener.run()
                                    }
                                }
                                if (prevLauncherStyle != launcherStyleEnabled) {
                                    for (listener in launcherStyleListeners) {
                                        listener.run()
                                    }
                                }
                                if (
                                    prevRecentsStack != recentsStackEnabled ||
                                        prevLauncherStyle != launcherStyleEnabled
                                ) {
                                    for (listener in recentsLayoutListeners) {
                                        listener.run()
                                    }
                                }
                            }
                        }
                    for (key in
                        listOf(
                            KEY_MASTER,
                            KEY_OPEN_ANIM,
                            KEY_RECENTS_STACK,
                            KEY_FOLDER_ANIM,
                            KEY_QUICK_SWITCH,
                            KEY_UNLOCK_ANIM,
                            KEY_LAUNCHER_STYLE,
                        )) {
                        resolver.registerContentObserver(
                            Settings.Secure.getUriFor(key),
                            false,
                            observer,
                        )
                    }
                }
            } catch (_: Throwable) {
                // 安全回退为全部关闭。
            }
            initialized = true
        }
    }

    private fun updateAll(context: Context) {
        try {
            val resolver = context.contentResolver
            val master = Settings.Secure.getInt(resolver, KEY_MASTER, 1) != 0
            openAnimEnabled =
                master && Settings.Secure.getInt(resolver, KEY_OPEN_ANIM, 0) == 1
            recentsStackEnabled =
                master && Settings.Secure.getInt(resolver, KEY_RECENTS_STACK, 0) == 1
            folderAnimEnabled =
                master && Settings.Secure.getInt(resolver, KEY_FOLDER_ANIM, 0) == 1
            quickSwitchEnabled =
                master && Settings.Secure.getInt(resolver, KEY_QUICK_SWITCH, 0) == 1
            unlockAnimEnabled =
                master && Settings.Secure.getInt(resolver, KEY_UNLOCK_ANIM, 0) == 1
            launcherStyleEnabled =
                master && Settings.Secure.getInt(resolver, KEY_LAUNCHER_STYLE, 0) == 1
        } catch (_: Throwable) {
            openAnimEnabled = false
            recentsStackEnabled = false
            folderAnimEnabled = false
            quickSwitchEnabled = false
            unlockAnimEnabled = false
            launcherStyleEnabled = false
        }
    }

    @JvmStatic
    fun isOpenAnimEnabled(): Boolean = openAnimEnabled

    @JvmStatic
    fun isOpenAnimEnabled(context: Context): Boolean {
        init(context)
        return openAnimEnabled
    }

    @JvmStatic
    fun isRecentsStackEnabled(): Boolean = recentsStackEnabled

    @JvmStatic
    fun isRecentsStackEnabled(context: Context): Boolean {
        init(context)
        return recentsStackEnabled
    }

    @JvmStatic
    fun isFolderAnimEnabled(): Boolean = folderAnimEnabled

    @JvmStatic
    fun isFolderAnimEnabled(context: Context): Boolean {
        init(context)
        return folderAnimEnabled
    }

    @JvmStatic
    fun isQuickSwitchEnabled(): Boolean = quickSwitchEnabled

    @JvmStatic
    fun isQuickSwitchEnabled(context: Context): Boolean {
        init(context)
        return quickSwitchEnabled
    }

    @JvmStatic
    fun isUnlockAnimEnabled(): Boolean = unlockAnimEnabled

    @JvmStatic
    fun isUnlockAnimEnabled(context: Context): Boolean {
        init(context)
        return unlockAnimEnabled
    }

    @JvmStatic
    fun isLauncherStyleEnabled(): Boolean = launcherStyleEnabled

    @JvmStatic
    fun isLauncherStyleEnabled(context: Context): Boolean {
        init(context)
        return launcherStyleEnabled
    }

    @JvmStatic
    fun getStatusBarScrimThreshold(context: Context): Float =
        if (isLauncherStyleEnabled(context)) EXT_SCRIM_THRESHOLD else NATIVE_SCRIM_THRESHOLD

    @JvmStatic
    fun addUnlockAnimListener(listener: Runnable) {
        unlockAnimListeners.addIfAbsent(listener)
    }

    @JvmStatic
    fun removeUnlockAnimListener(listener: Runnable) {
        unlockAnimListeners.remove(listener)
    }

    @JvmStatic
    fun addLauncherStyleListener(listener: Runnable) {
        launcherStyleListeners.addIfAbsent(listener)
    }

    /** 最近任务的卡片位置同时受堆叠和桌面样式两个开关影响，任何一个变了都会通知。 */
    @JvmStatic
    fun addRecentsLayoutListener(listener: Runnable) {
        recentsLayoutListeners.addIfAbsent(listener)
    }

    @JvmStatic
    fun removeRecentsLayoutListener(listener: Runnable) {
        recentsLayoutListeners.remove(listener)
    }

    @JvmStatic
    fun removeLauncherStyleListener(listener: Runnable) {
        launcherStyleListeners.remove(listener)
    }
}
