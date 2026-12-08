/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.edgesense.settings

import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

import org.lineageos.edgesense.EDGE_THD_BASE
import org.lineageos.edgesense.EDGE_THD_STEP
import org.lineageos.edgesense.R
import org.lineageos.edgesense.SENSITIVITY_MAX
import org.lineageos.edgesense.getDePrefs

private const val EDGE_SENSOR_NAME = "hTC Edge Gesture"
private const val EDGE_EVENT_DOWN = 1.0f
private const val EDGE_EVENT_UP = 2.0f

private const val MIN_SQUEEZES = 3
// Threshold between the softest and the firmest learnt squeeze, so that
// the usual squeeze of the user still passes it
private const val LEARN_RATIO = 0.75f
private const val THRESHOLD_MAX = EDGE_THD_BASE + EDGE_THD_STEP * (SENSITIVITY_MAX + 1)

class CalibrationActivity : ComponentActivity(), SensorEventListener {
    private lateinit var prefs: SharedPreferences
    private lateinit var sensorManager: SensorManager
    private var sensor: Sensor? = null

    private val peaks = mutableStateListOf<Float>()
    // Force of the last squeeze in squeeze force levels
    private var force by mutableFloatStateOf(0f)
    private var squeezing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getDePrefs()
        sensorManager = getSystemService(SensorManager::class.java)
        sensor = sensorManager.getSensorList(Sensor.TYPE_ALL)
                .firstOrNull { it.name == EDGE_SENSOR_NAME }

        setContent {
            DynamicTheme {
                CalibrationScreen(
                    squeezes = peaks.size,
                    force = force,
                    squeezing = squeezing,
                    onSave = {
                        commit()
                        finish()
                    },
                    onReset = { reset() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The service drops the threshold to the minimum and stops handling squeezes
        prefs.edit().putBoolean(getString(R.string.pref_key_calibrating), true).commit()
        sensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        prefs.edit().putBoolean(getString(R.string.pref_key_calibrating), false).commit()
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.values[0]) {
            EDGE_EVENT_DOWN -> squeezing = true
            EDGE_EVENT_UP -> {
                squeezing = false
                val peak = event.values.getOrElse(1) { 0f }
                if (peak <= 0f) return
                peaks.add(peak)
                force = ((peak - EDGE_THD_BASE) / EDGE_THD_STEP)
                        .coerceIn(0f, SENSITIVITY_MAX.toFloat())
            }
            else -> squeezing = false
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    private fun reset() {
        peaks.clear()
        force = 0f
    }

    private fun commit() {
        val min = peaks.min()
        val max = peaks.max()
        val learnt = (min + (max - min) * LEARN_RATIO).toInt()
                .coerceIn(EDGE_THD_BASE, THRESHOLD_MAX - 1)
        // Keep the slider steps and move the whole scale onto the learnt force
        val level = ((learnt - EDGE_THD_BASE) / EDGE_THD_STEP).coerceAtMost(SENSITIVITY_MAX)
        val offset = learnt - EDGE_THD_BASE - EDGE_THD_STEP * level
        prefs.edit()
                .putInt(getString(R.string.pref_key_sensitivity), level)
                .putInt(getString(R.string.pref_key_sensitivity_offset), offset)
                .commit()
    }
}

@Composable
private fun CalibrationScreen(
    squeezes: Int,
    force: Float,
    squeezing: Boolean,
    onSave: () -> Unit,
    onReset: () -> Unit,
) {
    val scale by animateFloatAsState(if (squeezing) 0.85f else 1f, tween(120))
    val shownForce by animateFloatAsState(force, tween(300))

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.setting_calibrate_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.calibration_instructions, MIN_SQUEEZES),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(32.dp))
            Image(
                painter = painterResource(R.drawable.lift_to_talk_24),
                contentDescription = null,
                modifier = Modifier.size(160.dp).scale(scale),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
            )
            Spacer(modifier = Modifier.height(32.dp))
            Column(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
                // Only the squeezes move it
                Slider(
                    value = shownForce,
                    onValueChange = {},
                    valueRange = 0f..SENSITIVITY_MAX.toFloat(),
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.setting_sensitivity_light),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.setting_sensitivity_firm),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (squeezes > 0) {
                    stringResource(R.string.calibration_progress, squeezes)
                } else {
                    ""
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onSave, enabled = squeezes >= MIN_SQUEEZES) {
                Text(stringResource(R.string.calibration_save))
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onReset, enabled = squeezes > 0) {
                Text(stringResource(R.string.calibration_reset))
            }
        }
    }
}

@Composable
private fun DynamicTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colorScheme =
        if (isSystemInDarkTheme()) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
