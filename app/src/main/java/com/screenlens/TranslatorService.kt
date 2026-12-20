package com.screenlens

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

class TranslatorService : Service() {

    companion object {
        const val ACTION_START = "com.screenlens.START"
        const val ACTION_STOP = "com.screenlens.STOP"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL = "screenlens"
        private const val NOTIF_ID = 1

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val ocr = OcrEngine()

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var capW = 0
    private var capH = 0

    private var button: FloatingButton? = null
    private var overlay: ResultsOverlayView? = null
    private lateinit var btnParams: WindowManager.LayoutParams
    private val btnSize get() = (56 * resources.displayMetrics.density).toInt()

    private var autoJob: Job? = null
    private var busy = false
    private var lastSig: IntArray? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_START -> if (projection == null) start(intent)
        }
        return START_NOT_STICKY
    }

    // ---------------------------------------------------------------- setup

    private fun start(intent: Intent) {
        val code = intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else intent.getParcelableExtra(EXTRA_DATA)
        if (data == null || code != Activity.RESULT_OK) { stopSelf(); return }

        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTIF_ID, n)

        val mpm = getSystemService(MediaProjectionManager::class.java)
        projection = mpm.getMediaProjection(code, data).also {
            it.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { handler.post { stopSelf() } }
            }, handler)
        }
        setupDisplay()
        addViews()
        _running.value = true
        if (prefs.auto) startAuto()
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, TranslatorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .addAction(0, "Hentikan", stop)
            .setOngoing(true)
            .build()
    }

    private fun screenSize(): Triple<Int, Int, Int> {
        val dpi = resources.configuration.densityDpi
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            Triple(b.width(), b.height(), dpi)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
            Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
        }
    }

    private fun setupDisplay() {
        val (w, h, dpi) = screenSize()
        capW = w; capH = h
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        display = projection!!.createVirtualDisplay(
            "ScreenLens", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface, null, handler
        )
    }

    /** Dipanggil sebelum capture: sesuaikan kalau layar diputar. */
    private fun refreshDisplayIfRotated() {
        val (w, h, dpi) = screenSize()
        if (w == capW && h == capH) return
        val old = reader
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        display?.surface = reader!!.surface
        display?.resize(w, h, dpi)
        old?.close()
        capW = w; capH = h
    }

    private fun overlayType() =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun addViews() {
        val ov = ResultsOverlayView(this)
        val ovParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28)
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(ov, ovParams)
        overlay = ov

        btnParams = WindowManager.LayoutParams(
            btnSize, btnSize, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = capW - btnSize - 16
            y = capH / 3
        }
        val b = FloatingButton(
            this,
            onTap = { scope.launch { runTranslation(manual = true) } },
            onLongPress = { toggleAuto() },
            onDrag = { dx, dy ->
                btnParams.x = (btnParams.x + dx).coerceIn(0, (capW - btnSize).coerceAtLeast(0))
                btnParams.y = (btnParams.y + dy).coerceIn(0, (capH - btnSize).coerceAtLeast(0))
                button?.let { v -> wm.updateViewLayout(v, btnParams) }
            }
        )
        b.state = if (prefs.auto) FloatingButton.State.AUTO else FloatingButton.State.IDLE
        wm.addView(b, btnParams)
        button = b
    }

    // -------------------------------------------------------------- capture

    private suspend fun grabFrame(): Bitmap? {
        refreshDisplayIfRotated()
        delay(220) // beri waktu tombol/overlay benar-benar hilang dari layar
        val r = reader ?: return null
        var image: Image? = r.acquireLatestImage()
        if (image == null) {
            val d = CompletableDeferred<Unit>()
            r.setOnImageAvailableListener({ d.complete(Unit) }, handler)
            withTimeoutOrNull(800) { d.await() }
            r.setOnImageAvailableListener(null, null)
            image = r.acquireLatestImage()
        }
        val img = image ?: return null
        return try { imageToBitmap(img) } finally { img.close() }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val ps = plane.pixelStride
        val rowPadding = plane.rowStride - ps * image.width
        val full = Bitmap.createBitmap(image.width + rowPadding / ps, image.height, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(plane.buffer)
        if (rowPadding == 0) return full
        return Bitmap.createBitmap(full, 0, 0, image.width, image.height).also { full.recycle() }
    }

    private fun signature(b: Bitmap): IntArray {
        val s = Bitmap.createScaledBitmap(b, 24, 48, true)
        val px = IntArray(24 * 48)
        s.getPixels(px, 0, 24, 0, 0, 24, 48)
        if (s !== b) s.recycle()
        return IntArray(px.size) {
            val c = px[it]
            (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
        }
    }

    private fun similar(a: IntArray, b: IntArray): Boolean {
        var sum = 0L
        for (i in a.indices) sum += abs(a[i] - b[i])
        return sum / a.size < 3
    }

    private fun sampleBg(b: Bitmap, r: Rect): Int {
        var rs = 0; var gs = 0; var bs = 0; var n = 0
        fun add(x: Int, y: Int) {
            val c = b.getPixel(x.coerceIn(0, b.width - 1), y.coerceIn(0, b.height - 1))
            rs += Color.red(c); gs += Color.green(c); bs += Color.blue(c); n++
        }
        for (i in 0 until 8) {
            val x = r.left + (r.width() * (i + 0.5f) / 8f).toInt()
            add(x, r.top + 1); add(x, r.bottom - 2)
        }
        for (i in 0 until 3) {
            val y = r.top + (r.height() * (i + 0.5f) / 3f).toInt()
            add(r.left + 1, y); add(r.right - 2, y)
        }
        return Color.rgb(rs / n, gs / n, bs / n)
    }

    // ------------------------------------------------------------- pipeline

    private suspend fun runTranslation(manual: Boolean) {
        if (busy) return
        busy = true
        button?.state = FloatingButton.State.BUSY
        var frame: Bitmap? = null
        try {
            overlay?.visibility = View.INVISIBLE
            button?.visibility = View.INVISIBLE
            frame = try { grabFrame() } finally {
                overlay?.visibility = View.VISIBLE
                button?.visibility = View.VISIBLE
            }
            if (frame == null) { if (manual) toast("Gagal mengambil layar"); return }

            val sig = signature(frame)
            val prev = lastSig
            if (!manual && prev != null && similar(sig, prev)) return
            lastSig = sig
            overlay?.clear()

            val source = prefs.source
            val target = prefs.target
            val bmp = frame
            val blocks = withContext(Dispatchers.Default) {
                val text = ocr.recognize(bmp, source)
                val items = text.textBlocks.mapNotNull { tb ->
                    val box = tb.boundingBox ?: return@mapNotNull null
                    val raw = tb.text.replace('\n', ' ').trim()
                    if (raw.count { it.isLetter() } < 2) null else box to raw
                }
                if (items.isEmpty()) return@withContext emptyList<ResultsOverlayView.Block>() to 0

                val failures = java.util.concurrent.atomic.AtomicInteger(0)
                val out = coroutineScope {
                    items.map { (box, raw) ->
                        async {
                            val tr = try {
                                TranslationEngine.translate(raw, source, target)
                            } catch (e: Exception) { failures.incrementAndGet(); null }
                            if (tr == null || tr.equals(raw, ignoreCase = true)) null
                            else ResultsOverlayView.Block(box, tr, sampleBg(bmp, box))
                        }
                    }.awaitAll().filterNotNull()
                }
                out to failures.get()
            }
            overlay?.setBlocks(blocks.first)
            when {
                blocks.second > 0 && blocks.first.isEmpty() ->
                    toast("Model bahasa belum terunduh. Sambungkan internet lalu coba lagi.")
                blocks.first.isEmpty() && manual -> toast("Tidak ada teks yang perlu diterjemahkan")
            }
        } catch (e: Exception) {
            if (manual) toast("Terjadi kesalahan: ${e.message}")
        } finally {
            frame?.recycle()
            busy = false
            button?.state = if (prefs.auto) FloatingButton.State.AUTO else FloatingButton.State.IDLE
        }
    }

    private fun startAuto() {
        autoJob?.cancel()
        button?.state = FloatingButton.State.AUTO
        autoJob = scope.launch {
            while (isActive) {
                runTranslation(manual = false)
                delay(prefs.intervalMs)
            }
        }
    }

    private fun stopAuto() {
        autoJob?.cancel(); autoJob = null
        button?.state = FloatingButton.State.IDLE
    }

    private fun toggleAuto() {
        prefs.auto = !prefs.auto
        if (prefs.auto) { startAuto(); toast("Mode otomatis: ON") }
        else { stopAuto(); overlay?.clear(); toast("Mode otomatis: OFF") }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        autoJob?.cancel()
        scope.cancel()
        runCatching { overlay?.let { wm.removeView(it) } }
        runCatching { button?.let { wm.removeView(it) } }
        overlay = null; button = null
        display?.release(); display = null
        reader?.close(); reader = null
        projection?.stop(); projection = null
        _running.value = false
        super.onDestroy()
    }
}
