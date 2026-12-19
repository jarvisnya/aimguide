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
            text = "Overlay garis bantu bidik. Tanpa input otomatis, tanpa akses jaringan."
            textSize = 13f
            setTextColor(Color.parseColor("#9FB3A6"))
            setPadding(0, 12, 0, 32)
        })

        status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#E8F5EC"))
            setPadding(0, 0, 0, 24)
        }
        root.addView(status)

        root.addView(button("Mulai overlay") { startFlow() })
        root.addView(button("Kalibrasi pocket & radius") {
            startActivity(Intent(this, CalibrationActivity::class.java))
        })
        root.addView(button("Matikan overlay") {
            stopService(Intent(this, GuideService::class.java))
            refreshStatus()
            Toast.makeText(this, "Overlay dimatikan", Toast.LENGTH_SHORT).show()
        })
        root.addView(button("Reset kalibrasi") {
            Calib.reset(this)
            Toast.makeText(this, "Kalibrasi direset", Toast.LENGTH_SHORT).show()
            refreshStatus()
        })

        return root
    }

    private fun button(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 16f
            isAllCaps = false
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

    private fun refreshStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        val r = Calib.ballR(this)
        val pockets = Calib.pocketsNorm(this)
        status.text = buildString {
            append("Izin overlay: ").append(if (overlayOk) "OK" else "BELUM")
            append("\nRadius bola: ").append("%.1f".format(r)).append(" px (capture)")
            append("\nPocket: ").append(pockets.size).append(" titik")
            append("\nService: ").append(if (GuideService.running) "AKTIF" else "mati")
        }
        status.gravity = Gravity.START
    }

    private fun startFlow() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlay()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            return
        }
        askCapture()
    }

    private fun askOverlay() {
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
        if (requestCode == REQ_NOTIF) askCapture()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_OVERLAY -> {
                if (Settings.canDrawOverlays(this)) startFlow()
                else Toast.makeText(this, "Izin overlay ditolak", Toast.LENGTH_SHORT).show()
            }
            REQ_CAPTURE -> {
                if (resultCode == RESULT_OK && data != null) {
                    val i = Intent(this, GuideService::class.java)
                        .putExtra(GuideService.EXTRA_CODE, resultCode)
                        .putExtra(GuideService.EXTRA_DATA, data)
                    startForegroundService(i)
                    Toast.makeText(this, "Overlay jalan. Buka game.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Izin capture ditolak", Toast.LENGTH_SHORT).show()
                }
            }
        }
        refreshStatus()
    }
}
