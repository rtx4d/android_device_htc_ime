/*
 * Copyright (C) 2020 The Proton AOSP Project
 * Copyright (C) 2026 The LineageOS Project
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
 * limitations under the License
 */

package org.lineageos.edgesense

import android.content.Context
import android.content.SharedPreferences

const val PREFS_NAME = "edgesense_preferences"

const val ACTION_NONE = "none"

fun Context.getDePrefs(): SharedPreferences {
    return createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

fun SharedPreferences.getEnabled(context: Context): Boolean {
    return getBoolean(context.getString(R.string.pref_key_enabled),
            context.resources.getBoolean(R.bool.default_enabled))
}

fun SharedPreferences.getShortAction(context: Context): String {
    return getString(
        context.getString(R.string.pref_key_short_action),
        context.getString(R.string.default_short_action)
    ) ?: context.getString(R.string.default_short_action)
}

fun SharedPreferences.getLongAction(context: Context): String {
    return getString(
        context.getString(R.string.pref_key_long_action),
        context.getString(R.string.default_long_action)
    ) ?: context.getString(R.string.default_long_action)
}

fun SharedPreferences.getAllowScreenOff(context: Context): Boolean {
    return getBoolean(context.getString(R.string.pref_key_allow_screen_off),
            context.resources.getBoolean(R.bool.default_allow_screen_off))
}

fun SharedPreferences.getVibration(context: Context): Boolean {
    return getBoolean(context.getString(R.string.pref_key_vibration),
            context.resources.getBoolean(R.bool.default_vibration))
}

fun SharedPreferences.getSensitivity(context: Context): Int {
    return getInt(context.getString(R.string.pref_key_sensitivity),
            context.resources.getInteger(R.integer.default_sensitivity))
}

fun SharedPreferences.getSensitivityOffset(context: Context): Int {
    return getInt(context.getString(R.string.pref_key_sensitivity_offset), 0)
}

/** Raw threshold for the sensor hub, the offset comes from the calibration. */
fun SharedPreferences.getThreshold(context: Context): Int {
    val level = getSensitivity(context).coerceIn(0, SENSITIVITY_MAX)
    val offset = getSensitivityOffset(context).coerceIn(0, EDGE_THD_STEP - 1)
    return EDGE_THD_BASE + EDGE_THD_STEP * level + offset
}

fun getActionName(context: Context, action: String): String {
    val actionNames = context.resources.getStringArray(R.array.action_names)
    val actionValues = context.resources.getStringArray(R.array.action_values)
    val index = actionValues.indexOf(action)
    return if (index >= 0) actionNames[index] else actionNames[actionValues.indexOf(ACTION_NONE)]
}
