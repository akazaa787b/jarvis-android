package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val output = StringBuilder()
        collect(root, output, 0)
        val captured = output.toString().trim().take(6000)
        if (captured.isNotBlank()) {
            getSharedPreferences("jarvis_screen", MODE_PRIVATE).edit()
                .putString("visible_text", captured)
                .apply()
        }
        root.recycle()
    }
    private fun collect(node: AccessibilityNodeInfo?, output: StringBuilder, depth: Int) {
        if (node == null || depth > 25 || output.length > 6000) return
        if (!node.isPassword) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { if (output.isNotEmpty()) output.append(" | "); output.append(it) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { if (output.isNotEmpty()) output.append(" | "); output.append(it) }
        }
        for (i in 0 until node.childCount) collect(node.getChild(i), output, depth + 1)
    }
    override fun onInterrupt() {}
}