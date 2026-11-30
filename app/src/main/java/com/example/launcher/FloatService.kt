package com.example.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import kotlin.math.abs

class FloatService : Service() {

    companion object {
        private const val CHANNEL = "float"

        fun sync(ctx: Context) {
            val p = prefs(ctx)
            val i = Intent(ctx, FloatService::class.java)
            if (Modules.isOn(p, "float") && Settings.canDrawOverlays(ctx)) {
                ctx.startForegroundService(i)
            } else {
                ctx.stopService(i)
            }
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var p: SharedPreferences
    private var button: View? = null
    private var panel: View? = null

    private val lp = WindowManager.LayoutParams(
        0, 0,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    )

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "float_size" || key == "float_alpha" || key == "accent") applyStyle()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        p = prefs(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        p.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (button == null) addButton()
        return START_STICKY
    }

    override fun onDestroy() {
        p.unregisterOnSharedPreferenceChangeListener(listener)
        hidePanel()
        button?.let {
            try { wm.removeView(it) } catch (e: Exception) { }
        }
        button = null
package com.example.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import kotlin.math.abs

class FloatService : Service() {

    companion object {
        private const val CHANNEL = "float"

        fun sync(ctx: Context) {
            val p = prefs(ctx)
            val i = Intent(ctx, FloatService::class.java)
            if (Modules.isOn(p, "float") && Settings.canDrawOverlays(ctx)) {
                ctx.startForegroundService(i)
            } else {
                ctx.stopService(i)
            }
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var p: SharedPreferences
    private var button: View? = null
    private var panel: View? = null

    private val lp = WindowManager.LayoutParams(
        0, 0,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    )

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "float_size" || key == "float_alpha" || key == "accent") applyStyle()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        p = prefs(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        p.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (button == null) addButton()
        return START_STICKY
    }

    override fun onDestroy() {
        p.unregisterOnSharedPreferenceChangeListener(listener)
        hidePanel()
        button?.let {
            try { wm.removeView(it) } catch (e: Exception) { }
        }
        button = null
        super.onDestroy()
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bouton flottant", NotificationManager.IMPORTANCE_MIN)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("Bouton flottant actif")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun styleButton() {
        val v = button ?: return
        val size = dp(p.getFloat("float_size", 44f))
        lp.width = size
        lp.height = size
        val accent = ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)].toInt()
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
            setStroke(dp(2f), 0x99FFFFFF.toInt())
        }
        v.alpha = p.getFloat("float_alpha", 0.85f)
    }

    private fun applyStyle() {
        val v = button ?: return
        styleButton()
        try { wm.updateViewLayout(v, lp) } catch (e: Exception) { }
    }

    private fun addButton() {
        val v = View(this)
        button = v
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = p.getInt("float_x", dp(8f))
        lp.y = p.getInt("float_y", dp(200f))
        styleButton()

        v.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0
            var sy = 0
            var tx = 0f
            var ty = 0f
            var moved = false

            override fun onTouch(view: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = lp.x
                        sy = lp.y
                        tx = e.rawX
                        ty = e.rawY
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        if (moved) {
                            lp.x = sx + dx
                            lp.y = sy + dy
                            try { wm.updateViewLayout(view, lp) } catch (ex: Exception) { }
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            p.edit().putInt("float_x", lp.x).putInt("float_y", lp.y).apply()
                        } else {
                            showPanel()
                        }
                    }
                }
                return true
            }
        })

        try { wm.addView(v, lp) } catch (e: Exception) { }
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }

    private fun label(s: String, size: Float, color: Int): TextView =
        TextView(this).apply {
            this.text = s
            textSize = size
            setTextColor(color)
        }

    private fun showPanel() {
        if (panel != null) return
        val white = 0xFFEAECF2.toInt()
        val grey = 0xFF8B93A7.toInt()
        val accent = ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)].toInt()

        val root = FrameLayout(this)
        root.setBackgroundColor(0x99000000.toInt())
        root.setOnClickListener { hidePanel() }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(0xFF171B25.toInt(), 24f)
        card.setPadding(dp(20f), dp(18f), dp(20f), dp(18f))
        card.isClickable = true

        card.addView(label("Panneau rapide", 18f, white))

        for (m in Modules.all) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(8f), 0, dp(8f))

            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.addView(label(m.title, 15f, if (m.available) white else grey))
            if (!m.available) col.addView(label("bientôt", 11f, grey))
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val sw = Switch(this)
            sw.isChecked = Modules.isOn(p, m.id) && m.available
            sw.isEnabled = m.available
            sw.setOnCheckedChangeListener { _, on ->
                Modules.set(p, m.id, on)
                if (m.id == "float" && !on) {
                    hidePanel()
                    stopSelf()
                }
            }
            row.addView(sw)
            card.addView(row)
        }

        val open = label("Ouvrir le tableau de bord", 15f, 0xFFFFFFFF.toInt())
        open.gravity = Gravity.CENTER
        open.background = rounded(accent, 16f)
        open.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        open.setOnClickListener {
            hidePanel()
            val i = Intent(this, MainActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                .putExtra("dashboard", true)
            startActivity(i)
        }
        val openLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        openLp.topMargin = dp(14f)
        card.addView(open, openLp)

        val close = label("Fermer", 14f, grey)
        close.gravity = Gravity.CENTER
        close.setPadding(0, dp(12f), 0, dp(4f))
        close.setOnClickListener { hidePanel() }
        card.addView(close)

        val cardLp = FrameLayout.LayoutParams(
            dp(300f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        )
        root.addView(card, cardLp)

        val wlp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        panel = root
        try { wm.addView(root, wlp) } catch (e: Exception) { panel = null }
    }

    private fun hidePanel() {
        panel?.let {
            try { wm.removeView(it) } catch (e: Exception) { }
        }
        panel = null
    }
}￼Enter        super.onDestroy()
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bouton flottant", NotificationManager.IMPORTANCE_MIN)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("Bouton flottant actif")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun styleButton() {
        val v = button ?: return
        val size = dp(p.getFloat("float_size", 44f))
        lp.width = size
        lp.height = size
        val accent = ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)].toInt()
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
            setStroke(dp(2f), 0x99FFFFFF.toInt())
        }
        v.alpha = p.getFloat("float_alpha", 0.85f)
    }

    private fun applyStyle() {
        val v = button ?: return
        styleButton()
        try { wm.updateViewLayout(v, lp) } catch (e: Exception) { }
    }

    private fun addButton() {
        val v = View(this)
        button = v
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = p.getInt("float_x", dp(8f))
        lp.y = p.getInt("float_y", dp(200f))
        styleButton()

        v.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0
            var sy = 0
            var tx = 0f
            var ty = 0f
            var moved = false

            override fun onTouch(view: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = lp.x
                        sy = lp.y
                        tx = e.rawX
                  ty = e.rawY
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        if (moved) {
                            lp.x = sx + dx
                            lp.y = sy + dy
                            try { wm.updateViewLayout(view, lp) } catch (ex: Exception) { }
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            p.edit().putInt("float_x", lp.x).putInt("float_y", lp.y).apply()
                        } else {
                            showPanel()
                        }
                    }
                }
                return true
            }
        })

        try { wm.addView(v, lp) } catch (e: Exception) { }
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }

    private fun label(s: String, size: Float, color: Int): TextView =
        TextView(this).apply {
            this.text = s
            textSize = size
            setTextColor(color)
        }

    private fun showPanel() {
        if (panel != null) return
        val white = 0xFFEAECF2.toInt()
        val grey = 0xFF8B93A7.toInt()
        val accent = ACCENT_LIST[p.getInt("accent", 0).coerceIn(0, ACCENT_LIST.size - 1)].toInt()

        val root = FrameLayout(this)
        root.setBackgroundColor(0x99000000.toInt())
        root.setOnClickListener { hidePanel() }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(0xFF171B25.toInt(), 24f)
        card.setPadding(dp(20f), dp(18f), dp(20f), dp(18f))
        card.isClickable = true

        card.addView(label("Panneau rapide", 18f, white))

        for (m in Modules.all) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(8f), 0, dp(8f))

            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
