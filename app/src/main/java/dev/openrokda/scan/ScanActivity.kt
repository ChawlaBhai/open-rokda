package dev.openrokda.scan

import android.Manifest
import android.animation.ValueAnimator
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import dev.openrokda.data.Store
import dev.openrokda.util.parseUpi
import dev.openrokda.widget.Widgets
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * Lock-screen / widget / tile / shortcut entry point.
 * Kept on plain Views (no Compose) so the camera is on screen as fast as the phone can do it.
 * A scanned UPI QR is handed to the payment app untouched (raw string), so the payee, amount and signature
 * are exactly what the merchant printed. The PIN is typed in that app and never here.
 */
class ScanActivity : ComponentActivity() {
    private val t0 = SystemClock.elapsedRealtime()
    private lateinit var preview: PreviewView
    private lateinit var overlay: Overlay
    private var camera: Camera? = null
    private var refused: View? = null
    private var askedAt = 0L
    private var couldAskBefore = false
    private fun askCamera() { askedAt = SystemClock.elapsedRealtime(); couldAskBefore = shouldShowRequestPermissionRationale(Manifest.permission.CAMERA); permLauncher.launch(Manifest.permission.CAMERA) }
    private var torch: View? = null
    private var handled = false
    private val exec = Executors.newSingleThreadExecutor()
    private val scanner by lazy {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // Android asks again after one "Don't allow", and never after two. It doesn't say which this was, so: it may be asked again
        // after the first no, or when its question was closed without an answer (it took a while, and there had been no "no" before).
        val again = shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        if (ok) startCamera() else showRefused(again || (!couldAskBefore && SystemClock.elapsedRealtime() - askedAt > 500))
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeImage(InputImage.fromFilePath(this, uri))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        Store.init(this)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        overlay = Overlay(this)
        root.addView(preview, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(overlay, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        fun pill(label: String, gravity: Int, onClick: () -> Unit) = TextView(this).apply {
            text = label; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(18), dp(12), dp(18), dp(12)); minHeight = dp(48); minWidth = dp(48); this.gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(0x66000000) }
            setOnClickListener { onClick() }
        }.also {
            root.addView(it, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, gravity).apply {
                setMargins(dp(20), dp(56), dp(20), dp(56))
            })
        }
        pill("✕", Gravity.TOP or Gravity.START) { finish() }.contentDescription = "Close the scanner"
        var torchOn = false
        lateinit var torchView: TextView
        torchView = pill("🔦 Torch", Gravity.TOP or Gravity.END) {
            torchOn = !torchOn; camera?.cameraControl?.enableTorch(torchOn)
            torchView.text = if (torchOn) "🔦 On" else "🔦 Torch"
        }
        torch = torchView
        pill("🖼  From gallery", Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) { pickImage.launch("image/*") }
        setContentView(root)

        if (hasCamera()) startCamera()
        else if (savedInstanceState == null) askCamera()
        else showRefused(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun hasCamera() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** The camera was refused. The screen stays, says so, and offers the way to allow it. A photo of a QR from the gallery still works. */
    private fun showRefused(canAsk: Boolean) {
        if (refused != null) return
        overlay.visibility = View.GONE; torch?.visibility = View.GONE
        fun line(t: String, size: Float, bold: Boolean, color: Int) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); gravity = Gravity.CENTER; if (bold) typeface = Typeface.DEFAULT_BOLD
        }
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(32), 0, dp(32), 0)
            addView(line("📷", 44f, false, Color.WHITE))
            addView(line("Rokda can't use the camera", 20f, true, Color.WHITE), ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            addView(line(if (canAsk) "It needs the camera to read a QR code. The picture isn't kept. Or pick a photo of a QR from your gallery, below."
                else "You chose not to allow it. To scan, open Settings, tap Permissions, then Camera, and allow it. Or pick a photo of a QR from your gallery, below.", 15f, false, 0xCCFFFFFF.toInt()),
                ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(line(if (canAsk) "Allow the camera" else "Open settings", 16f, true, 0xFF0A0A0B.toInt()).apply {
                setPadding(dp(26), dp(14), dp(26), dp(14)); minHeight = dp(48)
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(0xFF4CC764.toInt()) }
                setOnClickListener {
                    if (canAsk) { hideRefused(); askCamera() }
                    else try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
                    catch (_: Exception) { Toast.makeText(this@ScanActivity, "Open your phone's Settings, then Apps, Rokda, Permissions", Toast.LENGTH_LONG).show() }
                }
            }, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(22) })
        }
        (preview.parent as FrameLayout).addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        refused = box
    }

    private fun hideRefused() {
        refused?.let { (it.parent as? ViewGroup)?.removeView(it) }; refused = null
        overlay.visibility = View.VISIBLE; torch?.visibility = View.VISIBLE
    }

    /** Back from Settings with the camera allowed: start scanning without another tap. */
    override fun onResume() { super.onResume(); if (refused != null && hasCamera()) { hideRefused(); startCamera() } }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val pv = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                .build()
            analysis.setAnalyzer(exec) { proxy -> analyze(proxy) }
            try {
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, pv, analysis)
                preview.previewStreamState.observe(this) { st ->
                    if (st == PreviewView.StreamState.STREAMING) Log.i(TAG, "preview streaming after ${SystemClock.elapsedRealtime() - t0} ms")
                }
            } catch (e: Exception) { Log.e(TAG, "camera bind failed", e); Toast.makeText(this, "Camera unavailable", Toast.LENGTH_SHORT).show() }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null || handled) { proxy.close(); return }
        scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
            .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue }?.let { onQr(it) } }
            .addOnCompleteListener { proxy.close() }
    }

    private fun decodeImage(img: InputImage) {
        scanner.process(img).addOnSuccessListener { codes ->
            val raw = codes.firstNotNullOfOrNull { it.rawValue }
            if (raw != null) onQr(raw) else Toast.makeText(this, "No QR found in that image", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onQr(raw: String) {
        if (handled) return
        val upi = parseUpi(raw)
        if (upi == null) {
            handled = true
            Toast.makeText(this, "Not a UPI QR: ${raw.take(60)}", Toast.LENGTH_LONG).show()
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("QR", raw))
            window.decorView.postDelayed({ handled = false }, 1800)
            return
        }
        handled = true
        Log.i(TAG, "QR decoded after ${SystemClock.elapsedRealtime() - t0} ms -> pay screen")
        buzz()
        PayActivity.closeOpen()
        startActivity(Intent(this, PayActivity::class.java).putExtra("raw", raw))
        finish()
    }

    private fun buzz() {
        try {
            val v = if (Build.VERSION.SDK_INT >= 31) (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    override fun onDestroy() { super.onDestroy(); exec.shutdown(); scanner.close() }

    companion object { const val TAG = "RokdaScan" }

    /** Dimmed screen with a clear rounded viewfinder, green corner brackets and a sweeping line. */
    private class Overlay(c: Context) : View(c) {
        private val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        private val brk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4CC764.toInt(); style = Paint.Style.STROKE; strokeWidth = 9f; strokeCap = Paint.Cap.ROUND }
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4CC764.toInt(); strokeWidth = 5f; alpha = 190 }
        // sizes in sp and dp, so the words are as large on every screen and follow the phone's font size
        private fun sp(v: Float) = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
        private val dpx = resources.displayMetrics.density
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = sp(16f); typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        private val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = sp(12.5f); textAlign = Paint.Align.CENTER }
        private var t = 0f
        private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1700; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
        }
        init { setLayerType(LAYER_TYPE_HARDWARE, null) }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
        override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val s = w * 0.72f; val l = (w - s) / 2; val tp = h * 0.30f
            val r = RectF(l, tp, l + s, tp + s)
            val layer = cv.saveLayer(0f, 0f, w, h, null)
            cv.drawRect(0f, 0f, w, h, dim); cv.drawRoundRect(r, 56f, 56f, clear)
            cv.restoreToCount(layer)
            val a = 72f
            val p = Path()
            p.moveTo(r.left, r.top + a); p.lineTo(r.left, r.top + 30); p.quadTo(r.left, r.top, r.left + 30, r.top); p.lineTo(r.left + a, r.top)
            p.moveTo(r.right - a, r.top); p.lineTo(r.right - 30, r.top); p.quadTo(r.right, r.top, r.right, r.top + 30); p.lineTo(r.right, r.top + a)
            p.moveTo(r.right, r.bottom - a); p.lineTo(r.right, r.bottom - 30); p.quadTo(r.right, r.bottom, r.right - 30, r.bottom); p.lineTo(r.right - a, r.bottom)
            p.moveTo(r.left + a, r.bottom); p.lineTo(r.left + 30, r.bottom); p.quadTo(r.left, r.bottom, r.left, r.bottom - 30); p.lineTo(r.left, r.bottom - a)
            cv.drawPath(p, brk)
            val y = r.top + 40 + (s - 80) * t
            cv.drawLine(r.left + 40, y, r.right - 40, y, line)
            cv.drawText("Scan any UPI QR", w / 2, r.bottom + 30 * dpx + txt.textSize, txt)
            cv.drawText("Then you choose the payment app", w / 2, r.bottom + 38 * dpx + txt.textSize + sub.textSize, sub)
        }
    }
}

/** Quick Settings tile: pull the shade, tap, camera opens. */
class ScanTileService : TileService() {
    override fun onStartListening() { qsTile?.apply { state = Tile.STATE_INACTIVE; label = "Scan & Pay"; updateTile() } }
    override fun onClick() {
        val i = Intent(this, ScanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}
