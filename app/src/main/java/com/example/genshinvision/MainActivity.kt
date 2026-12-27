package com.example.genshinvision

import android.Manifest
import android.content.Intent
import android.text.InputType
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var resultText: TextView
    private var activeObservationId: Int = -1
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) analyzeStillImage(uri)
    }

    private val capturePermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, ScreenObserverService::class.java).apply {
                putExtra(ScreenObserverService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenObserverService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            statusText.text = "Đang quan sát màn hình. Dùng nút Dừng khi hoàn tất."
        } else statusText.text = "Bạn chưa cấp quyền chia sẻ màn hình."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = TextView(this).apply { text = "GenshinVision · Local AI"; textSize = 24f }
        statusText = TextView(this).apply {
            text = "AI xử lý trên thiết bị. Bật Termux Engine trước khi kết nối."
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
            addView(actionButton("Kiểm tra kết nối Termux AI") {
                statusText.text = "Đang kiểm tra Termux..."
                LocalAiClient.checkHealth { response ->
                    runOnUiThread {
                        statusText.text = response.fold(
                            onSuccess = { "Đã kết nối Termux AI: $it" },
                            onFailure = { "Chưa kết nối. Hãy chạy python engine.py trong Termux. Chi tiết: ${it.message}" }
                        )
                    }
                }
            })
            addView(actionButton("Bắt đầu quan sát màn hình") { requestScreenCapture() })
            addView(actionButton("Dừng quan sát") {
                stopService(Intent(this@MainActivity, ScreenObserverService::class.java))
                statusText.text = "Đã gửi yêu cầu dừng quan sát."
            })
            addView(actionButton("Phân tích ảnh chụp") { imagePicker.launch("image/*") })
            addView(actionButton("Học kiến thức Genshin online") { showOnlineLearningDialog() })
            addView(actionButton("Hỏi bộ não GenshinVision") { showBrainDialog() })
            addView(actionButton("Mở cài đặt Wi-Fi Android") {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            })
            addView(actionButton("Mở cài đặt thông báo Android") {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                })
            })
            addView(actionButton("Gợi ý hữu ích") { sendFeedback(true) })
            addView(actionButton("Gợi ý chưa đúng") { sendFeedback(false) })
            addView(resultText)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        requestNotificationPermissionIfNeeded()
        activeObservationId = LearningStore(this).lastObservationId()
        LearningStore(this).lastObservation().takeIf { it.isNotBlank() }?.let {
            resultText.text = "Lần quan sát gần nhất:\n$it"
        }
    }



    private fun showBrainDialog() {
        val questionInput = EditText(this).apply {
            hint = "Ví dụ: Tôi nên tìm hiểu gì về phản ứng Sum Suê?"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        AlertDialog.Builder(this)
            .setTitle("Bộ não GenshinVision")
            .setMessage("Bộ não sẽ tìm dữ liệu liên quan trong kiến thức online và trải nghiệm đã lưu trên Termux.")
            .setView(questionInput)
            .setNegativeButton("Đóng", null)
            .setPositiveButton("Suy luận") { _, _ ->
                val question = questionInput.text.toString().trim()
                if (question.length < 3) {
                    statusText.text = "Hãy nhập câu hỏi dài ít nhất 3 ký tự."
                } else {
                    statusText.text = "Bộ não đang tìm trong trí nhớ..."
                    LocalAiClient.think(question) { response ->
                        runOnUiThread {
                            response.fold(
                                onSuccess = {
                                    statusText.text = "Đã hoàn tất đối chiếu trí nhớ."
                                    resultText.text = it
                                },
                                onFailure = {
                                    statusText.text = "Chưa kết nối được bộ não: ${it.message}"
                                }
                            )
                        }
                    }
                }
            }
            .show()
    }

    private fun showOnlineLearningDialog() {
        val queryInput = EditText(this).apply {
            hint = "Ví dụ: phản ứng nguyên tố, Nahida, La Hoàn"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Tìm hiểu kiến thức Genshin")
            .setMessage("Nhập chủ đề để tra cứu và lưu trích đoạn cùng nguồn vào bộ nhớ Termux.")
            .setView(queryInput)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Tra cứu") { _, _ ->
                val query = queryInput.text.toString().trim()
                if (query.length < 2) {
                    statusText.text = "Hãy nhập chủ đề dài ít nhất 2 ký tự."
                } else {
                    statusText.text = "Đang tra cứu Internet và lưu bộ nhớ..."
                    LocalAiClient.learnOnline(query) { response ->
                        runOnUiThread {
                            response.fold(
                                onSuccess = {
                                    statusText.text = "Đã tra cứu xong. Kiến thức đã được lưu trong Termux."
                                    resultText.text = it
                                },
                                onFailure = {
                                    statusText.text = "Chưa tra cứu được: ${it.message}"
                                }
                            )
                        }
                    }
                }
            }
            .show()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATION_PERMISSION
            )
        }
    }

    private fun sendFeedback(helpful: Boolean) {
        LearningStore(this).recordFeedback(helpful)
        statusText.text = "Đang gửi phản hồi đến Termux..."
        val observationId = activeObservationId.takeIf { it > 0 }
            ?: LearningStore(this).lastObservationId()
        activeObservationId = observationId
        LocalAiClient.feedback(observationId, helpful) { response ->
            runOnUiThread {
                statusText.text = response.fold(
                    onSuccess = { "Đã gửi phản hồi đến Termux: $it" },
                    onFailure = { "Đã lưu phản hồi trên máy; chưa gửi được Termux: ${it.message}" }
                )
                resultText.text = LearningStore(this).feedbackSummary()
            }
        }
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

    private fun analyzeStillImage(uri: Uri) {
        statusText.text = "Đang nhận diện ảnh..."
        try {
            recognizer.process(InputImage.fromFilePath(this, uri))
                .addOnSuccessListener { visionText ->
                    val analysis = GameplayAnalyzer.analyze(visionText.text)
                    LearningStore(this).recordObservation(analysis.category)
                    resultText.text = analysis.message + "\n\nVĂN BẢN NHẬN DIỆN\n" + visionText.text
                    if (visionText.text.isNotBlank()) {
                        LocalAiClient.observe(this, analysis.category, visionText.text) { response ->
                            runOnUiThread {
                                response.fold(
                                    onSuccess = { body ->
                                        activeObservationId = runCatching {
                                            org.json.JSONObject(body).optInt("id", -1)
                                        }.getOrDefault(-1)
                                        statusText.text = if (activeObservationId > 0) {
                                            "Đã gửi OCR đến Termux · Mã quan sát #$activeObservationId"
                                        } else {
                                            "Termux đã nhận OCR nhưng không trả mã quan sát."
                                        }
                                    },
                                    onFailure = { statusText.text = "Termux chưa kết nối: ${it.message}" }
                                )
                            }
                        }
                    }
                }
                .addOnFailureListener { error ->
                    resultText.text = error.localizedMessage ?: "Không thể phân tích ảnh."
                }
        } catch (error: Exception) {
            resultText.text = error.localizedMessage ?: "Không mở được ảnh."
        }
    }

    override fun onDestroy() {
        recognizer.close()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_NOTIFICATION_PERMISSION = 4103
    }
}
