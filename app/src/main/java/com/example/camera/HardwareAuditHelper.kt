package com.example.camera

import android.app.ActivityManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.example.model.HardwareAuditInfo
import java.util.Locale
import kotlin.math.roundToInt

object HardwareAuditHelper {

    fun collectAudit(context: Context): HardwareAuditInfo {
        val model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase(Locale.US) }} ${Build.MODEL}".trim()
        val androidVer = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        val ramGb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            val gb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.2f GB", gb)
        }.getOrDefault("-- GB")

        var frontMp = "-- MP"
        var rearMp = "-- MP"
        var isoRange = 100..1600
        var supportsManual = false

        runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val pixelSize = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val mpText = if (pixelSize != null) {
                    val mp = (pixelSize.width.toDouble() * pixelSize.height.toDouble()) / 1_000_000.0
                    "${mp.roundToInt()} MP (${pixelSize.width}×${pixelSize.height})"
                } else {
                    "-- MP"
                }

                if (facing == CameraCharacteristics.LENS_FACING_FRONT && frontMp == "-- MP") {
                    frontMp = mpText
                } else if (facing == CameraCharacteristics.LENS_FACING_BACK && rearMp == "-- MP") {
                    rearMp = mpText
                    chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let { range ->
                        isoRange = range.lower..range.upper
                    }
                    val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                    supportsManual = caps?.contains(
                        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
                    ) == true
                }
            }
        }

        return HardwareAuditInfo(
            deviceModel = model,
            androidVersion = androidVer,
            frontMpLabel = frontMp,
            rearMpLabel = rearMp,
            totalRamGb = ramGb,
            isoRange = isoRange,
            supportsManualSensor = supportsManual
        )
    }
}
