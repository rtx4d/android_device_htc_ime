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

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log

import java.io.File

import org.lineageos.edgesense.actions.*

// HTC sensor hub squeeze sensor (com.htc.sensor.edge_gesture, wake-up)
private const val EDGE_SENSOR_NAME = "hTC Edge Gesture"
private const val EDGE_EVENT_DOWN = 1.0f
private const val EDGE_EVENT_UP = 2.0f
private const val EDGE_EVENT_CANCEL = 3.0f

// Squeeze force threshold, higher value needs a harder squeeze
private const val EDGE_THD_PATH = "/sys/devices/virtual/htc_sensorhub/sensor_hub/edge_thd"
const val EDGE_THD_BASE = 330
const val EDGE_THD_STEP = 70
const val SENSITIVITY_MAX = 9
// Lets every squeeze through while learning the force of the user
private const val EDGE_THD_CALIBRATION = 299

private const val LONG_SQUEEZE_MS = 700L
private const val DOWN_DEBOUNCE_MS = 100L
private const val WAKELOCK_TIMEOUT_MS = 1000L

class EdgeSenseService : Service(), SharedPreferences.OnSharedPreferenceChangeListener,
        SensorEventListener {
    // Services
    private lateinit var vibrator: Vibrator
    private lateinit var prefs: SharedPreferences
    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var telephonyManager: TelephonyManager? = null
    private val handler = Handler(Looper.getMainLooper())

    // Sensors
    private var edgeSensor: Sensor? = null
    private var proximitySensor: Sensor? = null
    private var edgeRegistered = false
    private var proximityRegistered = false
    private var proximityNear = false

    // Actions
    private var shortKey = ACTION_NONE
    private var longKey = ACTION_NONE
    private lateinit var shortAction: Action
    private lateinit var longAction: Action

    // State
    private var callState = TelephonyManager.CALL_STATE_IDLE
    private var inSqueeze = false
    private var downTime = 0L
    private var lastReleaseTime = 0L

    // Settings
    private var calibrating = false
    private var enabled = true
    private var allowScreenOff = true
    private var vibration = true

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibrator = vibratorManager.defaultVibrator
        prefs = getDePrefs()
        sensorManager = getSystemService(SensorManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EdgeSense:Gesture")

        edgeSensor = sensorManager.getSensorList(Sensor.TYPE_ALL)
                .firstOrNull { it.name == EDGE_SENSOR_NAME }
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (edgeSensor == null) {
            Log.e(TAG, "Sensor \"$EDGE_SENSOR_NAME\" not found")
        } else {
            Log.i(TAG, "Using sensor $edgeSensor")
        }

        // A calibration that did not finish must not keep the low threshold
        prefs.edit().putBoolean(getString(R.string.pref_key_calibrating), false).commit()

        updateActions()
        updateSettings()
        updateEnabled()

        registerReceiver(screenCallback, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        })

        try {
            telephonyManager = getSystemService(TelephonyManager::class.java)
            telephonyManager?.registerTelephonyCallback(mainExecutor, callStateCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to listen to call state", e)
            telephonyManager = null
        }

        // Only register for changes after initial pref updates
        prefs.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        unregisterReceiver(screenCallback)
        telephonyManager?.unregisterTelephonyCallback(callStateCallback)
        handler.removeCallbacks(longSqueezeRunnable)
        setEdgeRegistered(false)
        setProximityRegistered(false)
        shortAction.destroy()
        longAction.destroy()
    }

    private fun createAction(key: String): Action {
        return when (key) {
            "screenshot" -> ScreenshotAction(this)
            "assistant" -> AssistantAction(this)
            "camera" -> CameraAction(this)
            "power_menu" -> PowerMenuAction(this)
            "mute" -> MuteAction(this)
            "flashlight" -> FlashlightAction(this)
            "screen" -> ScreenAction(this)
            "media" -> MediaPlayPauseAction(this)
            "notifications" -> NotificationPanelAction(this)

            else -> DummyAction(this)
        }
    }

    private fun updateActions() {
        val newShort = prefs.getShortAction(this)
        if (!::shortAction.isInitialized || newShort != shortKey) {
            if (::shortAction.isInitialized) shortAction.destroy()
            shortKey = newShort
            shortAction = createAction(shortKey)
            Log.i(TAG, "Setting short squeeze action to $shortKey")
        }

        val newLong = prefs.getLongAction(this)
        if (!::longAction.isInitialized || newLong != longKey) {
            if (::longAction.isInitialized) longAction.destroy()
            longKey = newLong
            longAction = createAction(longKey)
            Log.i(TAG, "Setting long squeeze action to $longKey")
        }

        // For settings
        prefs.edit().putBoolean(getString(R.string.pref_key_allow_screen_off_action_forced),
                !anyActionCanRunWhenScreenOff()).commit()
    }

    private fun updateSettings() {
        allowScreenOff = prefs.getAllowScreenOff(this)
        vibration = prefs.getVibration(this)
    }

    private fun updateEnabled() {
        enabled = prefs.getEnabled(this)
        Log.i(TAG, if (enabled) "Enabling gesture by pref" else "Disabling gesture by pref")
        if (enabled) {
            writeThreshold()
        }
        updateRegistration()
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        if (key == null) return
        when (key) {
            getString(R.string.pref_key_enabled) -> updateEnabled()
            getString(R.string.pref_key_sensitivity),
            getString(R.string.pref_key_sensitivity_offset) -> if (enabled) writeThreshold()
            getString(R.string.pref_key_calibrating) -> {
                calibrating = prefs.getBoolean(key, false)
                writeThreshold()
                updateRegistration()
            }
            getString(R.string.pref_key_short_action),
            getString(R.string.pref_key_long_action) -> {
                updateActions()
                updateRegistration()
            }
            getString(R.string.pref_key_allow_screen_off) -> {
                updateSettings()
                updateRegistration()
            }
            getString(R.string.pref_key_vibration) -> updateSettings()
        }
    }

    private fun writeThreshold() {
        val value = if (calibrating) EDGE_THD_CALIBRATION else prefs.getThreshold(this)
        // The hub must never get 0
        if (value <= 0) return

        try {
            File(EDGE_THD_PATH).writeText(value.toString())
            Log.i(TAG, "Set squeeze threshold to $value")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write squeeze threshold", e)
        }
    }

    private fun isActionSet(key: String) = key != ACTION_NONE

    private fun anyActionCanRunWhenScreenOff() =
            (isActionSet(shortKey) && shortAction.canRunWhenScreenOff()) ||
            (isActionSet(longKey) && longAction.canRunWhenScreenOff())

    // Listen to the sensor only when a gesture can actually do something
    private fun updateRegistration() {
        val active = !calibrating && enabled && (isActionSet(shortKey) || isActionSet(longKey)) &&
                (powerManager.isInteractive() || (allowScreenOff && anyActionCanRunWhenScreenOff()))
        setEdgeRegistered(active)
    }

    private fun setEdgeRegistered(register: Boolean) {
        val sensor = edgeSensor ?: return
        if (register == edgeRegistered) return

        if (register) {
            Log.i(TAG, "Registering squeeze sensor")
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
        } else {
            Log.i(TAG, "Unregistering squeeze sensor")
            sensorManager.unregisterListener(this, sensor)
            handler.removeCallbacks(longSqueezeRunnable)
            inSqueeze = false
        }
        edgeRegistered = register
    }

    private fun setProximityRegistered(register: Boolean) {
        val sensor = proximitySensor ?: return
        if (register == proximityRegistered) return

        if (register) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
        } else {
            sensorManager.unregisterListener(this, sensor)
            proximityNear = false
        }
        proximityRegistered = register
    }

    private fun canRunAction(key: String, action: Action): Boolean {
        if (!isActionSet(key) || !action.canRun()) return false
        return powerManager.isInteractive() || (allowScreenOff && action.canRunWhenScreenOff())
    }

    // Ignore squeezes while ringing or while holding the phone to the ear
    private fun isBlockedByCall() = when (callState) {
        TelephonyManager.CALL_STATE_RINGING -> true
        TelephonyManager.CALL_STATE_OFFHOOK -> proximityNear
        else -> false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor == proximitySensor) {
            proximityNear = event.values[0] < event.sensor.maximumRange
            return
        }
        if (event.sensor != edgeSensor) return

        wakeLock.acquire(WAKELOCK_TIMEOUT_MS)
        val time = event.timestamp / 1000000L
        when (event.values[0]) {
            EDGE_EVENT_DOWN -> onSqueezeDown(time)
            EDGE_EVENT_UP -> onSqueezeUp(time, event.values.getOrElse(1) { 0f })
            EDGE_EVENT_CANCEL -> onSqueezeCancel(time)
            else -> Log.w(TAG, "Unknown squeeze event ${event.values[0]}")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    private fun onSqueezeDown(time: Long) {
        if (time - lastReleaseTime < DOWN_DEBOUNCE_MS) {
            Log.d(TAG, "Ignoring squeeze right after release")
            return
        }
        if (isBlockedByCall()) {
            Log.d(TAG, "Ignoring squeeze during call")
            return
        }
        if (!canRunAction(shortKey, shortAction) && !canRunAction(longKey, longAction)) {
            return
        }

        inSqueeze = true
        downTime = time
        vibrate(vibSqueeze)
        handler.removeCallbacks(longSqueezeRunnable)
        handler.postDelayed(longSqueezeRunnable, LONG_SQUEEZE_MS)
    }

    private fun onSqueezeUp(time: Long, force: Float) {
        lastReleaseTime = time
        handler.removeCallbacks(longSqueezeRunnable)
        if (!inSqueeze) return
        inSqueeze = false

        val duration = time - downTime
        val isLong = duration >= LONG_SQUEEZE_MS
        Log.i(TAG, "Squeeze released after $duration ms, force $force, long=$isLong")

        if (isBlockedByCall()) return
        if (isLong) {
            runAction(longKey, longAction)
        } else {
            runAction(shortKey, shortAction)
        }
    }

    private fun onSqueezeCancel(time: Long) {
        lastReleaseTime = time
        handler.removeCallbacks(longSqueezeRunnable)
        inSqueeze = false
    }

    private fun runAction(key: String, action: Action) {
        if (!canRunAction(key, action)) return

        Log.i(TAG, "Running action $key")
        vibrate(vibAction)
        try {
            action.run()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to run action $key", e)
        }
    }

    private fun vibrate(effect: VibrationEffect) {
        if (vibration) {
            vibrator.vibrate(effect, vibAttributes)
        }
    }

    private val longSqueezeRunnable = Runnable {
        if (inSqueeze && canRunAction(longKey, longAction)) {
            vibrate(vibSqueeze)
        }
    }

    private val callStateCallback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            callState = state
            setProximityRegistered(state == TelephonyManager.CALL_STATE_OFFHOOK)
        }
    }

    private val screenCallback = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    // The sensor hub may have been reset meanwhile
                    if (enabled || calibrating) writeThreshold()
                    updateRegistration()
                }
                Intent.ACTION_SCREEN_OFF -> updateRegistration()
            }
        }
    }

    companion object {
        private val vibSqueeze = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        private val vibAction = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        private val vibAttributes =
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
    }
}
