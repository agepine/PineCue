package cn.songge.prompt.probe

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class PromptAccessibility : AccessibilityService() {
    companion object {
        var connected: PromptAccessibility? = null
            private set
    }

    override fun onServiceConnected() {
        connected = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (connected === this) {
            connected = null
            Probe.onAccessLost?.invoke()
        }
        super.onDestroy()
    }
}
