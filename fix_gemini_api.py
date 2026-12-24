path = "/data/data/com.termux/files/home/JarvisApp/app/src/main/java/com/jarvis/assistant/MainActivity.kt"
with open(path, "r") as f:
    code = f.read()

start_marker = "    private fun askGemini(question: String) {"
end_marker = "    private fun tryCalculate(cmd: String): String? {"

start_idx = code.find(start_marker)
end_idx = code.find(end_marker)

if start_idx == -1 or end_idx == -1:
    print("Markers not found!")
    exit(1)

new_fn = '''    private fun askGemini(question: String) {
        val apiKey = getApiKey()
        if (apiKey.isEmpty()) {
            statusText.text = "API Key not set"
            speak("Iska jawab dene ke liye pehle Set Private Gemini API Key mein apna key save karein.")
            return
        }

        statusText.text = "Thinking..."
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
                    put("model", "gemini-4-hydrogen")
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
                } else {
                    val shortErr = responseText.take(80).replace("\\n", " ")
                    runOnUiThread {
                        statusText.text = "AI error ($code): $shortErr"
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
            when {
                json.has("output_text") -> json.getString("output_text").trim()
                json.has("text") -> json.getString("text").trim()
                json.has("outputs") -> {
                    val arr = json.getJSONArray("outputs")
                    arr.getJSONObject(arr.length() - 1).optString("text", raw.take(120)).trim()
                }
                json.has("candidates") -> {
                    json.getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                        .trim()
                }
                else -> raw.take(120)
            }
        } catch (e: Exception) {
            raw.take(120)
        }
    }

'''

updated = code[:start_idx] + new_fn + code[end_idx:]
with open(path, "w") as f:
    f.write(updated)
print("Gemini interactions API updated successfully!")
