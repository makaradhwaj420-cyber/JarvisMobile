package com.karan.jarvismobile.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Live UI tree is read on-demand during agent execution loop
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    /**
     * Captures a compact, LLM-friendly representation of interactive UI elements on screen.
     */
    fun dumpScreenTree(maxElements: Int = 75): String {
        val root = rootInActiveWindow ?: return "Screen unavailable"
        val sb = StringBuilder()
        val pkg = root.packageName?.toString() ?: "unknown"
        sb.appendLine("CURRENT_APP: $pkg")
        var count = 0

        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null || count >= maxElements) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val isClickable = node.isClickable
            val isEditable = node.isEditable
            val label = when {
                text.isNotEmpty() && desc.isNotEmpty() && text != desc -> "$text ($desc)"
                text.isNotEmpty() -> text
                desc.isNotEmpty() -> desc
                else -> ""
            }

            if (label.isNotEmpty() && (isClickable || isEditable || text.length in 1..60)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 5 && rect.height() > 5 && rect.top >= 0) {
                    val cx = rect.centerX()
                    val cy = rect.centerY()
                    val role = when {
                        isEditable -> "INPUT"
                        isClickable -> "BTN"
                        else -> "TXT"
                    }
                    sb.appendLine("[$role] "${label.take(60)}" @($cx,$cy)")
                    count++
                }
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i))
            }
        }

        traverse(root)
        return sb.toString()
    }

    fun clickByText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = query.trim().lowercase()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()

            if (text == target || desc == target || text.contains(target) || desc.contains(target)) {
                var clickableNode: AccessibilityNodeInfo? = node
                while (clickableNode != null && !clickableNode.isClickable) {
                    clickableNode = clickableNode.parent
                }
                if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                    return true
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    fun typeText(textToType: String, pressEnter: Boolean = true): Boolean {
        val root = rootInActiveWindow ?: return false
        var targetInput = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

        if (targetInput == null || !targetInput.isEditable) {
            targetInput = findFirstEditable(root)
        }
        if (targetInput == null) return false

        targetInput.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetInput.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
        }
        val typed = targetInput.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        if (pressEnter && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            targetInput.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return typed
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    fun tapCoordinates(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    fun swipe(direction: String) {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val path = Path()

        when (direction.lowercase()) {
            "down" -> {
                path.moveTo(w * 0.5f, h * 0.75f)
                path.lineTo(w * 0.5f, h * 0.25f)
            }
            "up" -> {
                path.moveTo(w * 0.5f, h * 0.25f)
                path.lineTo(w * 0.5f, h * 0.75f)
            }
            "left" -> {
                path.moveTo(w * 0.8f, h * 0.5f)
                path.lineTo(w * 0.2f, h * 0.5f)
            }
            "right" -> {
                path.moveTo(w * 0.2f, h * 0.5f)
                path.lineTo(w * 0.8f, h * 0.5f)
            }
            else -> {
                path.moveTo(w * 0.5f, h * 0.75f)
                path.lineTo(w * 0.5f, h * 0.25f)
            }
        }

        val stroke = GestureDescription.StrokeDescription(path, 0, 350)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun goBack() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents() = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications() = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
}
