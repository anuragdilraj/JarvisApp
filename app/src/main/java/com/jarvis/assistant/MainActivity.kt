package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private lateinit var accBtn: Button
    private lateinit var wakeBtn: Button
    private var speechRecognizer: SpeechRecognizer? = null
    private var isWakeModeOn = false
    private var waitingForCommand = false
    private val REQ_VOICE = 101
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.parseColor("#121212"))
        }

        statusText = TextView(this).apply {
            text = "JARVIS v2 Ready\nSpeed: ${JarvisAccessibilityService.currentSpeed}"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 40)
        }

        val micBtn = Button(this).apply {
            text = "Speak Command"
            setOnClickListener { startVoiceInput() }
        }

        wakeBtn = Button(this).apply {
            text = "Start 'Hey Jarvis' Mode"
            setOnClickListener { toggleWakeMode() }
        }

        accBtn = Button(this).apply {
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
        layout.addView(wakeBtn)
        layout.addView(accBtn)
        layout.addView(speedRow)
        setContentView(layout)

        requestPermissionsIfNeeded()
        updateAccessibilityButton()
    }

    override fun onResume() {
        super.onResume()
        updateAccessibilityButton()
    }

    private fun updateAccessibilityButton() {
        val isEnabled = JarvisAccessibilityService.instance != null
        if (isEnabled) {
            accBtn.text = "Accessibility Service: ON"
            accBtn.setBackgroundColor(Color.parseColor("#2E7D32"))
            accBtn.setTextColor(Color.WHITE)
        } else {
            accBtn.text = "Enable Accessibility Service (OFF)"
            accBtn.setBackgroundColor(Color.parseColor("#424242"))
            accBtn.setTextColor(Color.WHITE)
        }
    }

    private fun toggleWakeMode() {
        isWakeModeOn = !isWakeModeOn
        if (isWakeModeOn) {
            wakeBtn.text = "'Hey Jarvis' Mode: ON"
            wakeBtn.setBackgroundColor(Color.parseColor("#2E7D32"))
            wakeBtn.setTextColor(Color.WHITE)
            statusText.text = "Listening for 'Hey Jarvis'..."
            startContinuousListening()
        } else {
            wakeBtn.text = "Start 'Hey Jarvis' Mode"
            wakeBtn.setBackgroundColor(Color.parseColor("#424242"))
            wakeBtn.setTextColor(Color.WHITE)
            speechRecognizer?.destroy()
            speechRecognizer = null
            statusText.text = "Wake mode stopped"
        }
    }

    private fun startContinuousListening() {
        if (!isWakeModeOn) return
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (isWakeModeOn) handler.postDelayed({ startContinuousListening() }, 500)
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.lowercase() ?: ""
                    statusText.text = "Heard: $spoken"

                    if (waitingForCommand) {
                        waitingForCommand = false
                        handleQuickCommand(spoken)
                    } else if (spoken.contains("hey jarvis") || spoken.contains("jarvis")) {
                        waitingForCommand = true
                        speak("Kya kare malik?")
                    }

                    if (isWakeModeOn) handler.postDelayed({ startContinuousListening() }, 1200)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }
        speechRecognizer?.startListening(intent)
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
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

        // 1. Clock / Time
        if (cmd.contains("time") || cmd.contains("samay") || cmd.contains("baje")) {
            val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            statusText.text = "Time: $time"
            speak("Abhi time hua hai $time")
            return
        }

        // 2. Calendar / Date / Day
        if (cmd.contains("date") || cmd.contains("tarikh") || cmd.contains("din") || cmd.contains("today")) {
            val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            statusText.text = "Date: $date"
            speak("Aaj hai $date")
            return
        }

        // 3. Simple Calculator
        val mathAnswer = tryCalculate(cmd)
        if (mathAnswer != null) {
            statusText.text = "Answer: $mathAnswer"
            speak("Jawab hai $mathAnswer")
            return
        }

        // 4. Open Apps (YouTube, WhatsApp, Instagram, etc.)
        if (cmd.contains("open") || cmd.contains("kholo")) {
            val appPkg = when {
                cmd.contains("youtube") -> "com.google.android.youtube"
                cmd.contains("whatsapp") -> "com.whatsapp"
                cmd.contains("instagram") -> "com.instagram.android"
                cmd.contains("chrome") -> "com.android.chrome"
                cmd.contains("termux") -> "com.termux"
                cmd.contains("settings") -> "com.android.settings"
                cmd.contains("camera") -> "com.android.camera"
                cmd.contains("telegram") -> "org.telegram.messenger"
                else -> null
            }
            if (appPkg != null) {
                val launch = packageManager.getLaunchIntentForPackage(appPkg)
                if (launch != null) {
                    startActivity(launch)
                    speak("Opening app")
                } else {
                    speak("App installed nahi mila")
                }
                return
            }
        }

        // 5. Accessibility shortcuts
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

    private fun tryCalculate(cmd: String): String? {
        val clean = cmd.replace("plus", "+")
            .replace("minus", "-")
            .replace("multiply", "*")
            .replace("guna", "*")
            .replace("into", "*")
            .replace("x", "*")
            .replace("divide", "/")
            .replace("bhag", "/")
        val regex = Regex("""(\d+(?:\.\d+)?)\s*([+\-*/])\s*(\d+(?:\.\d+)?)""")
        val match = regex.find(clean) ?: return null
        val a = match.groupValues[1].toDouble()
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDouble()
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "Zero se divide nahi ho sakta"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toInt().toString() else String.format("%.2f", res)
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
        isWakeModeOn = false
        speechRecognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
