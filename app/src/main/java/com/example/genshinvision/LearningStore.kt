package com.example.genshinvision

import android.content.Context

/**
 * Lightweight on-device preference memory.
 * This stores user feedback and observation counts; it does not train model weights.
 */
class LearningStore(context: Context) {
    private val prefs = context.getSharedPreferences("local_learning_memory", Context.MODE_PRIVATE)

    fun recordObservation(category: String) {
        if (category.isBlank()) return
        val key = "seen_" + category
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    fun recordFeedback(helpful: Boolean) {
        val key = if (helpful) "feedback_helpful" else "feedback_not_helpful"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    fun saveLastObservation(message: String) {
        prefs.edit().putString("last_observation", message).apply()
    }

    fun lastObservation(): String = prefs.getString("last_observation", "") ?: ""

    fun saveLastObservationId(id: Int) {
        if (id > 0) prefs.edit().putInt("last_termux_observation_id", id).apply()
    }

    fun lastObservationId(): Int = prefs.getInt("last_termux_observation_id", -1)

    fun feedbackSummary(): String {
        val yes = prefs.getInt("feedback_helpful", 0)
        val no = prefs.getInt("feedback_not_helpful", 0)
        return "Hữu ích: $yes · Chưa đúng: $no"
    }
}
