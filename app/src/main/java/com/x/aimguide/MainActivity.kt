package com.x.aimguide

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val REQ_OVERLAY = 100
    private val REQ_NOTIF = 101
    private val REQ_CAPTURE = 102

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun buildUi(): ViewGroup {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            setBackgroundColor(Color.parseColor("#0B0F0C"))
        }

        root.addView(TextView(this).apply {
            text = "AimGuide"
            textSize = 28f
            setTextColor(Color.parseColor("#00FF66"))
        })

        root.addView(TextView(this).apply {
            text = "Overlay garis bantu bidik. Tanpa root, tanpa input otomatis, " +
                "tanpa akses jaringan."
            textSize = 13f
            setTextColor(Color.parseColor("#9FB3A6"))
            setPadding(0, 12, 0, 28)
        })

        status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#E8F5EC"))
            setPadding(0, 0, 0, 26)
        }
        root.addView(status)

        root.addView(header("Mode manual (disarankan)"))
        root.addView(TextView(this).apply {
            text = "Dua lingkaran: C = bola putih, T = bola target. Sekali saja, geser " +
                "4 sudut meja seperti kotak crop foto: keenam mulut pocket muncul " +
                "sendiri dari persegi itu. App lalu menghitung titik perhentian " +
                "bidik (ghost ball) dan sudut potong."
            textSize = 12f
            setTextColor(Color.parseColor("#9FB3A6"))
            setPadding(0, 0, 0, 16)
        })
        root.addView(button("Mulai mode manual") { startManual() })

        root.addView(header("Mode otomatis (eksperimental)"))
        root.addView(TextView(this).apply {
            text = "Membaca layar lewat MediaProjection lalu mendeteksi bola sendiri. " +
                "Butuh kalibrasi dan masih lemah pada bola yang menempel rapat."
            textSize = 12f
            setTextColor(Color.parseColor("#9FB3A6"))
            setPadding(0, 0, 0, 16)
        })
        root.addView(button("Mulai mode otomatis") { startAutoFlow() })
        root.addView(button("Kalibrasi radius bola") {
            startActivity(Intent(this, CalibrationActivity::class.java))
        })

        root.addView(header("Kontrol"))
        root.addView(button("Matikan semua overlay") {
            stopService(Intent(this, AimService::class.java))
            stopService(Intent(this, GuideService::class.java))
            refreshStatus()
            Toast.makeText(this, "Overlay dimatikan", Toast.LENGTH_SHORT).show()
        })
        root.addView(button("Reset semua kalibrasi") {
            Calib.reset(this)
            AimState().reset()
            getSharedPreferences(Config.PREFS, MODE_PRIVATE).edit().clear().apply()
            Toast.makeText(this, "Kalibrasi direset", Toast.LENGTH_SHORT).show()
            refreshStatus()
        })

        return root
    }

    private fun header(t: String) = TextView(this).apply {
        text = t
        textSize = 15f
        setTextColor(Color.parseColor("#00E676"))
        setPadding(0, 20, 0, 10)
    }

    private fun button(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 15f
            isAllCaps = false
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16 }
        }

    /** Info status: mode manual tidak butuh capture, hanya izin overlay. */
    private fun currentState(): AimState = AimState().also { it.load(this) }

    private fun refreshStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        val st = currentState()
        val dm = resources.displayMetrics
        status.text = buildString {
            append("Izin overlay: ").append(if (overlayOk) "OK" else "BELUM")
            append("\nLayar: ").append(dm.widthPixels).append("x").append(dm.heightPixels)
            append("\nRadius lingkaran: ").append("%.1f".format(st.ballR)).append(" px")
            append("\nMode manual: ").append(if (AimService.running) "AKTIF" else "mati")
            append("\nMode otomatis: ").append(if (GuideService.running) "AKTIF" else "mati")
            if (st.placed()) {
                val r = st.solve()
                append("\ncut terakhir: ").append("%.1f".format(r.cut)).append("°")
            }
        }
        status.gravity = Gravity.START
    }

    // ---------------- mode manual ----------------

    private fun startManual() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlay(manual = true)
            return
        }
        ensureNotifThen { launchAimService() }
    }

    private fun launchAimService() {
        val i = Intent(this, AimService::class.java)
        startForegroundService(i)
        Toast.makeText(
            this,
            "Overlay jalan. Buka game, lalu geser C, T, P di atas meja.",
            Toast.LENGTH_LONG
        ).show()
        finish()
    }

    // ---------------- mode otomatis ----------------

    private fun startAutoFlow() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlay(manual = false)
            return
        }
        ensureNotifThen { askCapture() }
    }

    private fun ensureNotifThen(next: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingAfterNotif = next
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            return
        }
        next()
    }

    private var pendingAfterNotif: (() -> Unit)? = null
    private var pendingOverlayManual = true

    private fun askOverlay(manual: Boolean) {
        pendingOverlayManual = manual
        startActivityForResult(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ), REQ_OVERLAY
        )
    }

    private fun askCapture() {
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // notifikasi ditolak tetap boleh lanjut: service sah tanpa notifikasi terlihat
        if (requestCode == REQ_NOTIF) {
            val next = pendingAfterNotif
            pendingAfterNotif = null
            next?.invoke()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_OVERLAY -> {
                if (Settings.canDrawOverlays(this)) {
                    if (pendingOverlayManual) startManual() else startAutoFlow()
                } else {
                    Toast.makeText(this, "Izin overlay ditolak", Toast.LENGTH_SHORT).show()
                }
            }
            REQ_CAPTURE -> {
                if (resultCode == RESULT_OK && data != null) {
                    val i = Intent(this, GuideService::class.java)
                        .putExtra(GuideService.EXTRA_CODE, resultCode)
                        .putExtra(GuideService.EXTRA_DATA, data)
                    startForegroundService(i)
                    Toast.makeText(this, "Mode otomatis jalan. Buka game.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Izin capture ditolak", Toast.LENGTH_SHORT).show()
                }
            }
        }
        refreshStatus()
    }
}
