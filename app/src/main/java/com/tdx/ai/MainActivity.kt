package com.tdx.ai

import android.app.Activity
import android.app.AlertDialog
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
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var chatLayout: LinearLayout
    private lateinit var input: EditText
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var requestInProgress = false
    private val prefs by lazy { getSharedPreferences("tdx_ai_settings", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(Color.rgb(15, 18, 30))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = ImageView(this).apply {
            setImageResource(com.tdx.ai.R.drawable.tdx_logo)
            contentDescription = "TD X AI logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val logoParams = LinearLayout.LayoutParams(44, 44)
        logoParams.setMargins(0, 0, 10, 0)
        header.addView(logo, logoParams)

        val title = TextView(this).apply {
            text = "TD X AI"
            textSize = 25f
            setTextColor(Color.WHITE)
            setPadding(4, 16, 4, 12)
        }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val settings = Button(this).apply {
            text = "API Key"
            setOnClickListener { showApiKeyDialog() }
        }
        header.addView(settings)
        header.addView(Button(this).apply {
            text = "Clear"
            setOnClickListener { confirmClearChat() }
        })
        root.addView(header)

        status = TextView(this).apply {
            text = if (apiKey().isBlank()) "AI कनेक्शन सेट करें" else "AI कनेक्शन तैयार है"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(4, 0, 4, 12)
        }
        root.addView(status)

        scroll = ScrollView(this)
        chatLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(chatLayout)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        input = EditText(this).apply {
            hint = "अपना सवाल लिखें..."
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        bottom.addView(input, LinearLayout.LayoutParams(0, 55, 1f))
        bottom.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        })
        bottom.addView(Button(this).apply {
            text = "🎤"
            setOnClickListener { startVoice() }
        })
        root.addView(bottom)
        setContentView(root)

        addMessage("नमस्ते! मैं TD X AI हूँ। सवाल पूछने के लिए API Key सेट करें और फिर संदेश भेजें।", false)
    }

    private fun apiKey(): String = prefs.getString("gemini_api_key", "") ?: ""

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
        if (message.isEmpty()) return
        addMessage(message, true)
        input.text.clear()

        if (requestInProgress) {
            Toast.makeText(this, "पहले मौजूदा जवाब पूरा होने दें।", Toast.LENGTH_SHORT).show()
            return
        }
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
                val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$key")
                val connection = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val history = loadChatHistory()
                history.put(JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", message))))
                val body = JSONObject().put("contents", history)
                    .put("systemInstruction", JSONObject().put("parts",
                        JSONArray().put(JSONObject().put("text",
                            "You are TD X AI, a capable and honest personal AI assistant for Android. Reply in the user's language, especially simple Hindi or Hinglish when they use it. Remember the conversation context provided in this request. Help with explanations, study, coding, Android, YouTube, planning, and productivity. Never claim you performed actions on the phone, searched the web, created files, or changed accounts unless a tool actually did it. Ask permission before actions that affect the user's device or data. Be clear about limitations and never invent facts."))))
                    .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                connection.disconnect()

                val json = JSONObject(response)
                if (code !in 200..299) {
                    val messageText = json.optJSONObject("error")?.optString("message") ?: "API request असफल हुई (HTTP $code)"
                    runOnUiThread {
                        placeholder.text = "त्रुटि: $messageText"
                        requestInProgress = false
                        status.text = "कनेक्शन में समस्या"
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
                        status.text = "ऑनलाइन • बातचीत सेव है"
                        if (ttsReady) tts?.speak(finalAnswer, TextToSpeech.QUEUE_FLUSH, null, "tdx_reply")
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
        val text = TextView(this).apply {
            this.text = message
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(16, 12, 16, 12)
            setBackgroundColor(if (user) Color.rgb(35, 90, 170) else Color.rgb(45, 50, 65))
        }
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(0, 7, 0, 7)
        chatLayout.addView(text, params)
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
        }
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale("hi", "IN")
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
