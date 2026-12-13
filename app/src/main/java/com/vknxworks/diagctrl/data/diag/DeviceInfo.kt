package com.vknxworks.diagctrl.data.diag

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.view.Display
import com.vknxworks.diagctrl.R

/**
 * What phone this is, for the Device tab and the top of every report. Nothing that identifies the person or
 * this exact phone (no serial number, IMEI or account): only the model and its specifications.
 */
object DeviceInfo {
    fun name(): String {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        return if (Build.MODEL.startsWith(maker, ignoreCase = true)) Build.MODEL else "$maker ${Build.MODEL}"
    }

    fun collect(context: Context): List<Detail> {
        val s = { id: Int -> context.getString(id) }
        val out = mutableListOf<Detail>()
        out += Detail(s(R.string.d_model), name())
        out += Detail(s(R.string.d_codename), Build.DEVICE)
        out += Detail(s(R.string.d_android), "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        Build.VERSION.SECURITY_PATCH.takeIf { it.isNotBlank() }?.let { out += Detail(s(R.string.d_patch), it) }
        out += Detail(s(R.string.d_build), Build.DISPLAY)
        val soc = listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).filter { it.isNotBlank() && it != Build.UNKNOWN }.joinToString(" ")
        if (soc.isNotBlank()) out += Detail(s(R.string.d_chipset), soc)
        out += Detail(s(R.string.d_cores), Runtime.getRuntime().availableProcessors().toString())
        ram(context)?.let { out += Detail(s(R.string.d_ram), it) }
        storage(context)?.let { out += Detail(s(R.string.d_storage), it) }
        display(context)?.let { out += Detail(s(R.string.d_display), it) }
        refreshRates(context)?.let { out += Detail(s(R.string.d_refresh), it) }
        runCatching {
            val cams = context.getSystemService(CameraManager::class.java)?.cameraIdList?.size ?: 0
            out += Detail(s(R.string.d_cameras), cams.toString())
        }
        runCatching {
            val sensors = context.getSystemService(SensorManager::class.java)?.getSensorList(android.hardware.Sensor.TYPE_ALL)?.size ?: 0
            out += Detail(s(R.string.d_sensors), sensors.toString())
        }
        return out
    }

    fun ram(context: Context): String? = runCatching {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info) ?: return null
        val sold = Fmt.marketedRamGb(info.totalMem)
        if (sold != null) context.getString(R.string.d_ram_value, sold, Fmt.bytes(info.totalMem)) else Fmt.bytes(info.totalMem)
    }.getOrNull()

    /** The storage size the phone is sold with (as Android reports it), and how much is free. */
    fun storage(context: Context): String? = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = runCatching {
            context.getSystemService(StorageStatsManager::class.java)!!.getTotalBytes(StorageManager.UUID_DEFAULT)
        }.getOrDefault(stat.totalBytes)
        context.getString(R.string.d_storage_value, Fmt.bytes(total), Fmt.bytes(stat.availableBytes))
    }.getOrNull()

    private fun mainDisplay(context: Context): Display? =
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    fun display(context: Context): String? = runCatching {
        val d = mainDisplay(context) ?: return null
        // The largest mode is the panel's full resolution, whatever resolution the phone is set to now.
        val best = d.supportedModes.maxByOrNull { it.physicalWidth.toLong() * it.physicalHeight } ?: d.mode
        val w = minOf(best.physicalWidth, best.physicalHeight)
        val h = maxOf(best.physicalWidth, best.physicalHeight)
        val hdr = if (Build.VERSION.SDK_INT >= 34) d.mode.supportedHdrTypes.isNotEmpty() else false
        "$w × $h" + if (hdr) " · HDR" else ""
    }.getOrNull()

    fun refreshRates(context: Context): String? = runCatching {
        val d = mainDisplay(context) ?: return null
        val rates = d.supportedModes.map { Math.round(it.refreshRate) }.distinct().sorted()
        if (rates.isEmpty()) null else rates.joinToString(" / ") + " Hz"
    }.getOrNull()
}
