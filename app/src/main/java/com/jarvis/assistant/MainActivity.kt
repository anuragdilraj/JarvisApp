cat << 'EOF' > ~/JarvisApp/app/src/main/java/com/jarvis/assistant/MainActivity.kt
package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private val REQ_VOICE = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        // Simple dark UI
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        statusText = TextView(this).apply {
            text = "JARVIS Ready\nSpeed: ${JarvisAccessibilityService.currentSpeed}"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 40)
        }

        val micBtn = Button(this).apply {
            text = "Speak Command"
            setOnClickListener { startVoiceInput() }
        }

        val accBtn = Button(this).apply {
            text = "Enable Accessibility Service"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val speedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 0)
        }

        listOf(WorkSpeed.SLOW, WorkSpeed.MEDIUM, WorkSpeed.FAST).forEach { speed ->
            val btn = Button(this).apply {
                text = speed.name
                setOnClickListener {
                    JarvisAccessibilityService.currentSpeed = speed
                    statusText.text = "Speed set to ${speed.name}"
                    speak("Speed set to ${speed.name.lowercase()}")
                }
            }
            speedRow.addView(btn)
        }

        layout.addView(statusText)
        layout.addView(micBtn)
        layout.addView(accBtn)
        layout.addView(speedRow)
        setContentView(layout)

        requestPermissionsIfNeeded()
    }

    private fun requestPermissionsIfNeeded() {
        val perms = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.CALL_PHONE
        )
        val missing = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 100)
        }
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS sun raha hai...")
        }
        startActivityForResult(intent, REQ_VOICE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val command = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            statusText.text = "Command: $command"
            handleQuickCommand(command.lowercase())
        }
    }

    private fun handleQuickCommand(cmd: String) {
        val service = JarvisAccessibilityService.instance
        if (service == null) {
            speak("Please enable Accessibility Service first.")
            return
        }

        when {
            cmd.contains("call pick") || cmd.contains("answer") -> {
                service.runShortcut("PICK_CALL", "")
                speak("Picking up call.")
            }
            cmd.contains("home") -> {
                service.runShortcut("HOME", "")
                speak("Going home.")
            }
            cmd.contains("back") -> {
                service.runShortcut("BACK", "")
            }
            cmd.contains("wifi") -> {
                service.runShortcut("OPEN_SETTINGS", "wifi")
                speak("Opening Wi-Fi settings.")
            }
            cmd.contains("bluetooth") -> {
                service.runShortcut("OPEN_SETTINGS", "bluetooth")
                speak("Opening Bluetooth settings.")
            }
            cmd.startsWith("tap ") -> {
                val target = cmd.removePrefix("tap ").trim()
                service.tapByText(target) { ok ->
                    if (ok) speak("Tapped $target") else speak("Could not find $target")
                }
            }
            else -> {
                speak("Command received: $cmd")
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("en", "IN")
        }
    }

    private fun speak(msg: String) {
        tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
EOF
