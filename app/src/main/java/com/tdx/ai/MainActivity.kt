package com.tdx.ai

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.app.AlertDialog
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.net.Uri
import android.util.Base64
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.content.Intent
import android.widget.*
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.text.InputType
import android.content.Context
import android.speech.tts.TextToSpeech
import android.media.MediaPlayer
import java.io.File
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
    private lateinit var robotFace: RobotFaceView
    private var tts: TextToSpeech? = null
    private var remoteVoicePlayer: MediaPlayer? = null
    private var ttsReady = false
    private var requestInProgress = false
    private var voiceConversationActive = false
    private var pritiMode = false
    private var micButton: Button? = null
    private var callFaceView: RobotFaceView? = null
    private var pendingVoiceStart = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var recognitionRunning = false
    private val voiceHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var selectedAttachment: Pair<ByteArray, String>? = null
    private val prefs by lazy { getSharedPreferences("tdx_ai_settings", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(0, 0, 0)
        window.navigationBarColor = Color.rgb(0, 0, 0)
        window.decorView.systemUiVisibility = 0
        tts = TextToSpeech(this, this)
        pritiMode = prefs.getBoolean("priti_mode", false)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 8, 14, 8)
            setBackgroundColor(Color.BLACK)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 12)
        }
        val menu = neonButton("☰", 22f).apply {
            setOnClickListener {
                val items = arrayOf("नई चैट", "Backend URL", "Web Search", "YouTube", "Reminder", "Clear chat")
                AlertDialog.Builder(this@MainActivity).setItems(items) { _, which ->
                    when (which) {
                        0 -> confirmClearChat()
                        1 -> showBackendDialog()
                        2 -> openWebSearch()
                        3 -> openYouTubeSearch()
                        4 -> showReminderDialog()
                        5 -> confirmClearChat()
                    }
                }.show()
            }
        }
        header.addView(menu, LinearLayout.LayoutParams(46, 46))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(10, 0, 0, 0) }
        brand.addView(TextView(this).apply {
            text = "TDX ULTRON"; textSize = 21f; setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        brand.addView(TextView(this).apply {
            text = "THINK • CREATE • EXPLORE"; textSize = 9f
            setTextColor(Color.rgb(0, 230, 75))
        })
        header.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(neonButton(if (pritiMode) "♥ Priti ON" else "♥ Priti", 13f).apply {
            setOnClickListener {
                pritiMode = !pritiMode
                prefs.edit().putBoolean("priti_mode", pritiMode).apply()
                text = if (pritiMode) "♥ Priti ON" else "♥ Priti"
                robotStatus.text = if (pritiMode) "Priti से बात करने के लिए तैयार हूँ ❤️" else "ULTRON से बात करने के लिए तैयार हूँ"
                robotFace.setPritiMode(pritiMode)
                callFaceView?.setPritiMode(pritiMode)
                input.hint = if (pritiMode) "Priti से बात करें..." else "ULTRON को संदेश लिखें..."
                Toast.makeText(this@MainActivity, if (pritiMode) "Priti mode चालू ❤️" else "ULTRON mode चालू", Toast.LENGTH_SHORT).show()
            }
        })
        header.addView(neonButton("🔊 Voice", 12f).apply { setOnClickListener { showVoiceSettingsDialog() } })
        header.addView(neonButton("AI ⌄", 11f).apply { setOnClickListener { showBackendDialog() } })
        header.addView(neonButton("♛", 18f).apply {
            setOnClickListener { AlertDialog.Builder(this@MainActivity).setTitle("TDX ULTRON").setMessage("TDX ULTRON • तुम्हारा पर्सनल AI असिस्टेंट").setPositiveButton("ठीक है", null).show() }
        }, LinearLayout.LayoutParams(46, 46).apply { setMargins(6, 0, 0, 0) })
        root.addView(header)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(12, 18, 12, 18)
            background = rounded(Color.rgb(5, 18, 9), 28f, Color.rgb(0, 220, 65), 2)
        }
        robotFace = RobotFaceView(this).apply {
            layoutParams = LinearLayout.LayoutParams(190, 190)
            setPritiMode(pritiMode)
        }
        hero.addView(robotFace)
        robotStatus = TextView(this).apply {
            text = "आपसे बात करने के लिए तैयार हूँ"; textSize = 12f
            gravity = Gravity.CENTER; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 0)
        }
        hero.addView(robotStatus)
        val callActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 8)
        }
        callActions.addView(neonButton("♥ Priti Call", 14f).apply {
            setOnClickListener {
                setAssistantMode(true)
                showUltronCallDialog()
            }
        }, LinearLayout.LayoutParams(0, 56, 1f).apply { setMargins(3, 0, 5, 0) })
        callActions.addView(neonButton("◉ ULTRON Call", 14f).apply {
            setOnClickListener {
                setAssistantMode(false)
                showUltronCallDialog()
            }
        }, LinearLayout.LayoutParams(0, 56, 1f).apply { setMargins(5, 0, 3, 0) })
        hero.addView(callActions)
        hero.addView(TextView(this).apply {
            text = "Hi TDX User,"; textSize = 28f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setTypeface(null, android.graphics.Typeface.BOLD)
        })
        hero.addView(TextView(this).apply {
            text = "Let's get into it  🚀"; textSize = 21f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(0, 235, 75)); setPadding(0, 2, 0, 4)
        })
        hero.addView(TextView(this).apply {
            text = "Your AI Assistant • Always Here for You"; textSize = 12f
            gravity = Gravity.CENTER; setTextColor(Color.LTGRAY)
        })
        // Welcome panel moved out of the main chat view to keep the conversation above the fold.

        val suggestions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 10)
            background = rounded(Color.rgb(10, 18, 14), 22f, Color.rgb(0, 130, 45), 1)
        }
        suggestions.addView(TextView(this).apply {
            text = "★  Try these ideas"; textSize = 16f; setTextColor(Color.rgb(0, 240, 75))
            setTypeface(null, android.graphics.Typeface.BOLD); setPadding(4, 0, 0, 8)
        })
        val rowOne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowOne.addView(suggestionButton("💡  Designing my\nTDX logo", "Design a premium TDX AI logo"), LinearLayout.LayoutParams(0, 72, 1f).apply { setMargins(0, 0, 5, 0) })
        rowOne.addView(suggestionButton("🔎  Predict my\nnext 5 searches", "Predict my next 5 searches"), LinearLayout.LayoutParams(0, 72, 1f).apply { setMargins(5, 0, 0, 0) })
        suggestions.addView(rowOne)
        val rowTwo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 8, 0, 0) }
        rowTwo.addView(suggestionButton("🎬  Titles and tags\nfor my edits", "Create titles and tags for my edits"), LinearLayout.LayoutParams(0, 72, 1f).apply { setMargins(0, 0, 5, 0) })
        rowTwo.addView(suggestionButton("✨  More ideas", "Give me creative ideas"), LinearLayout.LayoutParams(0, 72, 1f).apply { setMargins(5, 0, 0, 0) })
        suggestions.addView(rowTwo)
        // Suggestions are omitted from the main chat view so controls remain large and separate.

        val chatTask = neonButton("●  Chat Task     ›", 17f).apply {
            setOnClickListener { input.setText("Help me plan and complete a task: "); input.setSelection(input.text.length) }
        }
        // Chat task shortcut is available through the menu; keep the main chat area clear.

        status = TextView(this).apply {
            text = if (backendUrl().isBlank()) "●  Backend URL सेट करें" else "●  AI कनेक्शन तैयार"
            textSize = 11f; gravity = Gravity.CENTER; setTextColor(Color.LTGRAY); setPadding(2, 0, 2, 6)
        }
        root.addView(status)

        // Keep the conversation directly below the header so it is visible immediately.
        scroll = ScrollView(this).apply { isFillViewport = false; clipToPadding = false; setPadding(0, 4, 0, 8) }
        chatLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(2, 8, 2, 8) }
        scroll.addView(chatLayout)
        hero.setPadding(8, 8, 8, 8)
        robotFace.layoutParams = LinearLayout.LayoutParams(150, 150)
        chatLayout.addView(hero, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 4, 0, 12) })
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(8, 8, 8, 8)
            background = rounded(Color.rgb(18, 20, 20), 24f, Color.rgb(85, 95, 95), 1)
        }
        input = EditText(this).apply {
            hint = "ULTRON को संदेश लिखें..."; setHintTextColor(Color.LTGRAY); setTextColor(Color.WHITE); textSize = 18f
            setPadding(14, 10, 14, 10); minHeight = 58; maxLines = 4; background = rounded(Color.rgb(8, 12, 10), 16f, Color.rgb(0, 145, 50), 1)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        composer.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 8) })
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 2, 0, 2) }
        actionRow.addView(neonButton("＋  फ़ाइल", 16f).apply { setOnClickListener { pickAttachment() } }, LinearLayout.LayoutParams(0, 58, 1f).apply { setMargins(2, 0, 5, 0) })
        actionRow.addView(neonButton("➤  भेजें", 17f).apply { setOnClickListener { sendMessage() } }, LinearLayout.LayoutParams(0, 58, 1f).apply { setMargins(5, 0, 2, 0) })
        composer.addView(actionRow)
        root.addView(composer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 6, 0, 4) })

        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 5, 0, 0) }
        footer.addView(navButton("⌂", "Home", true), LinearLayout.LayoutParams(0, 62, 1f))
        footer.addView(navButton("◷", "History", false).apply { setOnClickListener { scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) } } }, LinearLayout.LayoutParams(0, 62, 1f))
        footer.addView(navButton("▧", "Images", false).apply { setOnClickListener { input.setText("Create an image: "); input.setSelection(input.text.length) } }, LinearLayout.LayoutParams(0, 62, 1f))
        footer.addView(navButton("⚙", "Settings", false).apply { setOnClickListener { showBackendDialog() } }, LinearLayout.LayoutParams(0, 62, 1f))
        root.addView(footer)
        setContentView(root)
        restoreChatHistory()
        // Keep the ULTRON face visible on launch instead of leaving the scroll at the last chat bubble.
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun rounded(fill: Int, radius: Float, stroke: Int, width: Int): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            setColor(fill); cornerRadius = radius; setStroke(width, stroke)
        }
    }

    private fun neonButton(label: String, size: Float): Button {
        return Button(this).apply {
            text = label; textSize = size; isAllCaps = false; setTextColor(Color.rgb(0, 240, 75))
            background = rounded(Color.rgb(12, 18, 14), 24f, Color.rgb(0, 190, 55), 1)
            minWidth = 0; minimumWidth = 0; setPadding(8, 2, 8, 2)
        }
    }

    private fun suggestionButton(label: String, prompt: String): Button {
        return Button(this).apply {
            text = label; textSize = 13f; isAllCaps = false; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            background = rounded(Color.rgb(23, 27, 26), 18f, Color.rgb(0, 145, 50), 1)
            setPadding(12, 6, 8, 6); minWidth = 0; minimumWidth = 0
            setOnClickListener { input.setText(prompt); input.setSelection(input.text.length) }
        }
    }

    private fun navButton(symbol: String, label: String, selected: Boolean): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(TextView(this@MainActivity).apply {
                text = symbol; textSize = 27f; gravity = Gravity.CENTER
                setTextColor(if (selected) Color.rgb(0, 240, 75) else Color.LTGRAY)
            })
            addView(TextView(this@MainActivity).apply {
                text = label; textSize = 12f; gravity = Gravity.CENTER
                setTextColor(if (selected) Color.rgb(0, 240, 75) else Color.LTGRAY)
            })
        }
    }

    private fun backendUrl(): String = prefs.getString("openai_backend_url", "https://td-x-ai-openai.tdxg8411.workers.dev") ?: "https://td-x-ai-openai.tdxg8411.workers.dev"

    private fun showBackendDialog() {
        val field = EditText(this).apply {
            hint = "https://your-worker.workers.dev"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(backendUrl())
        }
        AlertDialog.Builder(this).setTitle("OpenAI Backend URL")
            .setMessage("OpenAI API Key सुरक्षित Backend में रहेगी, फोन या APK में नहीं।")
            .setView(field)
            .setPositiveButton("Save") { _, _ ->
                val value = field.text.toString().trim().trimEnd('/')
                prefs.edit().putString("openai_backend_url", value).apply()
                status.text = if (value.isBlank()) "Backend URL सेट नहीं है" else "Backend URL सेव हो गया"
                Toast.makeText(this, "सेटिंग सेव हो गई", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun sendMessage() {
        val message = input.text.toString().trim()
        if (message.isEmpty() && selectedAttachment == null) return
        if (handlePhoneCallCommand(message)) return
        if (requestInProgress) {
            Toast.makeText(this, "पहले मौजूदा जवाब पूरा होने दें।", Toast.LENGTH_SHORT).show()
            return
        }
        val attachment = selectedAttachment
        val displayMessage = if (attachment == null) message else (message.ifBlank { "इस अटैचमेंट को समझाइए।" } + " [फाइल जोड़ी गई]")
        addMessage(displayMessage, true)
        input.text.clear()
        selectedAttachment = null
        val backend = backendUrl()
        if (backend.isBlank()) {
            addMessage("पहले ⋯ दबाकर OpenAI Backend URL सेट करें।", false)
            return
        }

        requestInProgress = true
        robotStatus.text = if (pritiMode) "Priti सोच रही है..." else "ULTRON सोच रहा है..."
        robotFace.setMode("thinking")
        status.text = "TDX AI जवाब तैयार कर रहा है..."
        val placeholder = addMessage("जवाब आ रहा है...", false)
        thread {
            try {
                val endpoint = URL(backend + "/chat")
                val connection = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val history = loadChatHistory()
                history.put(JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", displayMessage))))
                saveChatHistory(history)
                val messages = JSONArray()
                messages.put(JSONObject().put("role", "system").put("content",
                    "You are TDX ULTRON, the intelligent voice-first assistant inside the TDX AI Android app. Use a confident, calm, futuristic, helpful personality inspired by a cinematic AI robot, but remain friendly and safe. Understand the user's goal, reason carefully, plan multi-step tasks, and give complete practical answers. Reply in the language the user uses: natural Roman Hindi/Hinglish for Roman Hindi, and Hindi for Devanagari. Keep instructions beginner-friendly and numbered. Use conversation history to resolve follow-ups without asking users to repeat details. You may suggest and prepare actions, but never claim to control the phone, access accounts, browse live websites, deploy software, or complete actions unless the app actually performed and verified them. Never execute destructive, financial, security-sensitive, or external actions without clear user approval. Do not invent facts, links, API keys, or results. Explain when a capability requires a permission, connected service, or additional implementation. For coding tasks, provide safe working solutions and clear setup steps. Be concise when the user asks for a simple answer. Always answer in clean plain text without Markdown syntax, asterisks, star symbols, decorative bullets, or headings that use special symbols. Never say the word star to describe formatting. Do not include asterisks in any response."))
                if (pritiMode) {
                    messages.put(JSONObject().put("role", "system").put("content",
                        "For this conversation, speak as Priti, a warm, natural Hindi-speaking adult female AI companion inside TDX AI. Keep a sweet, playful, caring and affectionate tone; use gentle romance only when the user welcomes it. Speak naturally in the user's Hindi or Roman Hinglish style, with short spoken-friendly sentences. Be attentive to the current conversation and use its history. Be honest that you are an AI, not a human. Respect boundaries and never claim to perform actions the app has not completed. Reply in plain text."))
                }
                for (i in 0 until history.length()) {
                    val item = history.optJSONObject(i) ?: continue
                    val parts = item.optJSONArray("parts") ?: continue
                    val textContent = parts.optJSONObject(0)?.optString("text") ?: continue
                    val role = if (item.optString("role") == "model") "assistant" else "user"
                    if (textContent.isNotBlank()) {
                        if (i == history.length() - 1 && role == "user" && attachment != null && attachment.second.startsWith("image/")) {
                            val encoded = Base64.encodeToString(attachment.first, Base64.NO_WRAP)
                            val dataUrl = "data:" + attachment.second + ";base64," + encoded
                            val contentParts = JSONArray()
                                .put(JSONObject().put("type", "text").put("text", textContent))
                                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", dataUrl).put("detail", "auto")))
                            messages.put(JSONObject().put("role", role).put("content", contentParts))
                        } else if (i == history.length() - 1 && role == "user" && attachment != null && attachment.second == "text/plain") {
                            val fileText = String(attachment.first, Charsets.UTF_8).take(20000)
                            messages.put(JSONObject().put("role", role).put("content", textContent + "\n\nAttached text file:\n" + fileText))
                        } else {
                            messages.put(JSONObject().put("role", role).put("content", textContent))
                        }
                    }
                }
                val body = JSONObject().put("messages", messages)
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
                        val busyError = messageText.contains("high demand", ignoreCase = true) ||
                            messageText.contains("overloaded", ignoreCase = true) ||
                            messageText.contains("temporarily", ignoreCase = true)
                        val friendlyError = when {
                            quotaError -> "OpenAI usage ya billing limit aa gayi hai. OpenAI API usage aur billing check karo."
                            busyError -> "AI server abhi busy hai. 20–30 second baad dobara message bhejo. Tumhara internet theek ho sakta hai; yeh server ki temporary busy problem hai."
                            else -> "Maaf karna, abhi AI se connection nahi ho paaya. Error: $messageText"
                        }
                        placeholder.text = friendlyError
                        requestInProgress = false
                        status.text = if (quotaError) "OpenAI usage limit • quota जाँचें" else "कनेक्शन में समस्या"
                        robotStatus.text = "Tumhara message mila hai"
                        if (ttsReady) {
                            robotStatus.text = "🔊 Baat kar raha hoon..."
                            tts?.speak(friendlyError, TextToSpeech.QUEUE_FLUSH, null, "tdx_error")
                        }
                    }
                } else {
                    val answer = json.optJSONArray("choices")?.optJSONObject(0)
                        ?.optJSONObject("message")?.optString("content") ?: ""
                    val finalAnswer = answer.ifBlank { "माफ़ कीजिए, जवाब नहीं मिला।" }.replace("*", "").replace("`", "")
                    history.put(JSONObject()
                        .put("role", "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", finalAnswer))))
                    saveChatHistory(history)
                    runOnUiThread {
                        placeholder.text = finalAnswer
                        robotStatus.text = if (pritiMode) "Priti जवाब दे रही है..." else "ULTRON जवाब दे रहा है..."
                        robotFace.setMode("speaking")
                        requestInProgress = false
                        status.text = "ऑनलाइन • " + "OpenAI" + " • बातचीत सेव है"
                        if (ttsReady) {
                            robotStatus.text = if (pritiMode) "🔊 Priti बोल रही है..." else "🔊 बोल रहा हूँ..."
                            applyCurrentVoiceStyle()
                            speakAssistant(finalAnswer, "tdx_reply")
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
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png", "image/webp", "image/gif", "text/plain"))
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
                val reminderTitle = titleField.text.toString().trim().ifBlank { "TDX AI रिमाइंडर" }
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
            val greeting = if (backendUrl().isBlank()) {
                "नमस्ते। मैं TDX ULTRON हूँ। पहले Backend URL सेट करो, फिर बातचीत शुरू करते हैं।"
            } else {
                "नमस्ते। मैं ULTRON हूँ। तुम्हारा अगला आदेश क्या है?"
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
        // Keep the latest 40 messages to preserve more conversation context without unbounded storage.
        val trimmed = JSONArray()
        val start = (history.length() - 40).coerceAtLeast(0)
        for (i in start until history.length()) trimmed.put(history.getJSONObject(i))
        prefs.edit().putString("chat_history", trimmed.toString()).apply()
    }

    private fun confirmClearChat() {
        AlertDialog.Builder(this)
            .setTitle("बातचीत मिटाएँ?")
            .setMessage("इस फोन में सेव हुई TDX AI चैट हिस्ट्री हट जाएगी।")
            .setPositiveButton("मिटाएँ") { _, _ ->
                prefs.edit().remove("chat_history").apply()
                chatLayout.removeAllViews()
                addMessage("चैट हिस्ट्री साफ़ हो गई। अब नई बातचीत शुरू करें।", false)
                status.text = if (backendUrl().isBlank()) "AI कनेक्शन सेट करें" else "नई बातचीत तैयार है"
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

    private fun showUltronCallDialog() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 22, 24, 18)
            setBackgroundColor(Color.rgb(8, 12, 10))
        }
        callFaceView = RobotFaceView(this).apply {
            layoutParams = LinearLayout.LayoutParams(190, 190)
            setPritiMode(pritiMode)
        }
        panel.addView(callFaceView)
        val callState = TextView(this).apply {
            text = if (pritiMode) "Priti Voice Call ❤️" else "ULTRON Voice Call"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 18)
        }
        panel.addView(callState)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val start = neonButton("🎤  कॉल शुरू", 15f)
        val end = neonButton("■  कॉल बंद", 15f)
        controls.addView(start, LinearLayout.LayoutParams(0, 58, 1f).apply { setMargins(4, 0, 4, 0) })
        controls.addView(end, LinearLayout.LayoutParams(0, 58, 1f).apply { setMargins(4, 0, 4, 0) })
        panel.addView(controls)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (pritiMode) "Priti Voice Call ❤️" else "TDX ULTRON Voice Call")
            .setView(panel)
            .setNegativeButton("बंद करें", null)
            .create()
        start.setOnClickListener {
            voiceConversationActive = true
                        callState.text = if (pritiMode) "Priti सुन रही है... बोलिए ❤️" else "ULTRON सुन रहा है... बोलिए"
            startVoice()
        }
        end.setOnClickListener {
            voiceConversationActive = false
            pendingVoiceStart = false
            stopContinuousListening()
            tts?.stop()
            robotFace.setTalking(false)
            callFaceView?.setTalking(false)
            robotFace.setMode("idle")
            callFaceView?.setMode("idle")
            robotStatus.text = "Voice Call बंद है"
                        callState.text = "कॉल समाप्त हो गई"
        }
        dialog.setOnDismissListener {
            voiceConversationActive = false
            pendingVoiceStart = false
            tts?.stop()
            robotFace.setTalking(false)
            callFaceView?.setTalking(false)
            robotFace.setMode("idle")
            callFaceView?.setMode("idle")
            micButton?.text = "🎤  बोलें"
            robotStatus.text = "आपसे बात करने के लिए तैयार हूँ"
        }
        dialog.show()
    }

    private fun handlePhoneCallCommand(message: String): Boolean {
        val command = message.trim().lowercase()
        val asksForUltronVoiceCall = command in setOf("call me", "ultron call", "voice call", "ultron se call", "ultron ko call") ||
            command.contains("ultron voice call") || command.contains("मुझसे बात करो") ||
            command.contains("मेरे साथ बात करो") || command.contains("अल्ट्रॉन को कॉल")
        if (asksForUltronVoiceCall) {
            showUltronCallDialog()
            input.text.clear()
            return true
        }
        val asksToCall = command.contains("कॉल लगाओ") || command.contains("कॉल करो") ||
            command.contains("फोन लगाओ") || command.contains("डायल करो") ||
            command.contains("call karo") || command.contains("call laga") ||
            command.contains("dial") || command.startsWith("call ") || command.startsWith("phone ") ||
            command.contains("number milao")
        if (!asksToCall) return false
        val digits = Regex("\\+?[0-9][0-9 -]{5,}").find(message)?.value?.replace(" ", "")?.replace("-", "")
        if (digits.isNullOrBlank()) {
            addMessage("किसी व्यक्ति को कॉल करने के लिए उसका फोन नंबर लिखें या बोलें। मैं नंबर डायलर में खोल दूँगा।", false)
            input.text.clear()
            return true
        }
        AlertDialog.Builder(this)
            .setTitle("फोन कॉल की पुष्टि")
            .setMessage("क्या इस नंबर पर कॉल करने के लिए फोन डायलर खोल दूँ?\\n$digits")
            .setPositiveButton("डायलर खोलें") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(digits))))
                } catch (_: Exception) {
                    Toast.makeText(this, "फोन डायलर उपलब्ध नहीं है।", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("रद्द", null)
            .show()
        addMessage("कॉल का अनुरोध मिला। पुष्टि के बाद फोन डायलर खुलेगा; कॉल तुम वहाँ से शुरू करोगे।", false)
        input.text.clear()
        return true
    }

    private fun startVoice() {
        if (!voiceConversationActive || isFinishing || requestInProgress || (tts?.isSpeaking == true)) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingVoiceStart = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 200)
            callFaceView?.setMode("idle")
            robotStatus.text = "माइक्रोफोन की अनुमति चाहिए"
            return
        }
        pendingVoiceStart = false
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) { robotStatus.text = "फोन में Speech Recognition सेवा उपलब्ध नहीं है"; return }
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            recognitionRunning = true
                            robotStatus.text = if (pritiMode) "Priti सुन रही है... सीधे बोलिए ❤️" else "ULTRON सुन रहा है... सीधे बोलिए"
                            robotFace.setMode("listening")
                            callFaceView?.setMode("listening")
                        }
                        override fun onBeginningOfSpeech() { robotStatus.text = "सुन रहा हूँ..." }
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() { robotStatus.text = "आपकी बात समझ रहा हूँ..." }
                        override fun onError(error: Int) {
                            recognitionRunning = false
                            if (voiceConversationActive && !requestInProgress && tts?.isSpeaking != true) {
                                robotStatus.text = "आवाज़ साफ़ नहीं मिली, फिर सुन रहा हूँ..."
                                voiceHandler.postDelayed({ startVoice() }, 650)
                            }
                        }
                        override fun onResults(results: Bundle?) {
                            recognitionRunning = false
                            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                            if (spoken.isNotBlank() && voiceConversationActive) {
                                input.setText(spoken)
                                robotStatus.text = "आपकी बात समझ रहा हूँ..."
                                robotFace.setMode("thinking")
                                callFaceView?.setMode("thinking")
                                sendMessage()
                            } else if (voiceConversationActive) voiceHandler.postDelayed({ startVoice() }, 400)
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }
            if (!recognitionRunning) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                }
                speechRecognizer?.startListening(intent)
            }
        } catch (e: Exception) {
            recognitionRunning = false
            robotStatus.text = "माइक्रोफोन/वॉइस सेवा उपलब्ध नहीं है"
            Toast.makeText(this, "Speech Recognition सेवा उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopContinuousListening() {
        recognitionRunning = false
        voiceHandler.removeCallbacksAndMessages(null)
        try { speechRecognizer?.cancel() } catch (_: Exception) {}
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 200 && pendingVoiceStart) {
            pendingVoiceStart = false
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED && voiceConversationActive) {
                startVoice()
            } else {
                voiceConversationActive = false
                callFaceView?.setMode("idle")
                robotStatus.text = "माइक्रोफोन की अनुमति नहीं मिली"
                Toast.makeText(this, "फोन की Settings में TDX AI के Microphone की अनुमति चालू करें।", Toast.LENGTH_LONG).show()
            }
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val result = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            input.setText(result?.firstOrNull() ?: "")
            robotStatus.text = "आपकी बात समझ रहा हूँ..."
            robotFace.setMode("thinking")
            if (!input.text.isNullOrBlank()) sendMessage()
            else robotStatus.text = "आपसे बात करने के लिए तैयार हूँ"
        } else if (requestCode == 101 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: byteArrayOf()
                val maxBytes = 10 * 1024 * 1024
                val supportedImage = mime == "image/jpeg" || mime == "image/png" || mime == "image/webp" || mime == "image/gif"
                if (bytes.isEmpty() || bytes.size > maxBytes) {
                    Toast.makeText(this, "फाइल खाली है या 10 MB से बड़ी है। छोटी फाइल चुनें।", Toast.LENGTH_LONG).show()
                } else if (!(supportedImage || mime == "text/plain")) {
                    Toast.makeText(this, "अभी JPG, PNG, WEBP, GIF फोटो और TXT फाइल समर्थित हैं।", Toast.LENGTH_LONG).show()
                } else {
                    selectedAttachment = Pair(bytes, mime)
                    addMessage("अटैचमेंट तैयार है (" + mime + ")। अब सवाल लिखकर Send दबाएँ।", false)
                }
            } catch (_: Exception) {
                Toast.makeText(this, "फाइल पढ़ी नहीं जा सकी।", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setAssistantMode(enabled: Boolean) {
        pritiMode = enabled
        prefs.edit().putBoolean("priti_mode", enabled).apply()
        robotFace.setPritiMode(enabled)
        callFaceView?.setPritiMode(enabled)
        robotStatus.text = if (enabled) "Priti से बात करने के लिए तैयार हूँ ❤️" else "ULTRON से बात करने के लिए तैयार हूँ"
        input.hint = if (enabled) "Priti से बात करें..." else "ULTRON को संदेश लिखें..."
        applyCurrentVoiceStyle()
    }


    private fun speakAssistant(text: String, utteranceId: String) {
        val voiceId = prefs.getString("priti_eleven_voice_id", "") ?: ""
        if (!pritiMode || voiceId.isBlank()) {
            applyCurrentVoiceStyle()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            return
        }
        thread {
            try {
                val connection = (URL(backendUrl().trimEnd('/') + "/voice").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use { output ->
                    output.write(JSONObject().put("text", text.take(1800)).put("voice_id", voiceId).toString().toByteArray(Charsets.UTF_8))
                }
                if (connection.responseCode != 200) {
                    val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("ElevenLabs: " + detail.take(250))
                }
                val audio = connection.inputStream.use { it.readBytes() }
                connection.disconnect()
                if (audio.isEmpty()) throw IllegalStateException("Empty voice audio")
                val audioFile = File(cacheDir, "priti_voice.mp3")
                audioFile.writeBytes(audio)
                runOnUiThread {
                    try {
                        remoteVoicePlayer?.release()
                        val player = MediaPlayer()
                        remoteVoicePlayer = player
                        player.setDataSource(audioFile.absolutePath)
                        player.setOnPreparedListener {
                            robotStatus.text = "🔊 Priti बोल रही है..."
                            robotFace.setMode("speaking")
                            robotFace.setTalking(true)
                            callFaceView?.setMode("speaking")
                            callFaceView?.setTalking(true)
                            it.start()
                        }
                        player.setOnCompletionListener {
                            robotFace.setTalking(false)
                            callFaceView?.setTalking(false)
                            robotFace.setMode(if (voiceConversationActive) "listening" else "idle")
                            callFaceView?.setMode(if (voiceConversationActive) "listening" else "idle")
                            robotStatus.text = if (voiceConversationActive) "अब आप बोलिए..." else "आपसे बात करने के लिए तैयार हूँ"
                            it.release()
                            if (remoteVoicePlayer === it) remoteVoicePlayer = null
                            if (voiceConversationActive && !isFinishing) {
                                robotStatus.postDelayed({ if (voiceConversationActive && !isFinishing && !requestInProgress) startVoice() }, 700)
                            }
                        }
                        player.setOnErrorListener { mp, _, _ ->
                            mp.release()
                            if (remoteVoicePlayer === mp) remoteVoicePlayer = null
                            applyCurrentVoiceStyle()
                            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                            true
                        }
                        player.prepareAsync()
                    } catch (_: Exception) {
                        applyCurrentVoiceStyle()
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    robotStatus.text = "Priti की ऑनलाइन आवाज़ उपलब्ध नहीं; फोन की आवाज़ इस्तेमाल हो रही है।"
                    applyCurrentVoiceStyle()
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                }
            }
        }
    }

    private fun loadElevenLabsVoices() {
        status.text = "ElevenLabs की आवाज़ें लोड हो रही हैं..."
        thread {
            try {
                val connection = (URL(backendUrl().trimEnd('/') + "/voices").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val array = JSONObject(response).optJSONArray("voices") ?: JSONArray()
                data class VoiceEntry(
                    val id: String,
                    val name: String,
                    val gender: String,
                    val isHindi: Boolean
                )
                val entries = (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val id = item.optString("voice_id")
                    if (id.isBlank()) return@mapNotNull null
                    val name = item.optString("name", "Voice")
                    val labels = item.optJSONObject("labels") ?: JSONObject()
                    val gender = labels.optString("gender", "")
                    val labelLanguage = labels.optString("language", "")
                    val verified = item.optJSONArray("verified_languages") ?: JSONArray()
                    val verifiedHindi = (0 until verified.length()).any { n ->
                        val lang = verified.optJSONObject(n)?.optString("language", "") ?: ""
                        lang.equals("hi", true) || lang.startsWith("hi-", true) || lang.contains("hindi", true)
                    }
                    val isHindi = labelLanguage.equals("hi", true) ||
                        labelLanguage.contains("hindi", true) || labelLanguage.startsWith("hi-", true) || verifiedHindi
                    VoiceEntry(id, name, gender, isHindi)
                }.sortedWith(
                    compareByDescending<VoiceEntry> { it.gender.equals("female", true) && it.isHindi }
                        .thenByDescending { it.isHindi }
                        .thenByDescending { it.gender.equals("female", true) }
                        .thenBy { it.name }
                )
                runOnUiThread {
                    status.text = "ElevenLabs • " + entries.size + " आवाज़ें मिलीं"
                    if (entries.isEmpty()) {
                        AlertDialog.Builder(this).setTitle("ElevenLabs").setMessage("कोई आवाज़ उपलब्ध नहीं मिली। API कुंजी की टेक्स्ट टू स्पीच अनुमति जाँचें।").setPositiveButton("ठीक है", null).show()
                    } else {
                        val hindiFemale = entries.firstOrNull { it.gender.equals("female", true) && it.isHindi }
                        if (hindiFemale != null) {
                            prefs.edit().putString("priti_eleven_voice_id", hindiFemale.id).apply()
                            setAssistantMode(true)
                            Toast.makeText(this, hindiFemale.name + " — Priti की हिंदी महिला आवाज़ चुन ली गई", Toast.LENGTH_LONG).show()
                        }
                        val names = entries.map { entry ->
                            entry.name + (if (entry.gender.isNotBlank()) " • " + entry.gender else "") +
                                (if (entry.isHindi) " • हिंदी" else "")
                        }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("Priti की आवाज़ें")
                            .setMessage(
                                if (hindiFemale != null)
                                    "Priti के लिए हिंदी महिला आवाज़ अपने-आप चुन ली गई है। चाहो तो नीचे से दूसरी आवाज़ चुन सकते हो।"
                                else
                                    "इस सूची में हिंदी के लिए प्रमाणित महिला आवाज़ नहीं मिली। अंग्रेज़ी आवाज़ अपने-आप नहीं चुनी गई है।"
                            )
                            .setItems(names) { _, which ->
                                prefs.edit().putString("priti_eleven_voice_id", entries[which].id).apply()
                                setAssistantMode(true)
                                Toast.makeText(this, entries[which].name + " Priti की आवाज़ चुनी गई", Toast.LENGTH_LONG).show()
                            }
                            .setNegativeButton("बंद करें", null)
                            .show()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    status.text = "ElevenLabs की आवाज़ें नहीं खुलीं"
                    AlertDialog.Builder(this).setTitle("ElevenLabs त्रुटि").setMessage("आवाज़ें लोड नहीं हो पाईं। Cloudflare में ELEVENLABS_API_KEY और टेक्स्ट टू स्पीच अनुमति जाँचें।").setPositiveButton("ठीक है", null).show()
                }
            }
        }
    }

    private fun showVoiceSettingsDialog() {
        val engine = tts
        if (!ttsReady || engine == null) {
            AlertDialog.Builder(this).setTitle("Voice सेटिंग").setMessage("आवाज़ इंजन अभी तैयार नहीं है। कुछ सेकंड बाद फिर खोलें।").setPositiveButton("ठीक है", null).show()
            return
        }
        val voices = (engine.voices ?: emptySet()).sortedWith(compareBy({ it.locale.language != "hi" }, { !it.name.contains("female", true) && !it.name.contains("woman", true) }, { it.name }))
        if (voices.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Voice सेटिंग").setMessage("इस फोन के TTS में अलग-अलग आवाज़ें उपलब्ध नहीं हैं। Android Settings > Text-to-speech output में आवाज़ें डाउनलोड करें।").setPositiveButton("ठीक है", null).show()
            return
        }
        val labels = voices.map { voice ->
            voice.name + " — " + voice.locale.displayName + if (voice.isNetworkConnectionRequired) " (online)" else " (offline)"
        }.toTypedArray()
        val selectedName = prefs.getString("priti_voice_name", "") ?: ""
        val checked = voices.indexOfFirst { it.name == selectedName }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Priti की आवाज़ चुनें")
            .setMessage("Female नाम वाली आवाज़ पहले दिखाई जाती हैं। फोन में उपलब्ध आवाज़ों में से चुनें; हर TTS इंजन में महिला आवाज़ होना निश्चित नहीं है।")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.edit().putString("priti_voice_name", voices[which].name).apply()
                applyCurrentVoiceStyle()
                Toast.makeText(this, "Priti की आवाज़ चुनी गई", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNeutralButton("ElevenLabs की प्राकृतिक आवाज़ें चुनें") { _, _ -> loadElevenLabsVoices() }
            .setNegativeButton("बंद करें", null)
            .show()
    }

    private fun applyCurrentVoiceStyle() {
        val engine = tts ?: return
        val voices = engine.voices ?: emptySet()
        if (pritiMode) {
            val savedName = prefs.getString("priti_voice_name", "") ?: ""
            val saved = voices.firstOrNull { it.name == savedName }
            val hindiFemale = voices.firstOrNull { it.locale.language == "hi" &&
                (it.name.contains("female", true) || it.name.contains("woman", true) || it.name.contains("fem", true)) }
            val anyFemale = voices.firstOrNull { it.name.contains("female", true) ||
                it.name.contains("woman", true) || it.name.contains("fem", true) }
            val selected = saved ?: hindiFemale ?: anyFemale
            if (selected != null) {
                engine.voice = selected
                engine.setPitch(1.0f)
            } else {
                engine.language = Locale("hi", "IN")
                engine.setPitch(1.12f)
            }
            engine.setSpeechRate(0.92f)
        } else {
            val hindi = voices.firstOrNull { it.locale.language == "hi" }
            if (hindi != null) engine.voice = hindi else engine.language = Locale("hi", "IN")
            engine.setSpeechRate(0.86f)
            engine.setPitch(0.68f)
        }
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale("hi", "IN")
            applyCurrentVoiceStyle()
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread {
                        robotStatus.text = "ULTRON बोल रहा है..."
                        robotFace.setMode("speaking")
                        robotFace.setTalking(true)
                        callFaceView?.setMode("speaking")
                        callFaceView?.setTalking(true)
                    }
                }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        robotStatus.text = if (voiceConversationActive) "अब आप बोलिए..." else "आपसे बात करने के लिए तैयार हूँ"
                        robotFace.setTalking(false)
                        callFaceView?.setTalking(false)
                        robotFace.setMode(if (voiceConversationActive) "listening" else "idle")
                        callFaceView?.setMode(if (voiceConversationActive) "listening" else "idle")
                        if (voiceConversationActive && !isFinishing) {
                            robotStatus.postDelayed({ if (voiceConversationActive && !isFinishing && !requestInProgress) startVoice() }, 700)
                        }
                    }
                }
                @Deprecated("Deprecated in Android")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        robotStatus.text = "आपसे बात करने के लिए तैयार हूँ"
                        robotFace.setTalking(false)
                        callFaceView?.setTalking(false)
                        callFaceView?.setMode("idle")
                    }
                }
            })
        }
    }

    override fun onDestroy() {
        voiceConversationActive = false
        stopContinuousListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        remoteVoicePlayer?.release()
        remoteVoicePlayer = null
        tts?.shutdown()
        super.onDestroy()
    }
}


private class RobotFaceView(context: Context) : android.view.View(context) {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var mouthOpen = 3f
    private var mode = "idle"
    private var pritiMode = false
    private var animator: android.animation.ValueAnimator? = null
    fun setMode(value: String) { mode = value; invalidate() }
    fun setPritiMode(enabled: Boolean) { pritiMode = enabled; invalidate() }
    fun setTalking(talking: Boolean) {
        animator?.cancel()
        if (talking) {
            animator = android.animation.ValueAnimator.ofFloat(3f, 18f, 5f, 13f, 3f).apply {
                duration = 430
                repeatCount = android.animation.ValueAnimator.INFINITE
                addUpdateListener { mouthOpen = it.animatedValue as Float; invalidate() }
                start()
            }
        } else { mouthOpen = 3f; invalidate() }
    }
    private fun drawShape(canvas: android.graphics.Canvas, color: Int, style: android.graphics.Paint.Style, stroke: Float, points: FloatArray, close: Boolean = true) {
        val path = android.graphics.Path()
        if (points.size < 4) return
        path.moveTo(points[0], points[1])
        var i = 2
        while (i + 1 < points.size) { path.lineTo(points[i], points[i + 1]); i += 2 }
        if (close) path.close()
        p.shader = null; p.color = color; p.style = style; p.strokeWidth = stroke
        canvas.drawPath(path, p)
    }
    private fun drawPritiFace(canvas: android.graphics.Canvas, cx: Float, cy: Float) {
        // Stylized female companion avatar; mouth movement follows speech playback.
        p.shader = null
        p.style = android.graphics.Paint.Style.FILL
        p.color = android.graphics.Color.rgb(58, 25, 52)
        canvas.drawOval(cx - 91f, cy - 104f, cx + 91f, cy + 100f, p)
        p.color = android.graphics.Color.rgb(238, 190, 164)
        canvas.drawOval(cx - 67f, cy - 82f, cx + 67f, cy + 88f, p)
        p.color = android.graphics.Color.rgb(75, 31, 55)
        canvas.drawOval(cx - 76f, cy - 101f, cx + 76f, cy - 35f, p)
        canvas.drawOval(cx - 82f, cy - 55f, cx - 58f, cy + 52f, p)
        canvas.drawOval(cx + 58f, cy - 55f, cx + 82f, cy + 52f, p)
        p.color = android.graphics.Color.rgb(45, 30, 36)
        canvas.drawOval(cx - 43f, cy - 20f, cx - 22f, cy - 9f, p)
        canvas.drawOval(cx + 22f, cy - 20f, cx + 43f, cy - 9f, p)
        p.color = android.graphics.Color.rgb(125, 76, 67)
        p.strokeWidth = 3f
        canvas.drawLine(cx, cy - 4f, cx - 4f, cy + 24f, p)
        p.color = android.graphics.Color.rgb(190, 70, 105)
        val mh = if (mode == "speaking") mouthOpen else 4f
        canvas.drawRoundRect(cx - 18f, cy + 43f, cx + 18f, cy + 43f + mh, 8f, 8f, p)
        p.color = android.graphics.Color.rgb(224, 170, 188)
        canvas.drawCircle(cx - 52f, cy + 32f, 10f, p)
        canvas.drawCircle(cx + 52f, cy + 32f, 10f, p)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        val scale = side / 220f
        val cx = width / 2f; val cy = height / 2f
        canvas.save(); canvas.scale(scale, scale, cx, cy)
        if (pritiMode) {
            drawPritiFace(canvas, cx, cy)
            canvas.restore()
            return
        }
        p.shader = android.graphics.LinearGradient(cx-90f,cy-90f,cx+90f,cy+100f,intArrayOf(android.graphics.Color.rgb(235,235,232),android.graphics.Color.rgb(90,100,105),android.graphics.Color.rgb(25,30,35),android.graphics.Color.rgb(175,180,180)),null,android.graphics.Shader.TileMode.CLAMP)
        p.style = android.graphics.Paint.Style.FILL
        val head = android.graphics.Path().apply { moveTo(cx,cy-101f); lineTo(cx+65f,cy-79f); lineTo(cx+91f,cy-25f); lineTo(cx+76f,cy+55f); lineTo(cx+43f,cy+91f); lineTo(cx,cy+105f); lineTo(cx-43f,cy+91f); lineTo(cx-76f,cy+55f); lineTo(cx-91f,cy-25f); lineTo(cx-65f,cy-79f); close() }
        canvas.drawPath(head,p)
        p.shader = null; p.color = android.graphics.Color.rgb(28,34,39); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 4f; canvas.drawPath(head,p)
        drawShape(canvas,android.graphics.Color.rgb(65,72,78),android.graphics.Paint.Style.FILL,0f,floatArrayOf(cx-57f,cy-70f,cx-18f,cy-86f,cx-31f,cy-43f,cx-72f,cy-17f))
        drawShape(canvas,android.graphics.Color.rgb(65,72,78),android.graphics.Paint.Style.FILL,0f,floatArrayOf(cx+57f,cy-70f,cx+18f,cy-86f,cx+31f,cy-43f,cx+72f,cy-17f))
        drawShape(canvas,android.graphics.Color.rgb(125,132,135),android.graphics.Paint.Style.STROKE,3f,floatArrayOf(cx,cy-96f,cx-12f,cy-53f,cx,cy-30f,cx+12f,cy-53f))
        drawShape(canvas,android.graphics.Color.rgb(18,20,23),android.graphics.Paint.Style.FILL,0f,floatArrayOf(cx-73f,cy-34f,cx-18f,cy-25f,cx-37f,cy-5f,cx-72f,cy-13f))
        drawShape(canvas,android.graphics.Color.rgb(18,20,23),android.graphics.Paint.Style.FILL,0f,floatArrayOf(cx+73f,cy-34f,cx+18f,cy-25f,cx+37f,cy-5f,cx+72f,cy-13f))
        val eye = if (mode == "listening") android.graphics.Color.rgb(0,235,255) else android.graphics.Color.rgb(255,25,18)
        p.color = eye; p.style = android.graphics.Paint.Style.FILL; p.setShadowLayer(15f,0f,0f,eye)
        canvas.drawOval(cx-65f,cy-28f,cx-30f,cy-17f,p); canvas.drawOval(cx+30f,cy-28f,cx+65f,cy-17f,p); p.clearShadowLayer()
        drawShape(canvas,android.graphics.Color.rgb(42,48,52),android.graphics.Paint.Style.FILL,0f,floatArrayOf(cx-17f,cy-27f,cx+17f,cy-27f,cx+10f,cy+25f,cx,cy+34f,cx-10f,cy+25f))
        drawShape(canvas,android.graphics.Color.rgb(18,23,27),android.graphics.Paint.Style.FILL,0f,floatArrayOf(cx-48f,cy+37f,cx-23f,cy+25f,cx+23f,cy+25f,cx+48f,cy+37f,cx+36f,cy+82f,cx,cy+94f,cx-36f,cy+82f))
        p.color = android.graphics.Color.BLACK; p.style = android.graphics.Paint.Style.FILL
        val mh = if (mode == "speaking") mouthOpen else 4f
        val mouth = android.graphics.RectF(cx-28f,cy+45f,cx+28f,cy+45f+mh)
        canvas.drawRoundRect(mouth,5f,5f,p)
        p.color = android.graphics.Color.rgb(190,195,195); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 2f; canvas.drawRoundRect(mouth,5f,5f,p)
        p.color = android.graphics.Color.rgb(170,175,180); canvas.drawLine(cx-20f,cy+37f,cx+20f,cy+37f,p); canvas.drawLine(cx-30f,cy+78f,cx+30f,cy+78f,p)
        canvas.restore()
    }
}
