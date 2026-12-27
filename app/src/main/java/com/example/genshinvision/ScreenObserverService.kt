package com.example.genshinvision

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Read-only screen observer. It never injects touches or controls other apps. */
class ScreenObserverService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var lastFrameAt = 0L
    private var lastSentText = ""
    private var lastSentAt = 0L
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }
        // Ignore duplicate start requests while a capture session is already active.
        if (projection != null || virtualDisplay != null) return START_NOT_STICKY

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Q_API) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID, notification)
        beginCapture(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun beginCapture(resultCode: Int, data: Intent) {
        try {
            check(projection == null && virtualDisplay == null) { "Capture session already active" }
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, data)
            projection = activeProjection

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)

            worker = HandlerThread("GenshinVisionObserver").also { it.start() }
            val handler = Handler(worker!!.looper)
            imageReader = ImageReader.newInstance(
                metrics.widthPixels, metrics.heightPixels, PixelFormat.RGBA_8888, 2
            )
            imageReader?.setOnImageAvailableListener({ reader ->
                val now = System.currentTimeMillis()
                if (now - lastFrameAt < 2500L) {
                    reader.acquireLatestImage()?.close()
                    return@setOnImageAvailableListener
                }
                val frame = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                lastFrameAt = now
                try {
                    recognizer.process(InputImage.fromMediaImage(frame, 0))
                        .addOnSuccessListener { result ->
                            val analysis = GameplayAnalyzer.analyze(result.text)
                            LearningStore(this).recordObservation(analysis.category)
                            LearningStore(this).saveLastObservation(analysis.message)
                            val text = result.text.trim()
                            val sentAt = System.currentTimeMillis()
                            if (text.isNotBlank() && text != lastSentText && sentAt - lastSentAt >= 8000L) {
                                lastSentText = text
                                lastSentAt = sentAt
                                LocalAiClient.observe(this, analysis.category, text)
                            }
                        }
                        .addOnCompleteListener { frame.close() }
                } catch (_: Exception) {
                    frame.close()
                }
            }, handler)

            // Android 14+ requires a callback to be registered before creating the virtual display.
            activeProjection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture(stopProjection = false)
                    stopSelf()
                }
            }, handler)

            virtualDisplay = activeProjection.createVirtualDisplay(
                "GenshinVisionCapture",
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                handler
            )
        } catch (_: Exception) {
            stopCapture()
            stopSelf()
        }
    }

    private fun stopCapture(stopProjection: Boolean = true) {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null

        val oldProjection = projection
        projection = null
        if (stopProjection) oldProjection?.stop()

        worker?.quitSafely()
        worker = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "GenshinVision screen observer", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("GenshinVision đang quan sát")
            .setContentText("OCR được xử lý trên máy; chạm Dừng trong ứng dụng để kết thúc.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        stopCapture()
        recognizer.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        const val ACTION_STOP = "com.example.genshinvision.STOP_CAPTURE"
        private const val CHANNEL_ID = "genshinvision_capture"
        private const val NOTIFICATION_ID = 4102
        private const val Q_API = 29
    }
}
