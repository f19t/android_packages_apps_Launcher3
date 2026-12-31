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

package com.android.launcher3.allapps

import android.graphics.Typeface
import android.widget.TextView
import com.android.launcher3.ext.ExtLauncherConfig
import java.util.WeakHashMap

/** 应用抽屉的小调整（受 `ext_launcher_style` 控制）。 */
object ExtAllAppsAppearance {
    private const val SEARCH_WEIGHT = 500

    private val originalTypefaces = WeakHashMap<TextView, Typeface?>()

    /** 搜索框默认的字比应用名细一档，这里加到同样的字重。开关关闭后恢复。 */
    @JvmStatic
    fun applySearchBar(searchBar: TextView) {
        if (ExtLauncherConfig.isLauncherStyleEnabled(searchBar.context)) {
            if (originalTypefaces.containsKey(searchBar)) return
            originalTypefaces[searchBar] = searchBar.typeface
            searchBar.typeface =
                Typeface.create(
                    Typeface.create("sans-serif", Typeface.NORMAL),
                    SEARCH_WEIGHT,
                    false,
                )
        } else if (originalTypefaces.containsKey(searchBar)) {
            searchBar.typeface = originalTypefaces.remove(searchBar)
        }
    }
}
