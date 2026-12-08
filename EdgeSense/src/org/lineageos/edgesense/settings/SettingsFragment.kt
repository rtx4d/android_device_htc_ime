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

package org.lineageos.edgesense.settings

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.preference.ListPreference
import androidx.preference.PreferenceFragment
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.widget.LabeledSeekBarPreference
import com.android.settings.widget.SeekBarPreference
import com.android.settingslib.widget.MainSwitchPreference

import org.lineageos.edgesense.EdgeSenseService
import org.lineageos.edgesense.PREFS_NAME
import org.lineageos.edgesense.R
import org.lineageos.edgesense.getActionName
import org.lineageos.edgesense.getAllowScreenOff
import org.lineageos.edgesense.getDePrefs
import org.lineageos.edgesense.getEnabled
import org.lineageos.edgesense.getLongAction
import org.lineageos.edgesense.getSensitivity
import org.lineageos.edgesense.getShortAction
import org.lineageos.edgesense.getVibration

class SettingsFragment : PreferenceFragment(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var prefs: SharedPreferences

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.settings)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferenceManager.setStorageDeviceProtected()
        preferenceManager.sharedPreferencesName = PREFS_NAME

        // Make sure the service is running, e.g. after an app update
        context!!.startService(Intent(context, EdgeSenseService::class.java))

        prefs = context!!.getDePrefs()
        prefs.registerOnSharedPreferenceChangeListener(this)
        updateUi()
    }

    override fun onDestroy() {
        super.onDestroy()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        updateUi()
    }

    private fun updateUi() {
        // Enabled
        findPreference<MainSwitchPreference>(getString(R.string.pref_key_enabled))?.apply {
            setChecked(prefs.getEnabled(context))
        }

        // Actions and summaries
        findPreference<ListPreference>(getString(R.string.pref_key_short_action))?.apply {
            val action = prefs.getShortAction(context)
            value = action
            summary = getActionName(context, action)
        }
        findPreference<ListPreference>(getString(R.string.pref_key_long_action))?.apply {
            val action = prefs.getLongAction(context)
            value = action
            summary = getActionName(context, action)
        }

        // Squeeze force
        findPreference<LabeledSeekBarPreference>(getString(R.string.pref_key_sensitivity))?.apply {
            progress = prefs.getSensitivity(context)
            setHapticFeedbackMode(SeekBarPreference.HAPTIC_FEEDBACK_MODE_ON_TICKS)
        }

        // Vibration
        findPreference<SwitchPreferenceCompat>(getString(R.string.pref_key_vibration))?.apply {
            setChecked(prefs.getVibration(context))
        }

        // Screen state based on actions
        findPreference<SwitchPreferenceCompat>(getString(R.string.pref_key_allow_screen_off))?.apply {
            val screenForced = prefs.getBoolean(getString(R.string.pref_key_allow_screen_off_action_forced), false)
            setEnabled(!screenForced)
            if (screenForced) {
                setSummary(getString(R.string.setting_screen_off_blocked_summary))
                setPersistent(false)
                setChecked(false)
            } else {
                setSummary(getString(R.string.setting_screen_off_summary))
                setPersistent(true)
                setChecked(prefs.getAllowScreenOff(context))
            }
        }
    }
}
