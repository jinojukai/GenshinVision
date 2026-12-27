package com.example.genshinvision

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Minimal read-only helper. It listens only for window changes in Android Settings
 * and GenshinVision. It never reads window content or performs UI actions.
 */
class SettingsAssistAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (packageName != "com.android.settings" && packageName != this.packageName) return
        // Intentionally no inspection, click, text entry, or gesture.
    }
    override fun onInterrupt() = Unit
}
