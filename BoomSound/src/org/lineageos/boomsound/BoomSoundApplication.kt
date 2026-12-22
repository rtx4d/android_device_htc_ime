/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.boomsound

import android.app.Application
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

class BoomSoundApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(
                object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
                        applyBoomSound()
                    }
                },
                Handler(Looper.getMainLooper()))
    }
}
