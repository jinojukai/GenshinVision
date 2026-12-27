package com.example.genshinvision

data class GameplayAnalysis(val category: String, val message: String)

/**
 * On-device OCR context rules. This is an extensible baseline, not a trained AI model.
 */
object GameplayAnalyzer {
    fun analyze(rawText: String): GameplayAnalysis {
        val text = rawText.lowercase()
        val hints = mutableListOf<String>()
        val categories = mutableListOf<String>()

        if (hasAny(text, "commission", "ủy thác", "daily")) {
            categories += "daily"
            hints += "Có dấu hiệu liên quan đến nhiệm vụ/ủy thác. Kiểm tra mục nhiệm vụ để xem mục tiêu còn lại."
        }
        if (hasAny(text, "resin", "nhựa nguyên chất")) {
            categories += "resin"
            hints += "Có thông tin về Nhựa Nguyên Chất. Bạn có thể kiểm tra phần thưởng và kế hoạch sử dụng nhựa."
        }
        if (hasAny(text, "adventure rank", "hạng mạo hiểm")) {
            categories += "rank"
            hints += "Ảnh có thể đang hiển thị Hạng Mạo Hiểm. Kiểm tra tiến độ EXP và phần thưởng hạng."
        }
        if (hasAny(text, "teleport", "dịch chuyển")) {
            categories += "map"
            hints += "Có thể đang ở giao diện bản đồ/dịch chuyển. Đối chiếu điểm đến với tuyến đường dự định."
        }
        if (hasAny(text, "claim", "nhận", "reward", "phần thưởng")) {
            categories += "reward"
            hints += "Có chữ liên quan đến nhận thưởng. Kiểm tra điều kiện trước khi xác nhận trong game."
        }
        if (hints.isEmpty()) {
            categories += "unknown"
            hints += "Chưa nhận diện được ngữ cảnh quen thuộc. Thử ảnh rõ hơn và có chữ giao diện dễ đọc."
        }

        return GameplayAnalysis(
            categories.distinct().joinToString("_"),
            hints.joinToString("\n\n") { "• $it" } +
                "\n\nGợi ý chỉ dựa trên chữ nhận diện được; hãy tự kiểm tra trước khi thao tác."
        )
    }

    private fun hasAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
