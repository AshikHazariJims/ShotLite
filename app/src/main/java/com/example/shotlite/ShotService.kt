package com.example.shotlite

import android.accessibilityservice.AccessibilityService
import android.content.ContentValues
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class ShotService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private lateinit var p: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var button: View? = null
    private var busy = false
    private var up = false
    private var dn = false
    private var fired = false

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != "x" && key != "y") buildButton()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        p = getSharedPreferences("cfg", MODE_PRIVATE)
        p.registerOnSharedPreferenceChangeListener(listener)
        buildButton()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (::p.isInitialized) p.unregisterOnSharedPreferenceChangeListener(listener)
        removeButton()
        return super.onUnbind(intent)
    }

    // ---------- Volume Up + Down ----------
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!::p.isInitialized || !p.getBoolean("volume", true)) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> up = down
            KeyEvent.KEYCODE_VOLUME_DOWN -> dn = down
            else -> return false
        }
        if (up && dn) {
            if (!fired) { fired = true; shoot() }
            return true
        }
        val consume = fired
        if (!up && !dn) fired = false
        return consume
    }

    // ---------- Floating button ----------
    private fun removeButton() {
        button?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        button = null
    }

    private fun buildButton() {
        removeButton()
        if (!p.getBoolean("button", true)) return
        val dm = resources.displayMetrics
        val px = (p.getInt("size", 40) * dm.density).toInt()
        val v = View(this)
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(p.getInt("color", 0xFF9E9E9E.toInt()))
        }
        v.alpha = p.getInt("alpha", 35) / 100f

        val lp = WindowManager.LayoutParams(
            px, px, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        val sx0 = p.getInt("x", -1)
        val sy0 = p.getInt("y", -1)
        lp.x = if (sx0 >= 0) sx0 else dm.widthPixels - px - (8 * dm.density).toInt()
        lp.y = if (sy0 >= 0) sy0 else dm.heightPixels / 3

        var startX = 0f; var startY = 0f; var origX = 0; var origY = 0; var moved = false
        v.setOnTouchListener { view, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX; startY = e.rawY; origX = lp.x; origY = lp.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - startX
                    val dy = e.rawY - startY
                    if (abs(dx) > 10 * dm.density || abs(dy) > 10 * dm.density) moved = true
                    if (moved) {
                        lp.x = origX + dx.toInt(); lp.y = origY + dy.toInt()
                        try { wm.updateViewLayout(view, lp) } catch (ex: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) shoot() else p.edit().putInt("x", lp.x).putInt("y", lp.y).apply()
                }
            }
            true
        }
        try { wm.addView(v, lp); button = v } catch (e: Exception) { }
    }

    // ---------- Screenshot ----------
    private fun shoot() {
        if (busy) return
        busy = true
        button?.visibility = View.INVISIBLE
        handler.postDelayed({
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    val hb = result.hardwareBuffer
                    val bmp = try {
                        Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    } catch (e: Exception) { null }
                    hb.close()
                    button?.visibility = View.VISIBLE
                    if (bmp == null) { finish(false); return }
                    Thread { finish(save(bmp)) }.start()
                }

                override fun onFailure(errorCode: Int) {
                    button?.visibility = View.VISIBLE
                    finish(false)
                }
            })
        }, 150)
    }

    private fun finish(ok: Boolean) {
        handler.post {
            if (ok && p.getBoolean("toast", false)) Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            handler.postDelayed({ busy = false }, 1000)
        }
    }

    private fun save(bmp: Bitmap): Boolean {
        return try {
            val name = "Screenshot_" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".png"
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Screenshots")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return false
            contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, done, null, null)
            true
        } catch (e: Exception) { false }
    }
}
