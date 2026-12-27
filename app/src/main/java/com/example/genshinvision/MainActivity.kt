package com.example.genshinvision

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var resultText: TextView
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) analyzeStillImage(uri)
        }

    private val capturePermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK && result.data != null) {
                val serviceIntent = Intent(this, ScreenObserverService::class.java).apply {
                    putExtra(ScreenObserverService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenObserverService.EXTRA_RESULT_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, serviceIntent)
                statusText.text = "Đang quan sát màn hình. Dùng nút Dừng khi hoàn tất."
            } else {
                statusText.text = "Bạn chưa cấp quyền chia sẻ màn hình."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val title = TextView(this).apply {
            text = "GenshinVision · Local AI"
            textSize = 24f
            setPadding(0, 0, 0, 12)
        }
        statusText = TextView(this).apply {
            text = "AI xử lý trên thiết bị. Bạn chủ động bật/tắt quan sát."
            textSize = 15f
            setPadding(0, 8, 0, 12)
        }
        resultText = TextView(this).apply {
            textSize = 15f
            setTextIsSelectable(true)
            setPadding(0, 12, 0, 12)
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            addView(title)
            addView(statusText)
            addView(actionButton("Bắt đầu quan sát màn hình") { requestScreenCapture() })
            addView(actionButton("Dừng quan sát") {
                stopService(Intent(this@MainActivity, ScreenObserverService::class.java))
                statusText.text = "Đã gửi yêu cầu dừng quan sát."
            })
            addView(actionButton("Phân tích ảnh chụp") { imagePicker.launch("image/*") })
            addView(actionButton("Mở cài đặt Wi-Fi Android") {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            })
            addView(actionButton("Mở cài đặt thông báo Android") {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                })
            })
            addView(actionButton("Gợi ý hữu ích") {
                LearningStore(this@MainActivity).recordFeedback(true)
                resultText.text = "Đã lưu phản hồi cục bộ. Bộ gợi ý sẽ ưu tiên các nhóm nội dung bạn đánh giá hữu ích."
            })
            addView(actionButton("Gợi ý chưa đúng") {
                LearningStore(this@MainActivity).recordFeedback(false)
                resultText.text = "Đã lưu phản hồi cục bộ để điều chỉnh thống kê gợi ý."
            })
            addView(resultText)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        refreshLastObservation()
    }

    private fun actionButton(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            setOnClickListener { action() }
        }

    private fun requestScreenCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        capturePermission.launch(manager.createScreenCaptureIntent())
    }

    private fun analyzeStillImage(uri: android.net.Uri) {
        statusText.text = "Đang nhận diện ảnh..."
        try {
            val image = InputImage.fromFilePath(this, uri)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val analysis = GameplayAnalyzer.analyze(visionText.text)
                    LearningStore(this).recordObservation(analysis.category)
                    resultText.text = analysis.message + "\n\nVĂN BẢN NHẬN DIỆN\n" + visionText.text
                }
                .addOnFailureListener { error ->
                    resultText.text = error.localizedMessage ?: "Không thể phân tích ảnh."
                }
        } catch (error: Exception) {
            resultText.text = error.localizedMessage ?: "Không mở được ảnh."
        }
    }

    private fun refreshLastObservation() {
        val last = LearningStore(this).lastObservation()
        if (last.isNotBlank()) resultText.text = "Lần quan sát gần nhất:\n$last"
    }

    override fun onDestroy() {
        recognizer.close()
        super.onDestroy()
    }
}
