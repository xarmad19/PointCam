package com.pointcam.core.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.pointcam.core.common.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CompassSnapshot(
    val isAvailable: Boolean = false,
    val isReliable: Boolean = false,
    val needsCalibration: Boolean = false,
    val bearingDegrees: Float? = null,
    val cardinalDirection: String? = null
)

class CompassManager(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val _compassState = MutableStateFlow(CompassSnapshot())
    val compassState: StateFlow<CompassSnapshot> = _compassState.asStateFlow()

    private var gravity: FloatArray? = null
    private var geomagnetic: FloatArray? = null
    private var currentAccuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH

    fun start() {
        val mgr = sensorManager ?: return
        if (rotationSensor != null) {
            mgr.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
            _compassState.value = _compassState.value.copy(isAvailable = true)
        } else if (accelSensor != null && magSensor != null) {
            mgr.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
            mgr.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI)
            _compassState.value = _compassState.value.copy(isAvailable = true)
        } else {
            _compassState.value = CompassSnapshot(isAvailable = false)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                val rotMatrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                val orientation = FloatArray(3)
                SensorManager.getOrientation(rotMatrix, orientation)
                val deg = ((Math.toDegrees(orientation[0].toDouble()).toFloat() % 360f) + 360f) % 360f
                updateBearing(deg)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                gravity = event.values.clone()
                computeFromAccelMag()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                geomagnetic = event.values.clone()
                computeFromAccelMag()
            }
        }
    }

    private fun computeFromAccelMag() {
        val g = gravity ?: return
        val m = geomagnetic ?: return
        val r = FloatArray(9)
        val i = FloatArray(9)
        if (SensorManager.getRotationMatrix(r, i, g, m)) {
            val orientation = FloatArray(3)
            SensorManager.getOrientation(r, orientation)
            val deg = ((Math.toDegrees(orientation[0].toDouble()).toFloat() % 360f) + 360f) % 360f
            updateBearing(deg)
        }
    }

    private fun updateBearing(deg: Float) {
        val reliable = currentAccuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        _compassState.value = CompassSnapshot(
            isAvailable = true,
            isReliable = reliable,
            needsCalibration = currentAccuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW,
            bearingDegrees = deg,
            cardinalDirection = Formatters.bearingToCardinal(deg)
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        currentAccuracy = accuracy
    }
}
