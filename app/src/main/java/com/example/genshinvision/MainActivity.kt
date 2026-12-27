package com.example.genshinvision

import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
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
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) analyzeScreenshot(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = TextView(this).apply {
            text = "GenshinVision"
            textSize = 25f
            setPadding(0, 0, 0, 12)
        }
        statusText = TextView(this).apply {
            text = "Chọn ảnh chụp màn hình Genshin Impact để phân tích."
            textSize = 16f
            setPadding(0, 8, 0, 16)
        }
        val chooseButton = Button(this).apply {
            text = "Chọn ảnh màn hình"
            setOnClickListener { imagePicker.launch("image/*") }
        }
        resultText = TextView(this).apply {
            textSize = 15f
            setTextIsSelectable(true)
            setPadding(0, 16, 0, 16)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            addView(title)
            addView(statusText)
            addView(chooseButton)
            addView(resultText)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun analyzeScreenshot(uri: Uri) {
        statusText.text = "Đang nhận diện nội dung ảnh..."
        resultText.text = ""
        try {
            val image = InputImage.fromFilePath(this, uri)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val recognized = visionText.text
                    statusText.text = "Phân tích hoàn tất (xử lý trên thiết bị)."
                    resultText.text = "GỢI Ý\n\n" + GameplayAnalyzer.analyze(recognized) +
                        "\n\nVĂN BẢN NHẬN DIỆN\n\n" +
                        (recognized.ifBlank { "Không nhận diện được chữ trong ảnh." })
                }
                .addOnFailureListener { error ->
                    statusText.text = "Không thể phân tích ảnh."
                    resultText.text = error.localizedMessage ?: "Lỗi không xác định."
                }
        } catch (error: Exception) {
            statusText.text = "Không mở được ảnh."
            resultText.text = error.localizedMessage ?: "Lỗi không xác định."
        }
    }

    override fun onDestroy() {
        recognizer.close()
        super.onDestroy()
    }
}
