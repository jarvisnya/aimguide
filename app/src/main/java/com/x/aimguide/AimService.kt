package com.x.aimguide

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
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
 *  1. AimOverlayView   layar penuh, FLAG_NOT_TOUCHABLE -> menggambar garis
 *  2. HandleView x10   window kecil touchable -> C, T, 4 sudut meja, B1..B4
 *  3. BubbleView       toggle tampil/sembunyi + menu (tekan lama)
 *
 * Persegi meja menggantikan handle pocket: 4 sudut itu menentukan 6 mulut
 * pocket sekaligus lewat [TableGeom], jadi user hanya mengatur 2 bola.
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

        const val ACTION_TOGGLE_BLOCKER = "com.x.aimguide.TOGGLE_BLOCKER"
        const val ACTION_CLEAR_BLOCKERS = "com.x.aimguide.CLEAR_BLOCKERS"
        const val ACTION_TOGGLE_LONG = "com.x.aimguide.TOGGLE_LONG"
        const val ACTION_TOGGLE_BANK = "com.x.aimguide.TOGGLE_BANK"
        const val ACTION_RESET_TABLE = "com.x.aimguide.RESET_TABLE"
        const val EXTRA_INDEX = "index"
    }

    private lateinit var wm: WindowManager
    private lateinit var overlay: AimOverlayView
    private val handles = ArrayList<HandleView?>(AimState.HANDLE_COUNT)
    private lateinit var bubble: BubbleView
    private val bubbleParams = WindowManager.LayoutParams()
    private var menu: MenuView? = null

    private val state = AimState()
    private val ui = Handler(Looper.getMainLooper())
    private var screenW = 0
    private var screenH = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe()

        val command = intent?.action
        if (command == ACTION_TOGGLE_BLOCKER) {
            if (running) {
                state.toggleBlocker(intent.getIntExtra(EXTRA_INDEX, 0), screenW, screenH)
                ui.post { syncHandles(); overlay.invalidate() }
            }
            return START_STICKY
        }
        if (command == ACTION_CLEAR_BLOCKERS) {
            if (running) {
                state.clearBlockers()
                ui.post { syncHandles(); overlay.invalidate() }
            }
            return START_STICKY
        }
        if (command == ACTION_TOGGLE_LONG) {
            if (running) {
                state.longLine = !state.longLine
                state.save(this)
                ui.post { overlay.invalidate() }
            }
            return START_STICKY
        }
        if (command == ACTION_TOGGLE_BANK) {
            if (running) {
                state.showBank = !state.showBank
                state.save(this)
                ui.post { overlay.invalidate() }
            }
            return START_STICKY
        }
        if (command == ACTION_RESET_TABLE) {
            if (running) {
                state.resetTable(screenW, screenH)
                state.save(this)
                ui.post { syncHandles(); overlay.invalidate() }
            }
            return START_STICKY
        }

        if (running && ::overlay.isInitialized) return START_STICKY

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels

        state.load(this)

        // radius: nilai tersimpan, kalau belum ada pakai skala lebar layar
        state.ballR = Calib.handleRadius(this, screenW)

        if (!state.placed() || !state.tableSet()) state.placeDefaults(screenW, screenH)

        state.onChanged = {
            ui.post { syncHandles(); overlay.invalidate() }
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
        for (i in 0 until AimState.HANDLE_COUNT) handles.add(null)
        for (i in 0 until AimState.HANDLE_COUNT) createHandle(i)
    }

    private fun createHandle(i: Int): Boolean {
        val (x, y) = state.posOf(i)
        // handle penghalang yang belum dipakai: jangan buat window
        if (i >= AimState.BLOCKER_FIRST && x < 0f) return false
        if (x < 0f) return false

        val size = handleSize()
        val hv = HandleView(this, state, i)
        hv.onDragged = { overlay.invalidate() }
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
        lp.x = (x - size / 2f).roundToInt()
        lp.y = (y - size / 2f).roundToInt()

        return try {
            wm.addView(hv, lp)
            handles[i] = hv
            true
        } catch (e: Exception) {
            Log.e(TAG, "handle $i gagal", e)
            false
        }
    }

    /**
     * Panel menu: pilih pocket (AUTO / P1..P6), bola penghalang B1..B4,
     * LONG (garis ke rail), BANK (lintasan pantul), CLR, TBL (reset meja).
     */
    private fun openMenu() {
        if (menu != null) { closeMenu(); return }

        val mv = MenuView(this)
        mv.state = state
        mv.onClose = { closeMenu() }
        mv.onCommand = { code ->
            when {
                code == "LONG" -> state.longLine = !state.longLine
                code == "BANK" -> state.showBank = !state.showBank
                code == "CLR" -> state.clearBlockers()
                code == "TBL" -> state.resetTable(screenW, screenH)
                code == "AUTO" -> state.pocketLock = AimState.POCKET_AUTO
                code.startsWith("P") -> {
                    val pi = code.drop(1).toIntOrNull() ?: -1
                    state.pocketLock = if (pi in 0..5) pi else AimState.POCKET_AUTO
                }
                code.startsWith("B") -> {
                    val bi = code.drop(1).toIntOrNull() ?: -1
                    if (bi in 0 until AimState.BLOCKER_COUNT) {
                        state.toggleBlocker(bi, screenW, screenH)
                    }
                }
            }
            state.save(this)
            syncHandles()
            overlay.invalidate()
            mv.invalidate()
        }

        val w = (screenW * 0.92f).roundToInt().coerceAtMost(1180)
        val h = (screenH * 0.34f).roundToInt().coerceIn(520, 900)

        val lp = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = ((screenW - w) / 2)
        // di bawah bubble supaya tidak menutupi bola putih di kiri atas
        lp.y = (screenH - h - (screenH * 0.06f)).roundToInt()

        try {
            wm.addView(mv, lp)
            menu = mv
        } catch (e: Exception) {
            Log.e(TAG, "menu gagal", e)
        }
    }

    private fun closeMenu() {
        val m = menu ?: return
        menu = null
        try { wm.removeView(m) } catch (_: Exception) {}
    }

    private fun addBubble() {
        bubble = BubbleView(this)
        bubble.active = true
        bubble.onTap = {
            overlay.show = !overlay.show
            bubble.active = overlay.show
            syncHandles()
        }
        bubble.onDrag = { dx, dy ->
            bubbleParams.x = (bubbleParams.x + dx).roundToInt()
            bubbleParams.y = (bubbleParams.y + dy).roundToInt()
            try { wm.updateViewLayout(bubble, bubbleParams) } catch (_: Exception) {}
        }
        bubble.onLongPress = { openMenu() }

        val size = 132
        bubbleParams.width = size
        bubbleParams.height = size
        bubbleParams.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        bubbleParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        bubbleParams.format = PixelFormat.TRANSLUCENT
        bubbleParams.gravity = Gravity.TOP or Gravity.START
        // sudut kanan-atas: paling jarang dipakai untuk meja, tidak menutupi
        // bola putih yang biasanya di kiri
        bubbleParams.x = screenW - size - 12
        bubbleParams.y = (screenH * 0.06f).roundToInt()

        try {
            wm.addView(bubble, bubbleParams)
        } catch (e: Exception) {
            Log.e(TAG, "bubble gagal", e)
        }
    }

    /** Sinkronkan posisi + visibilitas semua window handle. */
    private fun syncHandles() {
        val size = handleSize()
        val wantVisible = overlay.show
        for (i in 0 until AimState.HANDLE_COUNT) {
            val (x, y) = state.posOf(i)
            var hv = handles.getOrNull(i)

            // handle penghalang yang baru diaktifkan: buat window-nya sekarang
            if (hv == null) {
                if (x >= 0f) {
                    createHandle(i)
                    val nv = handles.getOrNull(i) ?: continue
                    nv.visibility =
                        if (wantVisible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                }
                continue
            }

            // handle penghalang yang dimatikan: buang window-nya
            if (i >= AimState.BLOCKER_FIRST && x < 0f) {
                try { wm.removeView(hv) } catch (_: Exception) {}
                handles[i] = null
                continue
            }

            val lp = hv.layoutParams as? WindowManager.LayoutParams ?: continue
            lp.x = (x - size / 2f).roundToInt()
            lp.y = (y - size / 2f).roundToInt()
            if (lp.width != size) { lp.width = size; lp.height = size }
            try {
                hv.visibility = if (wantVisible) android.view.View.VISIBLE
                else android.view.View.INVISIBLE
                wm.updateViewLayout(hv, lp)
            } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {
        running = false
        for (h in handles) {
            if (h != null) try { wm.removeView(h) } catch (_: Exception) {}
        }
        handles.clear()
        if (::bubble.isInitialized) try { wm.removeView(bubble) } catch (_: Exception) {}
        if (::overlay.isInitialized) {
            try { wm.removeView(overlay) } catch (_: Exception) {}
        }
        state.save(this)
        Log.d(TAG, "service manual dimatikan")
        super.onDestroy()
    }
}
