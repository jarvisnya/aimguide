package com.x.aimguide

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * Mode MANUAL: tidak butuh MediaProjection sama sekali.
 *
 * Susunan window:
 *  1. AimOverlayView  layar penuh, FLAG_NOT_TOUCHABLE -> menggambar garis
 *  2. HandleView x3   window kecil touchable -> drag C, T, P
 *  3. BubbleView      toggle tampil/sembunyi
 *
 * Karena window pasif tembus sentuh dan handle hanya menempati area kecil,
 * game di bawah tetap menerima semua interaksi selain saat jari tepat di
 * handle. Ini menghindari toggling flag full-screen yang bikin tap hilang.
 */
class AimService : Service() {

    companion object {
        const val TAG = "AimGuide"
        const val CH = "aimguide_manual"
        const val NOTIF_ID = 2

        @Volatile var running = false
    }

    private lateinit var wm: WindowManager
    private lateinit var overlay: AimOverlayView
    private val handles = ArrayList<HandleView>(3)
    private lateinit var bubble: BubbleView
    private val bubbleParams = WindowManager.LayoutParams()

    private val state = AimState()
    private val ui = Handler(Looper.getMainLooper())
    private var screenW = 0
    private var screenH = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe()
        if (running && ::overlay.isInitialized) return START_STICKY

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels

        state.load(this)
        state.ballR = Calib.handleRadius(this, screenW)
        state.onChanged = {
            ui.post { syncHandlePositions(); overlay.invalidate() }
        }

        if (!state.placed()) {
            state.placeDefaults(screenW, screenH)
        }

        addOverlay()
        addHandles()
        addBubble()

        running = true
        Log.d(TAG, "mode manual aktif ${screenW}x${screenH} R=${state.ballR}")
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "AimGuide manual", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CH)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val n = builder
            .setContentTitle(getString(R.string.notif_title_manual))
            .setContentText(getString(R.string.notif_text_manual))
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, n)
    }

    private fun overlayFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun addOverlay() {
        overlay = AimOverlayView(this)
        overlay.state = state

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            overlayFlags(),
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        try {
            wm.addView(overlay, lp)
        } catch (e: Exception) {
            Log.e(TAG, "overlay gagal", e)
        }
    }

    private fun handleSize(): Int =
        (state.ballR * 2.4f).roundToInt().coerceIn(96, 260)

    private fun addHandles() {
        val size = handleSize()
        for (i in 0..2) {
            val hv = HandleView(this, state, i)
            hv.onDragged = {
                overlay.invalidate()
            }
            hv.onDragEnd = {
                state.save(this)
                overlay.invalidate()
            }

            val lp = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            val (x, y) = state.posOf(i)
            lp.x = (x - size / 2f).roundToInt()
            lp.y = (y - size / 2f).roundToInt()

            try {
                wm.addView(hv, lp)
                handles.add(hv)
            } catch (e: Exception) {
                Log.e(TAG, "handle $i gagal", e)
            }
        }
    }

    private fun addBubble() {
        bubble = BubbleView(this)
        bubble.active = true
        bubble.onTap = {
            overlay.show = !overlay.show
            bubble.active = overlay.show
            for (h in handles) h.visibility = if (overlay.show) android.view.View.VISIBLE
            else android.view.View.INVISIBLE
        }
        bubble.onDrag = { dx, dy ->
            bubbleParams.x = (bubbleParams.x + dx).roundToInt()
            bubbleParams.y = (bubbleParams.y + dy).roundToInt()
            try { wm.updateViewLayout(bubble, bubbleParams) } catch (_: Exception) {}
        }

        val size = 132
        bubbleParams.width = size
        bubbleParams.height = size
        bubbleParams.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        bubbleParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        bubbleParams.format = PixelFormat.TRANSLUCENT
        bubbleParams.gravity = Gravity.TOP or Gravity.START
        bubbleParams.x = 30
        bubbleParams.y = (screenH * 0.22f).roundToInt()

        try {
            wm.addView(bubble, bubbleParams)
        } catch (e: Exception) {
            Log.e(TAG, "bubble gagal", e)
        }
    }

    /** Sinkronkan posisi window handle setelah state berubah. */
    private fun syncHandlePositions() {
        val size = handleSize()
        for ((i, hv) in handles.withIndex()) {
            val lp = hv.layoutParams as? WindowManager.LayoutParams ?: continue
            val (x, y) = state.posOf(i)
            lp.x = (x - size / 2f).roundToInt()
            lp.y = (y - size / 2f).roundToInt()
            if (lp.width != size) { lp.width = size; lp.height = size }
            try { wm.updateViewLayout(hv, lp) } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {
        running = false
        for (h in handles) {
            try { wm.removeView(h) } catch (_: Exception) {}
        }
        handles.clear()
        try { wm.removeView(bubble) } catch (_: Exception) {}
        if (::overlay.isInitialized) {
            try { wm.removeView(overlay) } catch (_: Exception) {}
        }
        state.save(this)
        Log.d(TAG, "service manual dimatikan")
        super.onDestroy()
    }
}
