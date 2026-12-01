package com.spzgroup.spz.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

// Uses the accelerometer to notice when the phone is placed face down.
class FlipDetector(
    context: Context,
    private val onFaceDown: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    // Remembers that we already reacted, so one flip pauses only once
    private var isFaceDown = false

    val isAvailable: Boolean get() = accelerometer != null

    fun start() {
        val sensor = accelerometer ?: return
        sensorManager.unregisterListener(this)
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        isFaceDown = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Face down on a table: gravity (about 9.8) points out of the screen's back, so z is negative
        if (!isFaceDown && z < -8f && abs(x) < 3f && abs(y) < 3f) {
            isFaceDown = true
            onFaceDown()
        } else if (isFaceDown && z > -5f) {
            // Picked up again, ready for the next flip
            isFaceDown = false
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}