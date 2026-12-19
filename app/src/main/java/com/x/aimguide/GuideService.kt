package com.x.aimguide

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class GuideService : Service() {

    companion object {
        const val TAG = "AimGuide"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val CH = "aimguide"
        const val NOTIF_ID = 1

        @Volatile var running = false
    }

    private lateinit var wm: WindowManager
    private lateinit var overlay: OverlayView
    private var bubble: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var projection: MediaProjection? = null
    private var virtual: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    private val exec = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    private var screenW = 0
    private var screenH = 0
    private var capW = 0
    private var capH = 0

    private var ballR = Config.DEFAULT_BALL_R
    private var pockets: List<Pair<Float, Float>> = emptyList()

    private var frames = 0
    private var lastFpsAt = 0L
    private var lastLogAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe()

        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (data == null) {
            Log.e(TAG, "data capture null, service berhenti")
            stopSelf()
            return START_NOT_STICKY
        }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels

        ballR = Calib.ballR(this)
        pockets = Calib.pocketsScreen(this, screenW, screenH)

        if (overlay == null || overlay.parent == null) addOverlay()
        if (bubble == null) addBubble()

        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = try {
            mgr.getMediaProjection(code, data)
        } catch (e: Exception) {
            Log.e(TAG, "getMediaProjection gagal", e)
            null
        }

        if (projection == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                Log.d(TAG, "projection dihentikan sistem")
                stopSelf()
            }
        }, Handler(Looper.getMainLooper()))

        thread = HandlerThread("aimguide-capture").also { it.start() }
        handler = Handler(thread!!.looper)

        startCapture()
        running = true
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "AimGuide", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n: Notification = Notification.Builder(this, CH)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun addOverlay() {
        overlay = OverlayView(this)
        overlay.ghostRadiusPx = ballR / Config.CAPTURE_SCALE

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        try {
            wm.addView(overlay, lp)
        } catch (e: Exception) {
            Log.e(TAG, "addView overlay gagal", e)
        }
    }

    private fun addBubble() {
        val b = BubbleView(this)
        b.active = true
        b.onTap = {
            overlay.show = !overlay.show
            b.active = overlay.show
        }
        b.onDrag = drag@{ dx, dy ->
            val lp = bubbleParams ?: return@drag
            lp.x = (lp.x + dx).roundToInt()
            lp.y = (lp.y + dy).roundToInt()
            try { wm.updateViewLayout(b, lp) } catch (_: Exception) {}
        }

        val size = 140
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 40
        lp.y = screenH / 3
        bubbleParams = lp
        bubble = b

        try {
            wm.addView(b, lp)
        } catch (e: Exception) {
            Log.e(TAG, "addView bubble gagal", e)
        }
    }

    private fun startCapture() {
        capW = (screenW * Config.CAPTURE_SCALE).roundToInt().coerceAtLeast(64)
        capH = (screenH * Config.CAPTURE_SCALE).roundToInt().coerceAtLeast(64)

        reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        virtual = projection?.createVirtualDisplay(
            "aimguide",
            capW, capH, resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface, null, handler
        )

        val minIntervalMs = 1000L / Config.TARGET_FPS

        reader?.setOnImageAvailableListener({ r ->
            if (!busy.compareAndSet(false, true)) {
                r.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            val now = System.currentTimeMillis()
            if (now - lastFpsAt < minIntervalMs) {
                r.acquireLatestImage()?.close()
                busy.set(false)
                return@setOnImageAvailableListener
            }
            exec.execute {
                var img: Image? = null
                var bmp: Bitmap? = null
                try {
                    img = r.acquireLatestImage()
                    if (img != null) {
                        bmp = toBitmap(img, capW, capH)
                        if (bmp != null) process(bmp)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "proses frame gagal", e)
                } finally {
                    bmp?.recycle()
                    try { img?.close() } catch (_: Exception) {}
                    busy.set(false)
                }
            }
        }, handler)
    }

    private fun toBitmap(img: Image, w: Int, h: Int): Bitmap? {
        val plane = img.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        buffer.rewind()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(buffer)
        return bmp
    }

    private fun process(bmp: Bitmap) {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        val blobs = Vision.findBalls(px, w, h, ballR)
        val aim = Pipeline.best(blobs, pockets, ballR, Config.CAPTURE_SCALE)

        val now = System.currentTimeMillis()
        frames++
        if (now - lastFpsAt >= 1000L) {
            val fps = frames
            frames = 0
            lastFpsAt = now
            overlay.fps = fps
            if (now - lastLogAt >= 3000L) {
                lastLogAt = now
                Log.d(TAG, "blobs=${blobs.size} aim=${aim?.let { "%.1f° ${it.targetName}".format(it.cut) } ?: "none"} fps=$fps cap=${w}x${h}")
            }
        }

        overlay.aim = aim
    }

    override fun onDestroy() {
        running = false
        busy.set(true)
        try { virtual?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { projection?.stop() } catch (_: Exception) {}
        reader = null
        virtual = null
        projection = null

        try { handler?.removeCallbacksAndMessages(null) } catch (_: Exception) {}
        thread?.quitSafely()
        thread = null
        exec.shutdown()

        bubble?.let { b -> try { wm.removeView(b) } catch (_: Exception) {} }
        bubble = null

        if (::overlay.isInitialized) {
            try { wm.removeView(overlay) } catch (_: Exception) {}
        }

        Log.d(TAG, "service dimatikan")
        super.onDestroy()
    }
}
