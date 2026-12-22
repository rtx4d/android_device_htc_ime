/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.boomsound

import android.os.Bundle
import android.widget.CompoundButton
import androidx.preference.PreferenceFragmentCompat

import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.MainSwitchPreference

class SettingsActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportFragmentManager.beginTransaction()
                .replace(com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                        SettingsFragment())
                .commit()
    }

    class SettingsFragment : PreferenceFragmentCompat(),
            CompoundButton.OnCheckedChangeListener {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            preferenceManager.setStorageDeviceProtected()
            preferenceManager.sharedPreferencesName = PREFS_NAME
            setPreferencesFromResource(R.xml.settings, rootKey)
            findPreference<MainSwitchPreference>(KEY_ENABLED)!!.addOnSwitchChangeListener(this)
        }

        override fun onCheckedChanged(buttonView: CompoundButton, isChecked: Boolean) {
            requireContext().getBoomSoundPrefs().edit().putBoolean(KEY_ENABLED, isChecked).commit()
            requireContext().applyBoomSound()
        }
    }
}
