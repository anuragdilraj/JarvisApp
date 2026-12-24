package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private lateinit var logoView: ImageView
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

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0F1C"))
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(56, 64, 56, 64)
        }

        // Custom JARVIS Logo (Opacity reflects Accessibility status)
        logoView = ImageView(this).apply {
            setImageResource(R.drawable.ic_jarvis_logo)
            layoutParams = LinearLayout.LayoutParams(240, 240).apply {
                bottomMargin = 24
            }
            setOnClickListener { startVoiceInput() }
        }

        val titleText = TextView(this).apply {
            text = "J.A.R.V.I.S v3.0"
            textSize = 26f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            text = "Ready • Speed: ${JarvisAccessibilityService.currentSpeed}"
            textSize = 15f
            setTextColor(Color.parseColor("#B0BEC5"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 36)
        }

        fun makeBtn(label: String, bgHex: String = "#1B263B", onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
                setOnClickListener { onClick() }
            }
        }

        val micBtn = makeBtn("🎤  SPEAK COMMAND", "#00838F") { startVoiceInput() }

        wakeBtn = makeBtn("👂  START 'HEY JARVIS' MODE", "#1B263B") { toggleWakeMode() }

        accBtn = makeBtn("♿  ENABLE ACCESSIBILITY (OFF)", "#424242") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        val voiceBtn = makeBtn("🔐  SET JARVIS VOICE (LOCK)", "#1B263B") { showVoiceSetupDialog() }

        val updateBtn = makeBtn("⬇️  CHECK FOR UPDATES", "#1B263B") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/anuragdilraj/JarvisApp/actions")))
            speak("Opening GitHub updates page.")
        }

        val speedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 12)
        }

        listOf(WorkSpeed.SLOW, WorkSpeed.MEDIUM, WorkSpeed.FAST).forEach { speed ->
            val btn = Button(this).apply {
                text = speed.name
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#263238"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 8
                    marginStart = 8
                }
                setOnClickListener {
                    JarvisAccessibilityService.currentSpeed = speed
                    statusText.text = "Speed set to ${speed.name}"
                    speak("Speed set to ${speed.name.lowercase()}")
                }
            }
            speedRow.addView(btn)
        }

        layout.addView(logoView)
        layout.addView(titleText)
        layout.addView(statusText)
        layout.addView(micBtn)
        layout.addView(wakeBtn)
        layout.addView(accBtn)
        layout.addView(speedRow)
        layout.addView(voiceBtn)
        layout.addView(updateBtn)
        scroll.addView(layout)
        setContentView(scroll)

        requestPermissionsIfNeeded()
        updateAccessibilityStatusUI()
    }

    override fun onResume() {
        super.onResume()
        updateAccessibilityStatusUI()
    }

    // Dynamic Green Status + Floating/Logo Opacity (ON = 1.0 bright, OFF = 0.35 faded)
    private fun updateAccessibilityStatusUI() {
        val isEnabled = JarvisAccessibilityService.instance != null
        if (isEnabled) {
            accBtn.text = "✅  ACCESSIBILITY SERVICE: ON"
            accBtn.setBackgroundColor(Color.parseColor("#2E7D32"))
            logoView.alpha = 1.0f
        } else {
            accBtn.text = "♿  ENABLE ACCESSIBILITY (OFF)"
            accBtn.setBackgroundColor(Color.parseColor("#424242"))
            logoView.alpha = 0.35f
        }
    }

    private fun showVoiceSetupDialog() {
        val prefs = getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
        val currentName = prefs.getString("owner_name", "Malik") ?: "Malik"
        val input = EditText(this).apply { setText(currentName) }
        AlertDialog.Builder(this)
            .setTitle("Owner Profile & Voice Name")
            .setMessage("Apna naam likhein jisse JARVIS aapko bulayega:")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim().ifEmpty { "Malik" }
                prefs.edit().putString("owner_name", newName).apply()
                speak("Namaste $newName, profile save ho gaya.")
                statusText.text = "Owner set: $newName"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun getOwnerName(): String {
        return getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
            .getString("owner_name", "Malik") ?: "Malik"
    }

    private fun toggleWakeMode() {
        isWakeModeOn = !isWakeModeOn
        if (isWakeModeOn) {
            wakeBtn.text = "👂  'HEY JARVIS' MODE: ON"
            wakeBtn.setBackgroundColor(Color.parseColor("#2E7D32"))
            statusText.text = "Listening for 'Hey Jarvis'..."
            startContinuousListening()
        } else {
            wakeBtn.text = "👂  START 'HEY JARVIS' MODE"
            wakeBtn.setBackgroundColor(Color.parseColor("#1B263B"))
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
                    if (isWakeModeOn) handler.postDelayed({ startContinuousListening() }, 600)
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
                        speak("Kya kare ${getOwnerName()}?")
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

    private fun openAppSmart(pkg: String, fallbackUrl: String? = null, label: String = "app"): Boolean {
        return try {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                speak("Opening $label")
                true
            } else if (fallbackUrl != null) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speak("Opening $label in browser")
                true
            } else {
                speak("$label installed nahi mila")
                false
            }
        } catch (e: Exception) {
            if (fallbackUrl != null) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } else false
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

        // 3. Calculator
        val mathAnswer = tryCalculate(cmd)
        if (mathAnswer != null) {
            statusText.text = "Answer: $mathAnswer"
            speak("Jawab hai $mathAnswer")
            return
        }

        // 4. Open Apps (Fixed with QUERY_ALL_PACKAGES + browser fallback)
        if (cmd.contains("open") || cmd.contains("kholo") || cmd.contains("chalu")) {
            when {
                cmd.contains("youtube") -> { openAppSmart("com.google.android.youtube", "https://m.youtube.com", "YouTube"); return }
                cmd.contains("whatsapp") -> { openAppSmart("com.whatsapp", null, "WhatsApp"); return }
                cmd.contains("instagram") -> { openAppSmart("com.instagram.android", "https://instagram.com", "Instagram"); return }
                cmd.contains("chrome") -> { openAppSmart("com.android.chrome", "https://google.com", "Chrome"); return }
                cmd.contains("termux") -> { openAppSmart("com.termux", null, "Termux"); return }
                cmd.contains("telegram") -> { openAppSmart("org.telegram.messenger", null, "Telegram"); return }
                cmd.contains("settings") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); speak("Opening Settings"); return }
            }
        }

        // 5. Accessibility Actions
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
