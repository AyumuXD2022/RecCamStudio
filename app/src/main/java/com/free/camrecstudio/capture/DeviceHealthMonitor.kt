package com.free.camrecstudio.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat

/** Qué tan caliente está el teléfono. */
enum class HeatLevel { NORMAL, WARM, HOT }

/** Estado de la batería y la temperatura mientras se graba o transmite. */
data class DeviceHealth(
    val batteryPercent: Int,
    val charging: Boolean,
    val heat: HeatLevel
) {
    /** Batería baja: 15 % o menos y sin cargador. */
    val lowBattery: Boolean get() = !charging && batteryPercent in 0..LOW_BATTERY_PERCENT

    /** Batería casi agotada: hay que cerrar la grabación antes de que el teléfono se apague. */
    val criticalBattery: Boolean get() = !charging && batteryPercent in 0..CRITICAL_BATTERY_PERCENT

    /** Hay algo que avisar al usuario. */
    val hasWarning: Boolean get() = lowBattery || heat != HeatLevel.NORMAL

    companion object {
        const val LOW_BATTERY_PERCENT = 15
        const val CRITICAL_BATTERY_PERCENT = 3
    }
}

/**
 * Vigila la batería y la temperatura del teléfono.
 *
 *  - Batería: el aviso del sistema ACTION_BATTERY_CHANGED (nivel, cargando, temperatura).
 *  - Calor: en Android 10+ el estado térmico oficial del sistema
 *    (PowerManager), que tiene en cuenta todo el teléfono; en Android 7–9,
 *    la temperatura de la batería.
 *
 * Llama a [onChange] en el hilo principal cada vez que algo cambia.
 */
class DeviceHealthMonitor(
    private val context: Context,
    private val onChange: (DeviceHealth) -> Unit
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    private var batteryPercent = -1
    private var charging = true
    private var batteryTempTenths = 0 // décimas de °C
    private var thermalStatus = 0 // PowerManager.THERMAL_STATUS_NONE

    private var lastReported: DeviceHealth? = null
    private var started = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) = readBattery(intent)
    }

    // Se guarda como Any para no tocar la clase en Android < 10 (no existe ahí).
    private var thermalListener: Any? = null

    fun start() {
        if (started) return
        started = true

        // Este aviso es "sticky": al registrarnos recibimos el estado actual al instante.
        ContextCompat.registerReceiver(
            context,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )?.let { readBattery(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatus = powerManager.currentThermalStatus
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                thermalStatus = status
                report()
            }
            powerManager.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
            thermalListener = listener
            report()
        }
    }

    fun stop() {
        if (!started) return
        started = false
        try {
            context.unregisterReceiver(batteryReceiver)
        } catch (_: IllegalArgumentException) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (thermalListener as? PowerManager.OnThermalStatusChangedListener)?.let {
                powerManager.removeThermalStatusListener(it)
            }
        }
        thermalListener = null
        lastReported = null
    }

    private fun readBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) batteryPercent = level * 100 / scale
        charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        batteryTempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        report()
    }

    private fun currentHeat(): HeatLevel {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return when {
                thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> HeatLevel.HOT
                thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> HeatLevel.WARM
                else -> HeatLevel.NORMAL
            }
        }
        // Android 7–9: solo tenemos la temperatura de la batería.
        return when {
            batteryTempTenths >= HOT_BATTERY_TEMP -> HeatLevel.HOT
            batteryTempTenths >= WARM_BATTERY_TEMP -> HeatLevel.WARM
            else -> HeatLevel.NORMAL
        }
    }

    private fun report() {
        if (!started || batteryPercent < 0) return
        val health = DeviceHealth(batteryPercent, charging, currentHeat())
        if (health != lastReported) {
            lastReported = health
            onChange(health)
        }
    }

    companion object {
        private const val WARM_BATTERY_TEMP = 420 // 42 °C
        private const val HOT_BATTERY_TEMP = 470 // 47 °C
    }
}
