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
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private lateinit var logoView: ImageView
    private lateinit var accBtn: Button
    private lateinit var wakeBtn: Button
    private var speechRecognizer: SpeechRecognizer? = null
    private var isWakeModeOn = false
    private var waitingForCommand = false
    private var isRestartScheduled = false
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
            setPadding(56, 60, 56, 60)
        }

        logoView = ImageView(this).apply {
            setImageResource(R.drawable.ic_jarvis_logo)
            layoutParams = LinearLayout.LayoutParams(220, 220).apply {
                bottomMargin = 20
            }
            setOnClickListener { startVoiceInput() }
        }

        val titleText = TextView(this).apply {
            text = "J.A.R.V.I.S v4.5"
            textSize = 26f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            text = "Ready • Speed: ${JarvisAccessibilityService.currentSpeed}"
            textSize = 15f
            setTextColor(Color.parseColor("#B0BEC5"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 32)
        }

        fun makeBtn(label: String, bgHex: String = "#1B263B", onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 18 }
                setOnClickListener { onClick() }
            }
        }

        val micBtn = makeBtn("🎤  SPEAK COMMAND", "#00838F") { startVoiceInput() }

        wakeBtn = makeBtn("👂  START 'HEY JARVIS' MODE", "#1B263B") { toggleWakeMode() }

        accBtn = makeBtn("♿  ENABLE ACCESSIBILITY (OFF)", "#424242") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        val apiBtn = makeBtn("🔑  SET PRIVATE GEMINI API KEY", "#1B263B") { showApiKeyDialog() }
        val voiceBtn = makeBtn("🔐  SET OWNER NAME", "#1B263B") { showOwnerNameDialog() }
        val ttsVoiceBtn = makeBtn("🗣️  CHANGE AI VOICE", "#1B263B") { showTtsVoiceDialog() }
        val updateBtn = makeBtn("⬇️  CHECK FOR UPDATES", "#1B263B") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/anuragdilraj/JarvisApp/actions")))
            speak("Opening GitHub updates page.")
        }

        val speedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 18)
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
        layout.addView(apiBtn)
        layout.addView(voiceBtn)
        layout.addView(ttsVoiceBtn)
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

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)
        val input = EditText(this).apply {
            hint = "Paste Gemini API Key here"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("gemini_key", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Private Gemini API Key")
            .setMessage("Yeh key sirf aapke phone mein save rahegi, kahin share nahi hogi.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val key = input.text.toString().trim()
                prefs.edit().putString("gemini_key", key).apply()
                statusText.text = if (key.isNotEmpty()) "API Key saved privately!" else "API Key cleared"
                speak(if (key.isNotEmpty()) "API key save ho gaya." else "API key hata diya gaya.")
            }
            .setNeutralButton("Test Key") { _, _ ->
                val key = input.text.toString().trim()
                if (key.isNotEmpty()) {
                    prefs.edit().putString("gemini_key", key).apply()
                    askGemini("Say 'API key working' in 3 words.")
                } else {
                    speak("Pehle API key paste karein.")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun getApiKey(): String {
        return getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)
            .getString("gemini_key", "") ?: ""
    }

    private fun showOwnerNameDialog() {
        val prefs = getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)
        val currentName = prefs.getString("owner_name", "Malik") ?: "Malik"
        val input = EditText(this).apply { setText(currentName) }
        AlertDialog.Builder(this)
            .setTitle("Owner Profile Name")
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

    private fun showTtsVoiceDialog() {
        val available = tts.voices?.filter { it.locale.language == "en" || it.locale.language == "hi" }
            ?.sortedBy { it.name } ?: emptyList()
        if (available.isEmpty()) {
            speak("Is phone par extra voices nahi mili.")
            return
        }
        val names = available.map { "${it.locale.displayName} (${it.name})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select JARVIS Voice")
            .setItems(names) { _, which ->
                val chosen = available[which]
                tts.voice = chosen
                getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)
                    .edit().putString("tts_voice_name", chosen.name).apply()
                statusText.text = "Voice: ${chosen.name}"
                speak("Namaste, ab main is awaaz mein bolunga.")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun getOwnerName(): String {
        return getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)
            .getString("owner_name", "Malik") ?: "Malik"
    }

    private fun toggleWakeMode() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionsIfNeeded()
            speak("Mic permission allow karein.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusText.text = "Voice recognition unavailable"
            speak("Is phone par continuous voice recognition available nahi hai.")
            return
        }

        isWakeModeOn = !isWakeModeOn
        waitingForCommand = false
        if (isWakeModeOn) {
            wakeBtn.text = "👂  'HEY JARVIS' MODE: ON"
            wakeBtn.setBackgroundColor(Color.parseColor("#2E7D32"))
            statusText.text = "Listening for 'Hey Jarvis'..."
            speak("Hey Jarvis mode on hai.")
            scheduleListen(1200)
        } else {
            wakeBtn.text = "👂  START 'HEY JARVIS' MODE"
            wakeBtn.setBackgroundColor(Color.parseColor("#1B263B"))
            handler.removeCallbacksAndMessages(null)
            speechRecognizer?.destroy()
            speechRecognizer = null
            statusText.text = "Wake mode stopped"
        }
    }

    private fun scheduleListen(delayMs: Long) {
        if (!isWakeModeOn || isRestartScheduled) return
        isRestartScheduled = true
        handler.postDelayed({
            isRestartScheduled = false
            startContinuousListening()
        }, delayMs)
    }

    private fun startContinuousListening() {
        if (!isWakeModeOn) return
        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            statusText.text = if (waitingForCommand) "Boliye, kya kaam hai?" else "Listening for 'Hey Jarvis'..."
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onError(error: Int) {
                            scheduleListen(1000)
                        }
                        override fun onResults(results: Bundle?) {
                            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()?.lowercase()?.trim() ?: ""
                            if (spoken.isNotEmpty()) {
                                statusText.text = "Heard: $spoken"
                                if (waitingForCommand) {
                                    waitingForCommand = false
                                    handleQuickCommand(spoken)
                                    scheduleListen(2400)
                                    return
                                } else if (spoken.contains("hey jarvis") || spoken.contains("jarvis") || spoken.contains("जार्विस")) {
                                    waitingForCommand = true
                                    speak("Kya kare ${getOwnerName()}?")
                                    scheduleListen(1800)
                                    return
                                }
                            }
                            scheduleListen(900)
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            statusText.text = "Mic error: retry..."
            scheduleListen(1500)
        }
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
        try {
            startActivityForResult(intent, REQ_VOICE)
        } catch (e: Exception) {
            speak("Mic open nahi ho paya.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val command = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            statusText.text = "Command: $command"
            handleQuickCommand(command.lowercase())
        }
    }

    private fun openAppByName(appName: String): Boolean {
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase()
            if (label.contains(appName)) {
                val launch = pm.getLaunchIntentForPackage(app.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launch)
                    speak("Opening $label")
                    return true
                }
            }
        }
        return false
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
                speak("$label installed nahi mila, open nahi ho paya.")
                false
            }
        } catch (e: Exception) {
            speak("$label open nahi ho paya.")
            false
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

        // 4. Open Any Installed App
        if (cmd.contains("open") || cmd.contains("kholo") || cmd.contains("chalu")) {
            when {
                cmd.contains("youtube") -> { openAppSmart("com.google.android.youtube", "https://m.youtube.com", "YouTube"); return }
                cmd.contains("whatsapp") -> { openAppSmart("com.whatsapp", null, "WhatsApp"); return }
                cmd.contains("instagram") -> { openAppSmart("com.instagram.android", "https://instagram.com", "Instagram"); return }
                cmd.contains("flipkart") -> { openAppSmart("com.flipkart.android", "https://www.flipkart.com", "Flipkart"); return }
                cmd.contains("chrome") -> { openAppSmart("com.android.chrome", "https://google.com", "Chrome"); return }
                cmd.contains("termux") -> { openAppSmart("com.termux", null, "Termux"); return }
                cmd.contains("telegram") -> { openAppSmart("org.telegram.messenger", null, "Telegram"); return }
                cmd.contains("settings") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); speak("Opening Settings"); return }
                else -> {
                    val query = cmd.replace("open", "").replace("kholo", "").replace("chalu", "").replace("karo", "").trim()
                    if (query.isNotEmpty() && openAppByName(query)) return
                    speak("Yeh app open nahi ho paya.")
                    statusText.text = "App not found: $query"
                    return
                }
            }
        }

        // 5. Google search shortcut
        if (cmd.startsWith("search ")) {
            val query = cmd.removePrefix("search ").trim()
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            speak("Google par search kar raha hoon.")
            return
        }

        // 6. Accessibility Actions
        if (cmd.contains("call pick") || cmd.contains("answer")) {
            if (service != null && service.runShortcut("PICK_CALL", "")) speak("Call pick kar liya.")
            else speak("Call pick nahi ho paya.")
            return
        }
        if (cmd.contains("home")) {
            if (service != null && service.runShortcut("HOME", "")) speak("Going home.")
            else speak("Home par nahi ja paya, Accessibility on karein.")
            return
        }
        if (cmd.contains("back")) {
            if (service != null && service.runShortcut("BACK", "")) return
            else { speak("Back nahi ho paya, Accessibility on karein."); return }
        }
        if (cmd.contains("wifi")) {
            if (service != null && service.runShortcut("OPEN_SETTINGS", "wifi")) speak("Opening Wi-Fi settings.")
            else speak("Wi-Fi settings nahi khul paya.")
            return
        }
        if (cmd.contains("bluetooth")) {
            if (service != null && service.runShortcut("OPEN_SETTINGS", "bluetooth")) speak("Opening Bluetooth settings.")
            else speak("Bluetooth settings nahi khul paya.")
            return
        }
        if (cmd.startsWith("tap ")) {
            val target = cmd.removePrefix("tap ").trim()
            if (service == null) {
                speak("Tap nahi ho paya, pehle Accessibility on karein.")
            } else {
                service.tapByText(target) { ok ->
                    if (ok) speak("Tapped $target") else speak("$target screen par nahi mila, tap nahi hua.")
                }
            }
            return
        }

        // 7. Ask Gemini AI
        askGemini(cmd)
    }

    private fun askGemini(question: String, fallback: Boolean = false) {
        val apiKey = getApiKey()
        if (apiKey.isEmpty()) {
            statusText.text = "API Key not set"
            speak("Iska jawab dene ke liye pehle Set Private Gemini API Key mein apna key save karein.")
            return
        }

        val modelName = if (fallback) "gemini-2.5-flash" else "gemini-4-hydrogen"
        statusText.text = if (fallback) "Retrying with backup model..." else "Thinking..."

        thread {
            try {
                val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/interactions")
                val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                    connectTimeout = 10000
                    readTimeout = 15000
                    doOutput = true
                }

                val body = JSONObject().apply {
                    put("model", modelName)
                    put("input", "Reply in short, clear Hinglish (1-2 sentences max) suitable for voice output. If you cannot do the task directly, clearly say 'Nahi ho payega'. User said: $question")
                }

                OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val responseText = if (stream != null) BufferedReader(InputStreamReader(stream)).use { it.readText() } else ""

                if (code in 200..299) {
                    val reply = extractReplyText(responseText)
                    runOnUiThread {
                        statusText.text = reply
                        speak(reply)
                    }
                } else if (code == 503 && !fallback) {
                    askGemini(question, fallback = true)
                } else {
                    runOnUiThread {
                        statusText.text = "AI error ($code)"
                        speak("Yeh kaam abhi nahi ho paya, error $code.")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = "Failed: ${e.message?.take(40)}"
                    speak("Yeh kaam nahi hua, connection check karein.")
                }
            }
        }
    }

    private fun extractReplyText(raw: String): String {
        return try {
            val json = JSONObject(raw)
            val found = findTextInJson(json)
            if (!found.isNullOrBlank()) found.trim() else "Jawab parse nahi ho paya."
        } catch (e: Exception) {
            "Response samajh nahi aaya."
        }
    }

    private fun findTextInJson(obj: Any?): String? {
        when (obj) {
            is JSONObject -> {
                if (obj.has("text") && obj.opt("text") is String) {
                    val t = obj.optString("text").trim()
                    if (t.isNotEmpty()) return t
                }
                if (obj.has("output_text") && obj.opt("output_text") is String) {
                    val t = obj.optString("output_text").trim()
                    if (t.isNotEmpty()) return t
                }
                val preferredKeys = listOf("outputs", "output", "steps", "messages", "content", "parts", "candidates", "response")
                for (k in preferredKeys) {
                    if (obj.has(k)) {
                        val res = findTextInJson(obj.opt(k))
                        if (!res.isNullOrBlank()) return res
                    }
                }
            }
            is JSONArray -> {
                for (i in obj.length() - 1 downTo 0) {
                    val res = findTextInJson(obj.opt(i))
                    if (!res.isNullOrBlank()) return res
                }
            }
        }
        return null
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
            val savedVoice = getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)
                .getString("tts_voice_name", null)
            if (savedVoice != null) {
                tts.voices?.firstOrNull { it.name == savedVoice }?.let { tts.voice = it }
            }
        }
    }

    private fun speak(msg: String) {
        tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    override fun onDestroy() {
        isWakeModeOn = false
        handler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
