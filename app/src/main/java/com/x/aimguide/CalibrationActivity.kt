package com.x.aimguide

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Layar kalibrasi: ambil screenshot, geser 6 titik pocket, atur radius bola.
 * Screenshot diambil lewat pemilih file biasa (tanpa MediaProjection) supaya
 * kalibrasi bisa dilakukan sebelum service pernah jalan.
 */
class CalibrationActivity : Activity() {

    private val REQ_PICK = 200

    private lateinit var board: CalibView
    private lateinit var radiusLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F0C"))
            setPadding(24, 72, 24, 24)
        }

        root.addView(TextView(this).apply {
            text = "Kalibrasi"
            textSize = 22f
            setTextColor(Color.parseColor("#00FF66"))
        })
        root.addView(TextView(this).apply {
            text = "Pilih screenshot meja (galeri), geser 6 titik ke mulut pocket, atur radius bola sampai lingkaran pas."
            textSize = 12f
            setTextColor(Color.parseColor("#9FB3A6"))
            setPadding(0, 8, 0, 16)
        })

        radiusLabel = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#E8F5EC"))
        }
        root.addView(radiusLabel)

        board = CalibView(this)
        board.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        root.addView(board)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row.addView(smallButton("Pilih gambar") {
            val i = android.content.Intent(
                android.content.Intent.ACTION_PICK,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            )
            startActivityForResult(i, REQ_PICK)
        })
        row.addView(smallButton("Radius -") { board.adjustRadius(-0.5f) })
        row.addView(smallButton("Radius +") { board.adjustRadius(0.5f) })
        row.addView(smallButton("Reset") {
            board.resetPoints()
        })
        row.addView(smallButton("Simpan") { save() })
        root.addView(row)

        setContentView(root)
        refreshRadius()
    }

    private fun smallButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

    private fun refreshRadius() {
        radiusLabel.text = "radius bola capture: %.1f px".format(board.radius)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data?.data != null) {
            loadBitmap(data.data!!)
        }
    }

    private fun loadBitmap(uri: Uri) {
        try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            if (bmp == null) {
                Toast.makeText(this, "Gagal baca gambar", Toast.LENGTH_SHORT).show()
                return
            }
            board.setImage(bmp)
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun save() {
        val pts = board.pointsNorm()
        Calib.setPocketsNorm(this, pts)
        Calib.setBallR(this, board.radius)
        Toast.makeText(this, "Kalibrasi tersimpan", Toast.LENGTH_SHORT).show()
        finish()
    }

    /** Board: gambar latar + 6 handle yang bisa digeser. */
    class CalibView(c: Context) : View(c) {

        var radius: Float = Config.DEFAULT_BALL_R
        private var bmp: Bitmap? = null
        private val pts = ArrayList<PointF>()
        private var dragging = -1
        private val handleR = 34f

        private val dot = Paint().apply {
            color = Color.parseColor("#00FF66")
            style = Paint.Style.STROKE
            strokeWidth = 5f
            isAntiAlias = true
        }
        private val ring = Paint().apply {
            color = Color.parseColor("#FFC400")
            style = Paint.Style.STROKE
            strokeWidth = 5f
            isAntiAlias = true
        }
        private val ghost = Paint().apply {
            color = Color.parseColor("#FF3355")
            style = Paint.Style.STROKE
            strokeWidth = 4f
            isAntiAlias = true
        }

        init {
            resetPoints()
        }

        fun setImage(b: Bitmap) {
            bmp = b
            resetPoints()
            invalidate()
        }

        fun resetPoints() {
            pts.clear()
            for ((nx, ny) in Config.DEFAULT_POCKETS_NORM) {
                pts.add(PointF(nx, ny))
            }
            invalidate()
        }

        fun adjustRadius(d: Float) {
            radius = (radius + d).coerceIn(2f, 40f)
            invalidate()
            (parent as? View)?.let {}
        }

        fun pointsNorm(): List<Pair<Float, Float>> = pts.map { it.x to it.y }

        private fun toScreen(p: PointF): PointF =
            PointF(p.x * width, p.y * height)

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(Color.parseColor("#06090A"))
            bmp?.let {
                val scale = minOf(width.toFloat() / it.width, height.toFloat() / it.height)
                val dw = it.width * scale
                val dh = it.height * scale
                val left = (width - dw) / 2f
                val top = (height - dh) / 2f
                canvas.drawBitmap(it, null, android.graphics.RectF(left, top, left + dw, top + dh), null)
            }

            val rScreen = radius * (width.toFloat() / 1080f) * 2f
            for (p in pts) {
                val s = toScreen(p)
                canvas.drawCircle(s.x, s.y, handleR, ring)
                canvas.drawCircle(s.x, s.y, handleR * 0.5f, dot)
                canvas.drawCircle(s.x, s.y, rScreen, ghost)
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = -1
                    var bestDist = handleR * 1.6f
                    for ((i, p) in pts.withIndex()) {
                        val s = toScreen(p)
                        val d = kotlin.math.hypot(e.x - s.x, e.y - s.y)
                        if (d < bestDist) { bestDist = d; dragging = i }
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging >= 0 && width > 0 && height > 0) {
                        pts[dragging] = PointF(
                            (e.x / width).coerceIn(0f, 1f),
                            (e.y / height).coerceIn(0f, 1f)
                        )
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = -1
                    return true
                }
            }
            return false
        }
    }
}
