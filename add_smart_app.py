with open("/data/data/com.termux/files/home/JarvisApp/app/src/main/java/com/jarvis/assistant/MainActivity.kt", "r") as f:
    code = f.read()

old_block = '''                cmd.contains("settings") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); speak("Opening Settings"); return }
                else -> {
                    speak("Yeh app open nahi ho paya.")
                    statusText.text = "App not recognized: $cmd"
                    return
                }'''

new_block = '''                cmd.contains("settings") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); speak("Opening Settings"); return }
                cmd.contains("flipkart") -> { openAppSmart("com.flipkart.android", "https://www.flipkart.com", "Flipkart"); return }
                else -> {
                    val query = cmd.replace("open", "").replace("kholo", "").replace("chalu", "").replace("karo", "").trim()
                    if (query.isNotEmpty() && openAppByName(query)) return
                    speak("Yeh app open nahi ho paya.")
                    statusText.text = "App not recognized: $query"
                    return
                }'''

helper_fn = '''    private fun openAppByName(appName: String): Boolean {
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

    private fun openAppSmart('''

if "openAppByName" not in code:
    code = code.replace(old_block, new_block).replace("    private fun openAppSmart(", helper_fn)
    with open("/data/data/com.termux/files/home/JarvisApp/app/src/main/java/com/jarvis/assistant/MainActivity.kt", "w") as f:
        f.write(code)
    print("Smart app launcher added successfully!")
else:
    print("Already added.")
