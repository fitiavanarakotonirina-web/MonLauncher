package com.example.launcher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

object Tools {

    private fun launch(ctx: Context, i: Intent) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
        }
    }

    fun canWriteSettings(ctx: Context): Boolean = Settings.System.canWrite(ctx)

    fun requestWriteSettings(ctx: Context) {
        launch(
            ctx,
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName))
        )
    }

    fun hasDndAccess(ctx: Context): Boolean =
        ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun requestDndAccess(ctx: Context) {
        launch(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    fun dndFilter(level: Int): Int = when (level) {
        0 -> NotificationManager.INTERRUPTION_FILTER_ALL
        1 -> NotificationManager.INTERRUPTION_FILTER_ALARMS
        else -> NotificationManager.INTERRUPTION_FILTER_NONE
    }

    fun setDnd(ctx: Context, level: Int): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return false
        return try {
            nm.setInterruptionFilter(dndFilter(level))
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getBrightness(ctx: Context): Int = try {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    } catch (e: Exception) {
        128
    }

    fun getBrightnessMode(ctx: Context): Int = try {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
    } catch (e: Exception) {
        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
    }

    fun setBrightness(ctx: Context, v: Int) {
        if (!canWriteSettings(ctx)) return
        try {
            Settings.System.putInt(
                ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                v.coerceIn(1, 255)
            )
        } catch (e: Exception) {
        }
    }

    fun setAutoBrightness(ctx: Context) {
        if (!canWriteSettings(ctx)) return
        try {
            Settings.System.putInt(
                ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            )
        } catch (e: Exception) {
        }
    }

    fun restoreBrightness(ctx: Context, value: Int, mode: Int) {
        if (!canWriteSettings(ctx)) return
        try {
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
        } catch (e: Exception) {
        }
    }

    fun autoRotate(ctx: Context): Boolean = try {
        Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION) == 1
    } catch (e: Exception) {
        true
    }

    fun setAutoRotate(ctx: Context, on: Boolean) {
        if (!canWriteSettings(ctx)) return
        try {
            Settings.System.putInt(
                ctx.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (on) 1 else 0
            )
        } catch (e: Exception) {
        }
    }

    fun setScreenTimeout(ctx: Context, ms: Int) {
        if (!canWriteSettings(ctx)) return
        try {
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
        } catch (e: Exception) {
        }
    }

    fun getMediaVolume(ctx: Context): Int = try {
        val am = ctx.getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max > 0) am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max else 0
    } catch (e: Exception) {
        0
    }

    fun setMediaVolume(ctx: Context, pct: Int) {
        try {
            val am = ctx.getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, pct.coerceIn(0, 100) * max / 100, 0)
        } catch (e: Exception) {
        }
    }

    private fun torchId(ctx: Context): String? {
        val cm = ctx.getSystemService(CameraManager::class.java)
        for (id in cm.cameraIdList) {
            val c = cm.getCameraCharacteristics(id)
            val flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val back = c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            if (flash && back) return id
        }
        return null
    }

    fun hasTorch(ctx: Context): Boolean = try {
        torchId(ctx) != null
    } catch (e: Exception) {
        false
    }

    fun setTorch(ctx: Context, on: Boolean): Boolean {
        return try {
            val id = torchId(ctx) ?: return false
            ctx.getSystemService(CameraManager::class.java).setTorchMode(id, on)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun openMobileData(ctx: Context) {
        val action = if (Build.VERSION.SDK_INT >= 29) {
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        } else {
            Settings.ACTION_WIRELESS_SETTINGS
        }
        launch(ctx, Intent(action))
    }
}

object GameMode {

    fun isOn(p: android.content.SharedPreferences): Boolean = p.getBoolean("game_on", false)

    fun enable(ctx: Context) {
        val p = prefs(ctx)
        if (isOn(p)) return
        val e = p.edit()
        val nm = ctx.getSystemService(NotificationManager::class.java)

        if (p.getBoolean("game_dnd", true) && nm.isNotificationPolicyAccessGranted) {
            try {
                e.putInt("prev_filter", nm.currentInterruptionFilter)
                nm.setInterruptionFilter(Tools.dndFilter(p.getInt("game_dnd_level", 1)))
                e.putBoolean("did_dnd", true)
            } catch (ex: Exception) {
                e.putBoolean("did_dnd", false)
            }
        } else {
            e.putBoolean("did_dnd", false)
        }

        if (p.getBoolean("game_bright", true) && Tools.canWriteSettings(ctx)) {
            e.putInt("prev_bright", Tools.getBrightness(ctx))
            e.putInt("prev_bmode", Tools.getBrightnessMode(ctx))
            Tools.setBrightness(ctx, p.getInt("game_bright_val", 128))
            e.putBoolean("did_bright", true)
        } else {
            e.putBoolean("did_bright", false)
        }

        if (p.getBoolean("game_rot", false) && Tools.canWriteSettings(ctx)) {
            e.putBoolean("prev_rot", Tools.autoRotate(ctx))
            Tools.setAutoRotate(ctx, false)
            e.putBoolean("did_rot", true)
        } else {
            e.putBoolean("did_rot", false)
        }

        if (p.getBoolean("game_vol", false)) {
            e.putInt("prev_vol", Tools.getMediaVolume(ctx))
            Tools.setMediaVolume(ctx, p.getInt("game_vol_val", 50))
            e.putBoolean("did_vol", true)
        } else {
            e.putBoolean("did_vol", false)
        }

        e.putBoolean("game_on", true).apply()
    }

    fun disable(ctx: Context) {
        val p = prefs(ctx)
        if (!isOn(p)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)

        if (p.getBoolean("did_dnd", false)) {
            try {
                val f = p.getInt("prev_filter", NotificationManager.INTERRUPTION_FILTER_ALL)
                nm.setInterruptionFilter(if (f > 0) f else NotificationManager.INTERRUPTION_FILTER_ALL)
            } catch (ex: Exception) {
            }
        }
        if (p.getBoolean("did_bright", false)) {
            Tools.restoreBrightness(ctx, p.getInt("prev_bright", 128), p.getInt("prev_bmode", 1))
        }
        if (p.getBoolean("did_rot", false)) {
            Tools.setAutoRotate(ctx, p.getBoolean("prev_rot", true))
        }
        if (p.getBoolean("did_vol", false)) {
            Tools.setMediaVolume(ctx, p.getInt("prev_vol", 50))
        }
        p.edit().putBoolean("game_on", false).apply()
    }
}
