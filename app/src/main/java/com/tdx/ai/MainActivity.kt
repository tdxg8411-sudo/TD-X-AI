package com.tdx.ai

import android.app.Activity
import android.app.AlertDialog
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.net.Uri
import android.util.Base64
import android.os.Bundle
import android.speech.RecognizerIntent
import android.content.Intent
import android.widget.*
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.text.InputType
import android.content.Context
import android.speech.tts.TextToSpeech
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.Calendar
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var chatLayout: LinearLayout
    private lateinit var input: EditText
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private lateinit var robotStatus: TextView
    private lateinit var robotFace: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var requestInProgress = false
    private var selectedAttachment: Pair<ByteArray, String>? = null
    private val prefs by lazy { getSharedPreferences("tdx_ai_settings", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 8, 14, 10)
            setBackgroundColor(Color.rgb(20, 20, 20))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2, 5, 2, 10)
        }
        val logo = ImageView(this).apply {
            setImageResource(com.tdx.ai.R.drawable.tdx_logo)
            contentDescription = "TD X AI logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(logo, LinearLayout.LayoutParams(34, 34).apply { setMargins(0, 0, 9, 0) })
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(TextView(this).apply {
            text = "TD X AI"
            textSize = 19f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        titleBox.addView(TextView(this).apply {
            text = "AI assistant"
            textSize = 10f
            setTextColor(Color.LTGRAY)
        })
        header.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Button(this).apply {
            text = "🧠"
            contentDescription = "Brain model"
            setOnClickListener { showModelDialog() }
        })
        header.addView(Button(this).apply {
            text = "⋯"
            contentDescription = "More settings"
            setOnClickListener {
                val items = arrayOf("API Key", "Web Search", "YouTube", "Reminder", "Clear chat")
                AlertDialog.Builder(this@MainActivity).setItems(items) { _, which ->
                    when (which) {
                        0 -> showApiKeyDialog()
                        1 -> openWebSearch()
                        2 -> openYouTubeSearch()
                        3 -> showReminderDialog()
                        4 -> confirmClearChat()
                    }
                }.show()
            }
        })
        root.addView(header)

        status = TextView(this).apply {
            text = if (apiKey().isBlank()) "API Key सेट करें" else "ऑनलाइन होने के लिए तैयार"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            setPadding(4, 0, 4, 8)
        }
        root.addView(status)

        val robotPanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 10, 14, 10)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(31, 37, 48))
                cornerRadius = 20f
            }
        }
        robotFace = TextView(this).apply {
            text = "🤖"
            textSize = 42f
            gravity = Gravity.CENTER
            contentDescription = "TD X AI talking robot"
        }
        robotPanel.addView(robotFace, LinearLayout.LayoutParams(58, 58).apply { setMargins(0, 0, 12, 0) })
        val robotText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        robotText.addView(TextView(this).apply {
            text = "नमस्ते! मैं TD X AI हूँ"
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        robotStatus = TextView(this).apply {
            text = "आपसे बात करने के लिए तैयार हूँ"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        }
        robotText.addView(robotStatus)
        robotPanel.addView(robotText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(robotPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 2, 0, 8)
        })

        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(0, 4, 0, 8)
        }
        chatLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 4, 0, 4)
        }
        scroll.addView(chatLayout)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(7, 5, 7, 5)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(43, 43, 43))
                cornerRadius = 26f
                setStroke(1, Color.rgb(75, 75, 75))
            }
        }
        composer.addView(Button(this).apply {
            text = "+"
            textSize = 23f
            setPadding(3, 0, 3, 0)
            minWidth = 42
            setOnClickListener { pickAttachment() }
        })
        input = EditText(this).apply {
            hint = "Message TD X AI"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(8, 8, 8, 8)
            minHeight = 48
            maxLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = null
        }
        composer.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        composer.addView(Button(this).apply {
            text = "🎤"
            contentDescription = "Voice input"
            setOnClickListener { startVoice() }
        })
        composer.addView(Button(this).apply {
            text = "↑"
            textSize = 21f
            contentDescription = "Send message"
            setOnClickListener { sendMessage() }
        })
        root.addView(composer)
        setContentView(root)
        restoreChatHistory()
    }

    private fun apiKey(): String = prefs.getString("gemini_api_key", "") ?: ""

    private fun modelId(): String = prefs.getString("gemini_model", "gemini-3.8-flash") ?: "gemini-3.8-flash"

    private fun showModelDialog() {
        val models = arrayOf("Gemini 3.8 Flash — अधिक शक्तिशाली", "Gemini 3.5 Flash-Lite — तेज़")
        val ids = arrayOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
        val selected = ids.indexOf(modelId()).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("TD X AI का Brain")
            .setMessage("ज़्यादा कठिन सवालों और गहरी reasoning के लिए 3.8 Flash चुनें।")
            .setSingleChoiceItems(models, selected) { dialog, which ->
                prefs.edit().putString("gemini_model", ids[which]).apply()
                status.text = "AI मॉडल: " + ids[which]
                Toast.makeText(this, models[which] + " चुना गया", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("बंद करें", null)
            .show()
    }

    private fun showApiKeyDialog() {
        val field = EditText(this).apply {
            hint = "Gemini API Key यहाँ पेस्ट करें"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(apiKey())
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini API Key")
            .setMessage("Key केवल इस फोन में सेव होगी; इसे GitHub कोड में नहीं रखा जाएगा।")
            .setView(field)
            .setPositiveButton("Save") { _, _ ->
                val key = field.text.toString().trim()
                prefs.edit().putString("gemini_api_key", key).apply()
                status.text = if (key.isBlank()) "AI कनेक्शन सेट नहीं है" else "API Key सेव हो गई"
                Toast.makeText(this, "सेटिंग सेव हो गई", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Remove") { _, _ ->
                prefs.edit().remove("gemini_api_key").apply()
                status.text = "AI कनेक्शन सेट नहीं है"
            }
            .show()
    }

    private fun sendMessage() {
        val message = input.text.toString().trim()
        if (message.isEmpty() && selectedAttachment == null) return
        if (requestInProgress) {
            Toast.makeText(this, "पहले मौजूदा जवाब पूरा होने दें।", Toast.LENGTH_SHORT).show()
            return
        }
        val attachment = selectedAttachment
        val displayMessage = if (attachment == null) message else (message.ifBlank { "इस अटैचमेंट को समझाइए।" } + " [फाइल जोड़ी गई]")
        addMessage(displayMessage, true)
        input.text.clear()
        selectedAttachment = null
        val key = apiKey()
        if (key.isBlank()) {
            addMessage("पहले ऊपर API Key दबाकर अपनी Gemini API Key सेव करें।", false)
            return
        }

        requestInProgress = true
        status.text = "TD X AI जवाब तैयार कर रहा है..."
        val placeholder = addMessage("जवाब आ रहा है...", false)
        thread {
            try {
                val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/${modelId()}:generateContent")
                val connection = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", key)
                }
                val history = loadChatHistory()
                history.put(JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", displayMessage))))
                saveChatHistory(history)
                val requestHistory = JSONArray()
                for (i in 0 until history.length()) requestHistory.put(history.getJSONObject(i))
                val userParts = JSONArray().put(JSONObject().put("text", message.ifBlank { "इस अटैचमेंट का विश्लेषण करें।" }))
                if (attachment != null) {
                    if (attachment.second == "text/plain") {
                        userParts.put(JSONObject().put("text", String(attachment.first, Charsets.UTF_8)))
                    } else {
                        userParts.put(JSONObject().put("inlineData", JSONObject()
                            .put("mimeType", attachment.second)
                            .put("data", Base64.encodeToString(attachment.first, Base64.NO_WRAP))))
                    }
                }
                requestHistory.put(JSONObject().put("role", "user").put("parts", userParts))
                history.put(JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", displayMessage))))
                val body = JSONObject().put("contents", requestHistory)
                    .put("systemInstruction", JSONObject().put("parts",
                        JSONArray().put(JSONObject().put("text",
                            "You are TD X AI, a warm, highly capable conversational assistant. Speak naturally like a thoughtful human conversation partner, not like a form, search box, or scripted bot. Always reply in the language and style the user uses; for Hindi/Hinglish, use simple everyday Hindi/Hinglish. Understand short follow-ups using the full conversation history. Answer the actual question directly, explain clearly with useful detail, and ask at most one brief follow-up only when needed. Do not repeat greetings, API-key instructions, or generic disclaimers in every reply. Be friendly, curious, patient, confident but honest; admit uncertainty rather than inventing facts. Help with general knowledge, reasoning, writing, study, coding, Android, YouTube, planning, and productivity. Never claim you performed actions on the phone, searched the web, created files, or changed accounts unless a tool actually did it. Ask permission before actions that affect the user's device or data."))))
                    .put("generationConfig", JSONObject()
                        .put("temperature", 0.7)
                        .put("maxOutputTokens", 4096))
                    .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                connection.disconnect()

                val json = JSONObject(response)
                if (code !in 200..299) {
                    val messageText = json.optJSONObject("error")?.optString("message") ?: "API request असफल हुई (HTTP $code)"
                    val quotaError = code == 429 ||
                        messageText.contains("quota", ignoreCase = true) ||
                        messageText.contains("rate limit", ignoreCase = true)
                    runOnUiThread {
                        val friendlyError = if (quotaError) {
                            "Abhi Gemini ki free usage limit poori ho gayi hai. Main tumhara message samajh gaya, lekin AI server se jawab nahi aa paya. Thodi der baad dobara try karo, ya 🧠 button se Gemini 3.5 Flash-Lite chuno. Agar uski limit bhi poori hai, to Google AI Studio mein quota reset ya billing check karni hogi."
                        } else {
                            "Maaf karna, abhi AI se connection nahi ho paaya. Error: $messageText"
                        }
                        placeholder.text = friendlyError
                        requestInProgress = false
                        status.text = if (quotaError) "Gemini usage limit • jawab ke liye quota chahiye" else "कनेक्शन में समस्या"
                        robotStatus.text = "Tumhara message mila hai"
                        if (ttsReady) {
                            robotStatus.text = "🔊 Baat kar raha hoon..."
                            tts?.speak(friendlyError, TextToSpeech.QUEUE_FLUSH, null, "tdx_error")
                        }
                    }
                } else {
                    val parts = json.optJSONArray("candidates")
                        ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                    val answer = if (parts == null) "" else (0 until parts.length())
                        .mapNotNull { index -> parts.optJSONObject(index)?.optString("text") }
                        .filter { it.isNotBlank() }.joinToString("\n")
                    val finalAnswer = answer.ifBlank { "माफ़ कीजिए, जवाब नहीं मिला।" }
                    history.put(JSONObject()
                        .put("role", "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", finalAnswer))))
                    saveChatHistory(history)
                    runOnUiThread {
                        placeholder.text = finalAnswer
                        requestInProgress = false
                        status.text = "ऑनलाइन • " + modelId() + " • बातचीत सेव है"
                        if (ttsReady) {
                            robotStatus.text = "🔊 बोल रहा हूँ..."
                            tts?.speak(finalAnswer, TextToSpeech.QUEUE_FLUSH, null, "tdx_reply")
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    placeholder.text = "कनेक्शन नहीं हो पाया। इंटरनेट और API Key जाँचें।"
                    requestInProgress = false
                    status.text = "ऑफलाइन / त्रुटि"
                }
            }
        }
    }

    private fun pickAttachment() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "application/pdf", "text/plain", "video/mp4"))
        }
        startActivityForResult(intent, 101)
    }

    private fun openWebSearch() {
        val query = input.text.toString().trim().ifBlank { "आज की मुख्य खबरें" }
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
    }

    private fun openYouTubeSearch() {
        val query = input.text.toString().trim().ifBlank { "लोकप्रिय वीडियो" }
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))))
    }

    private fun showReminderDialog() {
        val titleField = EditText(this).apply { hint = "रिमाइंडर किस बात का है?"; setText(input.text.toString()) }
        AlertDialog.Builder(this).setTitle("नया रिमाइंडर")
            .setMessage("समय चुनें। चुने हुए समय पर फोन पर नोटिफिकेशन आएगा।")
            .setView(titleField)
            .setPositiveButton("समय चुनें") { _, _ ->
                val reminderTitle = titleField.text.toString().trim().ifBlank { "TD X AI रिमाइंडर" }
                val now = Calendar.getInstance()
                TimePickerDialog(this, { _, hour, minute ->
                    val trigger = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                    }.timeInMillis
                    scheduleReminder(reminderTitle, trigger)
                }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
            }.setNegativeButton("रद्द", null).show()
    }

    private fun scheduleReminder(title: String, triggerAt: Long) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 102)
        }
        val code = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val intent = Intent(this, ReminderReceiver::class.java).putExtra("title", title)
        val pending = PendingIntent.getBroadcast(this, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alarm = getSystemService(ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        Toast.makeText(this, "रिमाइंडर सेव हो गया।", Toast.LENGTH_LONG).show()
    }

    private fun restoreChatHistory() {
        val history = loadChatHistory()
        if (history.length() == 0) {
            val greeting = if (apiKey().isBlank()) {
                "नमस्ते! मैं TD X AI हूँ। बात शुरू करने के लिए ऊपर ⋯ दबाकर API Key सेट करें।"
            } else {
                "नमस्ते! मैं TD X AI हूँ। बताओ, आज क्या बात करें?"
            }
            addMessage(greeting, false)
            return
        }
        for (i in 0 until history.length()) {
            val item = history.optJSONObject(i) ?: continue
            val role = item.optString("role")
            val parts = item.optJSONArray("parts") ?: continue
            val message = parts.optJSONObject(0)?.optString("text") ?: continue
            if (message.isNotBlank()) addMessage(message, role == "user")
        }
    }

    private fun loadChatHistory(): JSONArray {
        return try {
            JSONArray(prefs.getString("chat_history", "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun saveChatHistory(history: JSONArray) {
        // Keep the latest 20 messages to preserve useful context without growing storage forever.
        val trimmed = JSONArray()
        val start = (history.length() - 20).coerceAtLeast(0)
        for (i in start until history.length()) trimmed.put(history.getJSONObject(i))
        prefs.edit().putString("chat_history", trimmed.toString()).apply()
    }

    private fun confirmClearChat() {
        AlertDialog.Builder(this)
            .setTitle("बातचीत मिटाएँ?")
            .setMessage("इस फोन में सेव हुई TD X AI चैट हिस्ट्री हट जाएगी।")
            .setPositiveButton("मिटाएँ") { _, _ ->
                prefs.edit().remove("chat_history").apply()
                chatLayout.removeAllViews()
                addMessage("चैट हिस्ट्री साफ़ हो गई। अब नई बातचीत शुरू करें।", false)
                status.text = if (apiKey().isBlank()) "AI कनेक्शन सेट करें" else "नई बातचीत तैयार है"
            }
            .setNegativeButton("रहने दें", null)
            .show()
    }

    private fun addMessage(message: String, user: Boolean): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (user) Gravity.END else Gravity.START
            setPadding(2, 5, 2, 5)
        }
        val text = TextView(this).apply {
            this.text = message
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(14, 11, 14, 11)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (user) Color.rgb(48, 88, 145) else Color.rgb(38, 38, 38))
                cornerRadius = 20f
            }
        }
        val params = LinearLayout.LayoutParams(
            if (user) (resources.displayMetrics.widthPixels * 0.78f).toInt()
            else ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        row.addView(text, params)
        chatLayout.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        return text
    }

    private fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलिए...")
        }
        try {
            startActivityForResult(intent, 100)
        } catch (e: Exception) {
            Toast.makeText(this, "Voice input उपलब्ध नहीं है", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val result = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            input.setText(result?.firstOrNull() ?: "")
        } else if (requestCode == 101 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: byteArrayOf()
                val maxBytes = if (mime.startsWith("video/")) 7 * 1024 * 1024 else 10 * 1024 * 1024
                if (bytes.isEmpty() || bytes.size > maxBytes) {
                    Toast.makeText(this, "फाइल खाली है या बहुत बड़ी है। छोटी फाइल चुनें।", Toast.LENGTH_LONG).show()
                } else if (!(mime.startsWith("image/") || mime == "application/pdf" || mime == "text/plain" || mime == "video/mp4")) {
                    Toast.makeText(this, "अभी फोटो, PDF, TXT और MP4 फाइल समर्थित हैं।", Toast.LENGTH_LONG).show()
                } else {
                    selectedAttachment = Pair(bytes, mime)
                    addMessage("अटैचमेंट तैयार है (" + mime + ")। अब सवाल लिखकर Send दबाएँ।", false)
                }
            } catch (_: Exception) {
                Toast.makeText(this, "फाइल पढ़ी नहीं जा सकी।", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale("hi", "IN")
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread {
                        robotStatus.text = "🔊 बोल रहा हूँ..."
                        robotFace.text = "😮"
                        robotFace.animate().scaleX(1.12f).scaleY(1.12f).setDuration(180).start()
                    }
                }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        robotStatus.text = "आपसे बात करने के लिए तैयार हूँ"
                        robotFace.text = "🤖"
                        robotFace.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                    }
                }
                @Deprecated("Deprecated in Android")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        robotStatus.text = "आपसे बात करने के लिए तैयार हूँ"
                        robotFace.text = "🤖"
                        robotFace.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                    }
                }
            })
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
