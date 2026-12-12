package com.example.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class LevelReading(
    val rollDegrees: Float,
    val pitchDegrees: Float,
    val isLevel: Boolean
)

class SensorTelemetryManager(context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun observeLevel(): Flow<LevelReading> = callbackFlow {
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accel == null) {
            trySend(LevelReading(0f, 0f, true))
            close()
            return@callbackFlow
        }

        var smoothedRoll = 0f
        var smoothedPitch = 0f
        val alpha = 0.18f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0].toDouble()
                val ay = event.values[1].toDouble()
                val az = event.values[2].toDouble()

                val roll = Math.toDegrees(atan2(-ax, hypot(ay, az))).toFloat()
                val pitch = Math.toDegrees(atan2(az, hypot(ax, ay))).toFloat()

                smoothedRoll += alpha * (roll - smoothedRoll)
                smoothedPitch += alpha * (pitch - smoothedPitch)

                val level = abs(smoothedRoll) <= 1.6f
                trySend(
                    LevelReading(
                        rollDegrees = smoothedRoll,
                        pitchDegrees = smoothedPitch,
                        isLevel = level
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }
}
