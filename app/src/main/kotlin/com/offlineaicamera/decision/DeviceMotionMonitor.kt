package com.offlineaicamera.decision

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class DeviceMotionState(
    val rollDegrees: Float = 0f,        // Horizon tilt (-180..180)
    val pitchDegrees: Float = 0f,       // Forward/backward tilt (-90..90)
    val accelVariance: Float = 0f,      // Stability proxy
    val isHandheldStable: Boolean = true,
    val isTripodStable: Boolean = false
)

/**
 * Tracks phone orientation and physical shake using the hardware accelerometer
 * and gyroscope (present on the Redmi Note 14 4G).
 */
class DeviceMotionMonitor(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val recentMagnitudes = ArrayDeque<Float>(24)

    @Volatile
    var currentState: DeviceMotionState = DeviceMotionState()
        private set

    fun start() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        recentMagnitudes.clear()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val mag = sqrt(x * x + y * y + z * z)

        if (recentMagnitudes.size >= 20) recentMagnitudes.removeFirst()
        recentMagnitudes.addLast(mag)

        val mean = recentMagnitudes.average().toFloat()
        val variance = recentMagnitudes.map { (it - mean) * (it - mean) }.average().toFloat()
        val stdDev = sqrt(variance)

        // Portrait orientation roll relative to vertical axis
        val roll = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        val pitch = Math.toDegrees(atan2(z.toDouble(), sqrt((x * x + y * y).toDouble()))).toFloat()

        currentState = DeviceMotionState(
            rollDegrees = roll,
            pitchDegrees = pitch,
            accelVariance = stdDev,
            isHandheldStable = stdDev < 0.35f,
            isTripodStable = stdDev < 0.08f
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun isHorizonLevel(toleranceDegrees: Float = 2.0f): Boolean =
        abs(currentState.rollDegrees) <= toleranceDegrees
}
