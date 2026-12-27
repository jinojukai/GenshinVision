package com.example.genshinvision

/**
 * Gợi ý theo văn bản OCR trên ảnh.
 * Bộ phân tích mẫu này không điều khiển game và không tự thực hiện thao tác.
 */
object GameplayAnalyzer {
    fun analyze(rawText: String): String {
        val text = rawText.lowercase()
        val hints = mutableListOf<String>()
        if (hasAny(text, "commission", "ủy thác", "daily")) {
            hints += "Có dấu hiệu liên quan đến nhiệm vụ/ủy thác. Kiểm tra mục nhiệm vụ để xem mục tiêu còn lại."
        }
        if (hasAny(text, "resin", "nhựa nguyên chất")) {
            hints += "Có thông tin về Nhựa Nguyên Chất. Bạn có thể kiểm tra phần thưởng và kế hoạch sử dụng nhựa."
        }
        if (hasAny(text, "adventure rank", "hạng mạo hiểm")) {
            hints += "Ảnh có thể đang hiển thị Hạng Mạo Hiểm. Kiểm tra tiến độ EXP và phần thưởng hạng."
        }
        if (hasAny(text, "teleport", "dịch chuyển")) {
            hints += "Có thể đang ở giao diện bản đồ/dịch chuyển. Đối chiếu điểm đến với tuyến đường dự định."
        }
        if (hasAny(text, "claim", "nhận", "reward", "phần thưởng")) {
            hints += "Có chữ liên quan đến nhận thưởng. Kiểm tra điều kiện trước khi xác nhận trong game."
        }
        if (hints.isEmpty()) {
            hints += "Chưa nhận diện được ngữ cảnh quen thuộc. Hãy thử ảnh rõ hơn, không bị che giao diện và có chữ trong game."
        }
        return hints.joinToString("\n\n") { "• " + it } +
            "\n\nLưu ý: Gợi ý chỉ dựa trên chữ nhận diện được; hãy tự kiểm tra trước khi thao tác."
    }

    private fun hasAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
