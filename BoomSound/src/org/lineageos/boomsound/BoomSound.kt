/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.boomsound

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.util.Log

private const val TAG = "BoomSound"
const val PREFS_NAME = "boomsound"
const val KEY_ENABLED = "enabled"

fun Context.getBoomSoundPrefs(): SharedPreferences =
        createDeviceProtectedStorageContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

fun Context.applyBoomSound() {
    val enabled = getBoomSoundPrefs().getBoolean(KEY_ENABLED, false)
    getSystemService(AudioManager::class.java)
            .setParameters("htc_audio_effect=" + if (enabled) "enable" else "disable")
    Log.i(TAG, "Speaker effect " + if (enabled) "enabled" else "disabled")
}
