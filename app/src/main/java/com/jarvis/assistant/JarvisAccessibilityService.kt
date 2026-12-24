cat << 'EOF' > ~/JarvisApp/app/src/main/java/com/jarvis/assistant/JarvisAccessibilityService.kt
package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

enum class WorkSpeed(val stepDelayMs: Long, val tapDurationMs: Long) {
    SLOW(2500L, 600L),
    MEDIUM(1200L, 300L),
    FAST(350L, 120L)
}

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        var instance: JarvisAccessibilityService? = null
        var currentSpeed: WorkSpeed = WorkSpeed.MEDIUM
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) instance = null
    }

    // 1. SEE: Screen ke sabhi text, tabs aur buttons ki list nikalna
    fun getScreenUiTree(): String {
        val root = rootInActiveWindow ?: return "Screen empty"
        val sb = StringBuilder()
        traverseNode(root, sb)
        return sb.toString()
    }

    private fun traverseNode(node: AccessibilityNodeInfo?, sb: StringBuilder) {
        if (node == null) return
        val label = node.text?.toString() ?: node.contentDescription?.toString() ?: ""
        if (label.isNotEmpty() || node.isClickable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            sb.append("[${label.take(40)}] click=${node.isClickable} xy=(${rect.centerX()},${rect.centerY()})\n")
        }
        for (i in 0 until node.childCount) {
            traverseNode(node.getChild(i), sb)
        }
    }

    // 2. ACT: Screen par kisi bhi text/tab ko dhoondhkar tap karna
    fun tapByText(targetText: String, onDone: (Boolean) -> Unit) {
        val root = rootInActiveWindow ?: run { onDone(false); return }
        val node = findNodeByText(root, targetText.lowercase())
        if (node != null) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            tapAt(rect.centerX().toFloat(), rect.centerY().toFloat()) { onDone(true) }
        } else {
            onDone(false)
        }
    }

    private fun findNodeByText(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (text.contains(query) || desc.contains(query)) return node
        for (i in 0 until node.childCount) {
            val found = findNodeByText(node.getChild(i), query)
            if (found != null) return found
        }
        return null
    }

    // 3. ACT: Exact (x, y) par Speed ke hisaab se tap karna
    fun tapAt(x: Float, y: Float, onComplete: () -> Unit = {}) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, currentSpeed.tapDurationMs))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onComplete()
            }
        }, null)
    }

    // 4. TYPE: Active text box mein text type karna
    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    // 5. CALL PICK: Incoming call uthana
    @Suppress("MissingPermission")
    fun answerIncomingCall(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                tm.acceptRingingCall()
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    // 6. FAST SHORTCUTS: Bina screen click kiye seedha kaam
    fun runShortcut(action: String, target: String): Boolean {
        return try {
            when (action.uppercase()) {
                "OPEN_APP" -> {
                    val intent = packageManager.getLaunchIntentForPackage(target)
                    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent != null) { startActivity(intent); true } else false
                }
                "OPEN_URL" -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent); true
                }
                "OPEN_SETTINGS" -> {
                    val settingAction = when (target.lowercase()) {
                        "wifi" -> Settings.ACTION_WIFI_SETTINGS
                        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                        "display" -> Settings.ACTION_DISPLAY_SETTINGS
                        "sound" -> Settings.ACTION_SOUND_SETTINGS
                        else -> Settings.ACTION_SETTINGS
                    }
                    startActivity(Intent(settingAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }
                "SET_ALARM" -> {
                    val parts = target.split(":")
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, parts[0].toInt())
                        putExtra(AlarmClock.EXTRA_MINUTES, parts[1].toInt())
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent); true
                }
                "PICK_CALL" -> answerIncomingCall()
                "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
                "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
                "RECENTS" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
                else -> false
            }
        } catch (e: Exception) {
            false
        }
    }
}
EOF
