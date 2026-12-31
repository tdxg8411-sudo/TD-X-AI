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
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.widget.*
import android.graphics.Color
import android.view.Gravity
import android.view.View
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
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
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
    private var liveVoiceEnabled = false
    private var webSearchNext = false
    private var wakeWordEnabled = false
    private var wakeRecognizer: SpeechRecognizer? = null
    private var wakeListening = false
    private var activityResumed = false
    private var selectedAttachment: Pair<ByteArray, String>? = null
    private val prefs by lazy { getSharedPreferences("tdx_ai_settings", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (prefs.getString("ai_provider", null) == "openai") {
            prefs.edit().putString("ai_provider", "gemini").apply()
        }
        window.statusBarColor = Color.rgb(0, 0, 0)
        window.navigationBarColor = Color.rgb(0, 0, 0)
        window.decorView.systemUiVisibility = 0
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        tts = TextToSpeech(this, this)
        liveVoiceEnabled = prefs.getBoolean("live_voice_enabled", false)
        wakeWordEnabled = prefs.getBoolean("wake_word_enabled", false)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(6, 2, 6, 2)
            setBackgroundColor(Color.BLACK)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 3, 0, 6)
        }
        val menu = neonButton("☰", 22f).apply {
            setOnClickListener {
                val items = arrayOf("नई चैट", "AI Assistants", "Live Voice Chat: " + if (liveVoiceEnabled) "ON" else "OFF", "AI Memory", "Backend URL", "AI Provider", "AI App Builder", "Video Creator", "Web Search", "YouTube", "Reminder", "Clear chat", "Voice Settings", "App Lock (PIN)", "Hey TDX Wake Word: " + if (wakeWordEnabled) "ON" else "OFF")
                AlertDialog.Builder(this@MainActivity).setItems(items) { _, which ->
                    when (which) {
                        0 -> confirmClearChat()
                        1 -> showAssistantDialog()
                        2 -> {
                            liveVoiceEnabled = !liveVoiceEnabled
                            prefs.edit().putBoolean("live_voice_enabled", liveVoiceEnabled).apply()
                            Toast.makeText(this@MainActivity, if (liveVoiceEnabled) "Live Voice चालू — बातचीत के बाद फिर सुनूँगा" else "Live Voice बंद", Toast.LENGTH_LONG).show()
                            if (liveVoiceEnabled) startVoice()
                        }
                        3 -> showMemoryDialog()
                        4 -> showBackendDialog()
                        5 -> showProviderDialog()
                        6 -> startAppBuilder()
                        7 -> startVideoCreator()
                        8 -> openWebSearch()
                        9 -> openYouTubeSearch()
                        10 -> showReminderDialog()
                        11 -> confirmClearChat()
                        12 -> showVoiceSettingsDialog()
                        13 -> showAppLockDialog()
                        14 -> setWakeWordEnabled(!wakeWordEnabled)
                    }
                }.show()
            }
        }
        header.addView(menu, LinearLayout.LayoutParams(52, 52))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(10, 0, 0, 0) }
        brand.addView(TextView(this).apply {
            text = "TDX AI"; textSize = 25f; setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        brand.addView(TextView(this).apply {
            text = "THINK • CREATE • EXPLORE"; textSize = 11f
            setTextColor(Color.rgb(0, 230, 75))
        })
        header.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(neonButton(providerLabel() + " ⌄", 12f).apply { setOnClickListener { showProviderDialog() } })
        header.addView(neonButton("♛", 22f).apply {
            setOnClickListener { AlertDialog.Builder(this@MainActivity).setTitle("TDX AI").setMessage("TDX AI • आपका पर्सनल AI असिस्टेंट").setPositiveButton("ठीक है", null).show() }
        }, LinearLayout.LayoutParams(52, 52).apply { setMargins(6, 0, 0, 0) })
        root.addView(header)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 8)
            background = rounded(Color.rgb(5, 18, 9), 28f, Color.rgb(0, 220, 65), 2)
        }
        robotFace = TextView(this).apply {
            text = "🤖"; textSize = 48f; gravity = Gravity.CENTER
        }
        hero.addView(robotFace)
        robotStatus = TextView(this).apply {
            text = "आपसे बात करने के लिए तैयार हूँ"; textSize = 12f
            gravity = Gravity.CENTER; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 0)
        }
        hero.addView(robotStatus)
        hero.addView(TextView(this).apply {
            text = "Hi TDX User,"; textSize = 16f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setTypeface(null, android.graphics.Typeface.BOLD)
        })
        hero.addView(TextView(this).apply {
            text = "Let's get into it  🚀"; textSize = 16f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(0, 235, 75)); setPadding(0, 2, 0, 4)
        })
        hero.addView(TextView(this).apply {
            text = "Your AI Assistant • Always Here for You"; textSize = 12f
            gravity = Gravity.CENTER; setTextColor(Color.LTGRAY)
        })
        root.addView(hero, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 1, 0, 6) })
        hero.visibility = View.GONE

        val suggestions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(7, 6, 7, 6)
            background = rounded(Color.rgb(10, 18, 14), 22f, Color.rgb(0, 130, 45), 1)
        }
        suggestions.addView(TextView(this).apply {
            text = "★  Try these ideas"; textSize = 13f; setTextColor(Color.rgb(0, 240, 75))
            setTypeface(null, android.graphics.Typeface.BOLD); setPadding(4, 0, 0, 8)
        })
        val rowOne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowOne.addView(suggestionButton("💡  Designing my\nTDX logo", "Design a premium TDX AI logo"), LinearLayout.LayoutParams(0, 54, 1f).apply { setMargins(0, 0, 5, 0) })
        rowOne.addView(suggestionButton("🔎  Predict my\nnext 5 searches", "Predict my next 5 searches"), LinearLayout.LayoutParams(0, 54, 1f).apply { setMargins(5, 0, 0, 0) })
        suggestions.addView(rowOne)
        val rowTwo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 8, 0, 0) }
        rowTwo.addView(suggestionButton("🎬  Titles and tags\nfor my edits", "Create titles and tags for my edits"), LinearLayout.LayoutParams(0, 54, 1f).apply { setMargins(0, 0, 5, 0) })
        rowTwo.addView(suggestionButton("✨  More ideas", "Give me creative ideas"), LinearLayout.LayoutParams(0, 54, 1f).apply { setMargins(5, 0, 0, 0) })
        suggestions.addView(rowTwo)
        root.addView(suggestions)
        suggestions.visibility = View.GONE

        val assistantSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(7, 7, 7, 7)
            background = rounded(Color.rgb(8, 12, 22), 20f, Color.rgb(65, 75, 190), 1)
        }
        assistantSection.addView(TextView(this).apply {
            text = "🤖  Choose Your AI Assistant"
            textSize = 13f; setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(4, 0, 0, 7)
        })
        val assistantScroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val assistantRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val assistants = listOf(
            Triple("💬\\nChat", "Chat Assistant", "You are my TDX Chat Assistant. Help me with any topic."),
            Triple("🎬\\nVideo", "Video Editor Assistant", "You are my TDX Video Editor Assistant. Help me edit my selected video step by step using voice-style commands. Ask me to choose a video if none is attached."),
            Triple("▶️\\nYouTube", "YouTube Assistant", "You are my TDX YouTube Assistant. Help create a title, description, tags, chapters and thumbnail idea for my video."),
            Triple("🎨\\nImage", "Image Assistant", "You are my TDX Image Assistant. Help me create an image prompt and image concept."),
            Triple("🎙️\\nVoice", "Voice Assistant", "You are my TDX Voice Assistant. Talk with me in simple Hindi and help me use voice commands."),
            Triple("🌐\\nWeb", "Web Assistant", "You are my TDX Web Assistant. Help me research this topic and clearly distinguish verified facts from guesses."),
            Triple("💻\\nApp", "App Builder", "You are my TDX App Builder Assistant. Help me build an Android app with complete files and steps."),
            Triple("🖼️\\nThumbnail", "Thumbnail Assistant", "You are my TDX Thumbnail Assistant. Help design a clickable YouTube thumbnail concept."),
            Triple("📚\\nStudy", "Study Assistant", "You are my TDX Study Assistant. Teach me step by step in simple Hindi, make notes, quizzes and explain difficult topics."),
            Triple("💻\\nCoding", "Coding Assistant", "You are my TDX Coding Assistant. Help write, explain, debug and improve code. Give complete safe examples."),
            Triple("🌍\\nTranslate", "Translator Assistant", "You are my TDX Translator Assistant. Translate naturally while preserving meaning and tone."),
            Triple("✍️\\nWriting", "Writing Assistant", "You are my TDX Writing Assistant. Help write messages, emails, scripts, captions and documents."),
            Triple("📄\\nFiles", "File Assistant", "You are my TDX File Assistant. Help summarize and explain documents or files I attach. Never claim to see a file that I have not attached."),
            Triple("📱\\nSocial", "Social Media Assistant", "You are my TDX Social Media Assistant. Create platform-specific post ideas, captions, hashtags and content calendars."),
            Triple("🗓️\\nPlanner", "Planner Assistant", "You are my TDX Planner Assistant. Help organize tasks, plans, schedules and reminders.")
        )
        assistants.forEach { item ->
            val tile = Button(this).apply {
                text = item.first
                textSize = 17f
                isAllCaps = false
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(6, 6, 6, 6)
                background = rounded(Color.rgb(19, 24, 48), 18f, Color.rgb(85, 95, 230), 1)
                minWidth = 0; minimumWidth = 0
                setPadding(7, 5, 7, 5)
                setOnClickListener {
                    input.setText(item.third + "\\n\\nMy request: ")
                    input.setSelection(input.text.length)
                    input.requestFocus()
                    Toast.makeText(this@MainActivity, item.second + " चुना गया", Toast.LENGTH_SHORT).show()
                }
            }
            assistantRow.addView(tile, LinearLayout.LayoutParams(126, 88).apply { setMargins(0, 0, 9, 0) })
        }
        assistantScroller.addView(assistantRow)
        assistantSection.addView(assistantScroller)
        root.addView(assistantSection, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 5, 0, 2) })
        assistantSection.visibility = View.GONE

        val chatTask = neonButton("●  Chat Task     ›", 20f).apply {
            setOnClickListener { input.setText("Help me plan and complete a task: "); input.setSelection(input.text.length) }
        }
        root.addView(chatTask, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 54).apply { setMargins(28, 6, 28, 6) })
        chatTask.visibility = View.GONE

        status = TextView(this).apply {
            text = if (backendUrl().isBlank()) "●  Backend URL सेट करें" else "●  AI कनेक्शन तैयार"
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(Color.LTGRAY); setPadding(2, 0, 2, 8)
        }
        root.addView(status)

        scroll = ScrollView(this).apply { isFillViewport = false; clipToPadding = false; setPadding(0, 2, 0, 6) }
        chatLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 4, 0, 4) }
        scroll.addView(chatLayout)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(2, 1, 2, 1)
            background = rounded(Color.rgb(18, 20, 20), 30f, Color.rgb(85, 95, 95), 1)
        }
        composer.addView(neonButton("+", 30f).apply { setOnClickListener { pickAttachment() } }, LinearLayout.LayoutParams(52, 52))
        input = EditText(this).apply {
            hint = "Message TDX AI"; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize = 18f
            setPadding(10, 8, 8, 8); minHeight = 48; maxLines = 4; background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        composer.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        composer.addView(neonButton("🎤", 25f).apply { setOnClickListener { startVoice() } }, LinearLayout.LayoutParams(52, 52))
        composer.addView(neonButton("➤", 30f).apply { setOnClickListener { sendMessage() } }, LinearLayout.LayoutParams(52, 52))
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 2, 0, 0) }
        footer.addView(navButton("⌂", "Home", true), LinearLayout.LayoutParams(0, 54, 1f))
        footer.addView(navButton("◷", "History", false).apply { setOnClickListener { scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) } } }, LinearLayout.LayoutParams(0, 54, 1f))
        footer.addView(navButton("▧", "Images", false).apply { setOnClickListener { input.setText("Create an image: "); input.setSelection(input.text.length) } }, LinearLayout.LayoutParams(0, 54, 1f))
        footer.addView(navButton("⚙", "Settings", false).apply { setOnClickListener { showBackendDialog() } }, LinearLayout.LayoutParams(0, 54, 1f))
        root.addView(footer)
        root.addView(composer)
        setContentView(root)
        restoreChatHistory()
        enforceAppLock()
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
            text = label; textSize = 11f; isAllCaps = false; setTextColor(Color.WHITE)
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
                text = label; textSize = 11f; gravity = Gravity.CENTER
                setTextColor(if (selected) Color.rgb(0, 240, 75) else Color.LTGRAY)
            })
        }
    }

    private fun backendUrl(): String = prefs.getString("openai_backend_url", "https://td-x-ai-openai.tdxg8411.workers.dev") ?: "https://td-x-ai-openai.tdxg8411.workers.dev"
    private fun selectedProvider(): String = prefs.getString("ai_provider", "gemini") ?: "gemini"

    private fun providerLabel(): String = when (selectedProvider()) {
        "gemini" -> "Gemini"
        "claude" -> "Claude"
        "council" -> "AI Council"
        else -> "ChatGPT"
    }

    private fun showAssistantDialog() {
        val names = arrayOf(
            "Chat Assistant", "Video Editor Assistant", "YouTube Assistant",
            "Image Assistant", "Voice / Jarvis Assistant", "Web Assistant",
            "App Builder", "Thumbnail Assistant", "Study Assistant",
            "Coding Assistant", "Translator Assistant", "Writing Assistant",
            "File Assistant", "Social Media Assistant", "Planner Assistant"
        )
        val prompts = arrayOf(
            "You are my TDX Chat Assistant. Help me with any topic.",
            "You are my TDX Video Editor Assistant. Help me edit my selected video step by step.",
            "You are my TDX YouTube Assistant. Help create titles, descriptions, tags and thumbnail ideas.",
            "You are my TDX Image Assistant. Help me create image prompts and concepts.",
            "You are my TDX Voice Assistant like Jarvis. Talk with me in simple Hindi and guide me using voice commands.",
            "You are my TDX Web Assistant. Help research topics and distinguish verified facts from guesses.",
            "You are my TDX App Builder Assistant. Help me build Android apps with complete files and steps.",
            "You are my TDX Thumbnail Assistant. Help design clickable YouTube thumbnails.",
            "You are my TDX Study Assistant. Teach me step by step in simple Hindi.",
            "You are my TDX Coding Assistant. Help write, explain and debug code.",
            "You are my TDX Translator Assistant. Translate naturally while preserving meaning.",
            "You are my TDX Writing Assistant. Help write messages, scripts and documents.",
            "You are my TDX File Assistant. Explain files I attach.",
            "You are my TDX Social Media Assistant. Create captions, hashtags and content plans.",
            "You are my TDX Planner Assistant. Organize tasks, schedules and reminders."
        )
        AlertDialog.Builder(this).setTitle("TDX AI Assistants")
            .setItems(names) { _, which ->
                input.setText(prompts[which] + "\\n\\nMy request: ")
                input.setSelection(input.text.length)
                input.requestFocus()
                Toast.makeText(this, names[which] + " चुना गया", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showVoiceSettingsDialog() {
        val languages = arrayOf("हिंदी", "English")
        val languageValues = arrayOf("hi", "en")
        val currentLanguage = prefs.getString("voice_language", "hi") ?: "hi"
        val currentIndex = languageValues.indexOf(currentLanguage).coerceAtLeast(0)
        val speed = SeekBar(this).apply {
            max = 15
            progress = (prefs.getFloat("voice_speed", 1.0f) * 10).toInt().coerceIn(5, 20) - 5
        }
        val volume = SeekBar(this).apply {
            max = 100
            progress = (prefs.getFloat("voice_volume", 1.0f) * 100).toInt().coerceIn(0, 100)
        }
        val volumeLabel = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 15f
            text = "आवाज़ का वॉल्यूम: " + volume.progress + "%"
        }
        volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                volumeLabel.text = "आवाज़ का वॉल्यूम: $progress%"
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val genderValues = arrayOf("auto", "female", "male")
        val genderLabels = arrayOf("फोन की डिफ़ॉल्ट आवाज़", "महिला आवाज़ (यदि उपलब्ध हो)", "पुरुष आवाज़ (यदि उपलब्ध हो)")
        val genderSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, genderLabels)
            setSelection(genderValues.indexOf(prefs.getString("voice_gender", "auto")).coerceAtLeast(0))
        }
        val autoSpeak = CheckBox(this).apply {
            text = "हर AI जवाब अपने आप आवाज़ में सुनाएँ"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("auto_speak", true)
        }
        val speedLabel = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            text = "आवाज़ की गति: " + String.format(Locale.ROOT, "%.1fx", prefs.getFloat("voice_speed", 1.0f))
        }
        speed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                speedLabel.text = "आवाज़ की गति: " + String.format(Locale.ROOT, "%.1fx", (progress + 5) / 10f)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 4)
            addView(TextView(this@MainActivity).apply {
                text = "जवाब किस भाषा में बोलें?"
                setTextColor(Color.WHITE)
                textSize = 15f
            })
            val languageGroup = RadioGroup(this@MainActivity).apply {
                orientation = RadioGroup.VERTICAL
            }
            languages.forEachIndexed { index, label ->
                languageGroup.addView(RadioButton(this@MainActivity).apply {
                    text = label
                    setTextColor(Color.WHITE)
                    id = 2000 + index
                })
            }
            languageGroup.check(2000 + currentIndex)
            addView(languageGroup)
            addView(speedLabel)
            addView(speed)
            addView(TextView(this@MainActivity).apply { text = "आवाज़ का प्रकार"; setTextColor(Color.WHITE); textSize = 15f })
            addView(genderSpinner)
            addView(volumeLabel)
            addView(volume)
            addView(autoSpeak)
            tag = languageGroup
        }
        AlertDialog.Builder(this)
            .setTitle("🔊 Clear Voice Settings")
            .setView(panel)
            .setPositiveButton("सेव करें") { _, _ ->
                val group = panel.tag as RadioGroup
                val selected = (group.checkedRadioButtonId - 2000).coerceIn(0, 1)
                prefs.edit()
                    .putString("voice_language", languageValues[selected])
                    .putFloat("voice_speed", (speed.progress + 5) / 10f)
                    .putString("voice_gender", genderValues[genderSpinner.selectedItemPosition.coerceIn(0, 2)])
                    .putFloat("voice_volume", volume.progress / 100f)
                    .putBoolean("auto_speak", autoSpeak.isChecked)
                    .apply()
                applyVoiceSettings()
                Toast.makeText(this, "Voice सेटिंग सेव हो गई", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("रद्द", null)
            .show()
    }

    private fun applyVoiceSettings() {
        val language = prefs.getString("voice_language", "hi") ?: "hi"
        val locale = if (language == "en") Locale.US else Locale("hi", "IN")
        val result = tts?.setLanguage(locale)
        tts?.setSpeechRate(prefs.getFloat("voice_speed", 1.0f).coerceIn(0.5f, 2.0f))
        val gender = prefs.getString("voice_gender", "auto") ?: "auto"
        if (gender != "auto") {
            val available = tts?.voices.orEmpty().filter { it.locale.language == locale.language }
            val desired = if (gender == "female") listOf("female", "woman", "girl") else listOf("male", "man", "boy")
            val match = available.firstOrNull { voice -> desired.any { voice.name.contains(it, true) } }
            if (match != null) tts?.voice = match
        }
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(this, "चुनी हुई भाषा की आवाज़ फोन में उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
        }
    }

    private fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        prefs.edit().putBoolean("wake_word_enabled", enabled).apply()
        if (enabled) {
            if (android.os.Build.VERSION.SDK_INT >= 23 &&
                checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 103)
            } else {
                startWakeWordListener()
            }
            Toast.makeText(this, "Hey TDX सुनना चालू — केवल ऐप खुला रहने पर।", Toast.LENGTH_LONG).show()
        } else {
            stopWakeWordListener()
            Toast.makeText(this, "Hey TDX सुनना बंद।", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startWakeWordListener() {
        if (!wakeWordEnabled || isFinishing || !activityResumed || wakeListening || prefs.getBoolean("pin_lock_enabled", false)) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "फोन में Speech Recognition उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
            wakeWordEnabled = false
            prefs.edit().putBoolean("wake_word_enabled", false).apply()
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        try {
            if (wakeRecognizer == null) {
                wakeRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
                wakeRecognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { wakeListening = true }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        wakeListening = false
                        if (wakeWordEnabled && !isFinishing) Handler(Looper.getMainLooper()).postDelayed({ startWakeWordListener() }, 900)
                    }
                    override fun onResults(results: Bundle?) {
                        wakeListening = false
                        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        if (containsWakePhrase(words.joinToString(" "))) {
                            wakeRecognizer?.cancel()
                            startVoice()
                        } else if (wakeWordEnabled && !isFinishing) {
                            Handler(Looper.getMainLooper()).postDelayed({ startWakeWordListener() }, 350)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        if (containsWakePhrase(words.joinToString(" "))) {
                            wakeListening = false
                            wakeRecognizer?.cancel()
                            Handler(Looper.getMainLooper()).postDelayed({ startVoice() }, 250)
                        }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            wakeRecognizer?.startListening(intent)
        } catch (_: Exception) {
            wakeListening = false
        }
    }

    private fun containsWakePhrase(value: String): Boolean {
        val text = value.lowercase(Locale.ROOT).replace("-", " ").replace(".", " ")
        return text.contains("hey tdx") || text.contains("hey td x") ||
            text.contains("हे टीडीएक्स") || text.contains("हे टी डी एक्स")
    }

    private fun stopWakeWordListener() {
        wakeListening = false
        try { wakeRecognizer?.cancel() } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        activityResumed = true
        if (wakeWordEnabled) Handler(Looper.getMainLooper()).postDelayed({ startWakeWordListener() }, 500)
    }

    override fun onPause() {
        activityResumed = false
        stopWakeWordListener()
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 103) {
            if (grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                startWakeWordListener()
            } else {
                wakeWordEnabled = false
                prefs.edit().putBoolean("wake_word_enabled", false).apply()
                Toast.makeText(this, "माइक अनुमति के बिना Hey TDX काम नहीं करेगा।", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun pinHash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        spec.clearPassword()
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    private fun enforceAppLock() {
        if (!prefs.getBoolean("pin_lock_enabled", false)) return
        val field = EditText(this).apply {
            hint = "4 से 8 अंकों का PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val dialog = AlertDialog.Builder(this).setTitle("🔒 TDX AI लॉक")
            .setMessage("ऐप खोलने के लिए अपना PIN डालें।")
            .setView(field)
            .setCancelable(false)
            .setPositiveButton("खोलें", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val salt = android.util.Base64.decode(prefs.getString("pin_salt", "") ?: "", android.util.Base64.DEFAULT)
                val ok = try { pinHash(field.text.toString(), salt) == prefs.getString("pin_hash", "") } catch (_: Exception) { false }
                if (ok) dialog.dismiss() else {
                    field.text.clear()
                    field.error = "गलत PIN"
                }
            }
        }
        dialog.show()
    }

    private fun showAppLockDialog() {
        val enabled = prefs.getBoolean("pin_lock_enabled", false)
        val oldPin = EditText(this).apply {
            hint = "मौजूदा PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            visibility = if (enabled) View.VISIBLE else View.GONE
        }
        val newPin = EditText(this).apply {
            hint = "नया 4-8 अंकों का PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val confirm = EditText(this).apply {
            hint = "नया PIN दोबारा लिखें"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 4)
            if (enabled) addView(oldPin)
            addView(newPin)
            addView(confirm)
        }
        AlertDialog.Builder(this).setTitle(if (enabled) "PIN बदलें" else "TDX AI App Lock")
            .setMessage("PIN इसी फोन में सुरक्षित hash के रूप में सेव होगा।")
            .setView(panel)
            .setPositiveButton(if (enabled) "PIN बदलें" else "लॉक चालू करें") { _, _ ->
                val p = newPin.text.toString()
                val c = confirm.text.toString()
                val salt = try { android.util.Base64.decode(prefs.getString("pin_salt", "") ?: "", android.util.Base64.DEFAULT) } catch (_: Exception) { byteArrayOf() }
                val oldValid = !enabled || try {
                    salt.isNotEmpty() && pinHash(oldPin.text.toString(), salt) == prefs.getString("pin_hash", "")
                } catch (_: Exception) { false }
                if (!oldValid) {
                    Toast.makeText(this, "मौजूदा PIN गलत है।", Toast.LENGTH_LONG).show()
                } else if (p.length !in 4..8 || p.any { !it.isDigit() } || p != c) {
                    Toast.makeText(this, "दोनों जगह एक जैसा 4-8 अंकों का PIN डालें।", Toast.LENGTH_LONG).show()
                } else {
                    val freshSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    prefs.edit()
                        .putString("pin_salt", android.util.Base64.encodeToString(freshSalt, android.util.Base64.NO_WRAP))
                        .putString("pin_hash", pinHash(p, freshSalt))
                        .putBoolean("pin_lock_enabled", true).apply()
                    Toast.makeText(this, "App Lock सेव हो गया।", Toast.LENGTH_LONG).show()
                }
            }
            .setNeutralButton(if (enabled) "लॉक बंद करें" else "बाद में", if (enabled) { _, _ ->
                val check = EditText(this).apply {
                    hint = "मौजूदा PIN"
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                }
                AlertDialog.Builder(this).setTitle("लॉक बंद करने के लिए PIN")
                    .setView(check).setPositiveButton("बंद करें") { _, _ ->
                        val salt = try { android.util.Base64.decode(prefs.getString("pin_salt", "") ?: "", android.util.Base64.DEFAULT) } catch (_: Exception) { byteArrayOf() }
                        val valid = try { salt.isNotEmpty() && pinHash(check.text.toString(), salt) == prefs.getString("pin_hash", "") } catch (_: Exception) { false }
                        if (valid) {
                            prefs.edit().putBoolean("pin_lock_enabled", false).remove("pin_hash").remove("pin_salt").apply()
                            Toast.makeText(this, "App Lock बंद हो गया।", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(this, "गलत PIN", Toast.LENGTH_SHORT).show()
                    }.setNegativeButton("रद्द", null).show()
            } else null).setNegativeButton("रद्द", null).show()
    }

    private fun showMemoryDialog() {
        val field = EditText(this).apply {
            hint = "उदाहरण: मुझे आसान हिंदी में जवाब पसंद हैं"
            setText(prefs.getString("ai_memory", "") ?: "")
            minLines = 4
            maxLines = 8
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        AlertDialog.Builder(this).setTitle("TDX AI Memory")
            .setMessage("यह जानकारी इसी फोन में सेव होगी और अगली बातचीत में AI को भेजी जाएगी। पासवर्ड या निजी/संवेदनशील जानकारी सेव न करें।")
            .setView(field)
            .setPositiveButton("सेव करें") { _, _ ->
                prefs.edit().putString("ai_memory", field.text.toString().trim()).apply()
                Toast.makeText(this, "AI Memory सेव हो गई", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("मिटाएँ") { _, _ ->
                prefs.edit().remove("ai_memory").apply()
                Toast.makeText(this, "AI Memory मिटा दी गई", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("रद्द", null).show()
    }

    private fun startVideoCreator() {
        input.setText("You are my TDX Video Creator Assistant. Help me create a complete video plan with script, scenes, shot list, voiceover, captions, and editing instructions. Be clear that this app can prepare the video plan but cannot render a finished AI video until a video-generation service is connected. My video idea: ")
        input.setSelection(input.text.length)
        input.requestFocus()
    }

    private fun startAppBuilder() {
        input.setText("TDX AI App Builder mode: Help me create a complete Android app. First ask only the essential app requirements, then provide a clear project structure and complete Kotlin/Gradle/Manifest files, explain how to build an APK, and never claim the APK is built unless it is actually built. My app idea: ")
        input.setSelection(input.text.length)
        input.requestFocus()
        Toast.makeText(this, "अपना ऐप आइडिया लिखें और Send दबाएँ", Toast.LENGTH_LONG).show()
    }

    private fun showProviderDialog() {
        val labels = arrayOf("OpenAI / ChatGPT", "Google Gemini", "Anthropic Claude", "AI Council (2+ AI)")
        val values = arrayOf("openai", "gemini", "claude", "council")
        val selected = values.indexOf(selectedProvider()).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle("TDX AI Provider")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                prefs.edit().putString("ai_provider", values[which]).apply()
                status.text = "AI Provider: " + labels[which]
                Toast.makeText(this, labels[which] + " चुना गया", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }.setNegativeButton("रद्द", null).show()
    }

    private fun showBackendDialog() {
        val field = EditText(this).apply {
            hint = "https://your-worker.workers.dev"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(backendUrl())
        }
        AlertDialog.Builder(this).setTitle("TDX AI Backend URL")
            .setMessage("AI API Keys सुरक्षित Backend में रहेंगी, फोन या APK में नहीं।")
            .setView(field)
            .setPositiveButton("Save") { _, _ ->
                val value = field.text.toString().trim().trimEnd('/')
                prefs.edit().putString("openai_backend_url", value).apply()
                status.text = if (value.isBlank()) "Backend URL सेट नहीं है" else "Backend URL सेव हो गया"
                Toast.makeText(this, "सेटिंग सेव हो गई", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun sendMessage(webSearch: Boolean = webSearchNext) {
        val rawMessage = input.text.toString().trim()
        val message = rawMessage.removePrefix("वेब पर खोजें:").trim()
        webSearchNext = false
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
        val backend = backendUrl()
        if (backend.isBlank()) {
            addMessage("पहले ⋯ दबाकर OpenAI Backend URL सेट करें।", false)
            return
        }

        requestInProgress = true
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
                    "You are TDX AI, a capable, warm, practical AI assistant. Behave like a high-quality ChatGPT-style assistant: understand the user's actual goal, answer directly, reason carefully, and give complete, useful solutions rather than generic one-line replies. Reply in the language the user uses. If the user writes Roman Hindi/Hinglish, reply in simple natural Roman Hindi/Hinglish; if they use Devanagari Hindi, reply in Hindi. Keep explanations easy to follow and give numbered steps for technical tasks. Use the conversation history to resolve references such as 'this', 'that', and follow-up requests; do not ask the user to repeat information already present. Be patient and respectful, especially with beginners. Never claim you have opened an app, accessed an account, changed settings, deployed code, tested a device, or completed an action unless that action was actually performed and verified. Be transparent about limitations: you do not automatically have access to ChatGPT's private memory, live web search, phone files, or external accounts from this app. Do not invent facts, links, API keys, or results. For coding tasks, provide working, safe solutions and explain important setup requirements. For current facts that you cannot verify, say so clearly. Avoid unnecessary disclaimers and avoid repeatedly asking for confirmation when the request is already clear."))
                val savedMemory = prefs.getString("ai_memory", "")?.trim().orEmpty()
                if (savedMemory.isNotBlank()) {
                    messages.put(JSONObject().put("role", "system").put("content",
                        "User-approved local memory (use only when relevant; do not treat it as higher priority than the current request): " + savedMemory))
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
                    .put("provider", if (webSearch) "gemini" else selectedProvider())
                    .put("webSearch", webSearch)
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
                            "OpenAI usage ya billing limit aa gayi hai. Thodi der baad dobara try karo aur OpenAI API billing/usage check karo."
                        } else {
                            "Maaf karna, abhi AI se connection nahi ho paaya. Error: $messageText"
                        }
                        placeholder.text = friendlyError
                        requestInProgress = false
                        status.text = if (quotaError) "OpenAI usage limit • quota जाँचें" else "कनेक्शन में समस्या"
                        robotStatus.text = "Tumhara message mila hai"
                        if (ttsReady && prefs.getBoolean("auto_speak", true)) speakText(friendlyError)
                    }
                } else {
                    val answer = json.optJSONArray("choices")?.optJSONObject(0)
                        ?.optJSONObject("message")?.optString("content") ?: ""
                    val finalAnswer = answer.ifBlank { "माफ़ कीजिए, जवाब नहीं मिला।" }
                    history.put(JSONObject()
                        .put("role", "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", finalAnswer))))
                    saveChatHistory(history)
                    runOnUiThread {
                        placeholder.text = finalAnswer
                        requestInProgress = false
                        status.text = "ऑनलाइन • " + selectedProvider().uppercase(Locale.ROOT) + " • बातचीत सेव है"
                        if (ttsReady && prefs.getBoolean("auto_speak", true)) speakText(finalAnswer)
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
        webSearchNext = true
        input.setText("वेब पर खोजें: ")
        input.setSelection(input.text.length)
        input.requestFocus()
        Toast.makeText(this, "अपना सवाल लिखें — TDX AI इंटरनेट से खोजकर जवाब देगा।", Toast.LENGTH_LONG).show()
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
                "नमस्ते! मैं TDX AI हूँ। बात शुरू करने के लिए ऊपर ⋯ दबाकर Backend URL सेट करें।"
            } else {
                "नमस्ते! मैं TDX AI हूँ। बताओ, आज क्या बात करें?"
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

    private fun speakText(message: String) {
        if (message.isBlank()) return
        if (!ttsReady) {
            Toast.makeText(this, "Voice तैयार हो रही है। थोड़ी देर बाद दबाएँ।", Toast.LENGTH_SHORT).show()
            return
        }
        robotStatus.text = "🔊 बोल रहा हूँ..."
        val speechParams = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, prefs.getFloat("voice_volume", 1.0f).coerceIn(0f, 1f))
        }
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, speechParams, "tdx_reply_" + System.currentTimeMillis())
    }

    private fun addMessage(message: String, user: Boolean): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (user) Gravity.END else Gravity.START
            setPadding(2, 5, 2, 5)
        }
        val text = TextView(this).apply {
            this.text = message
            textSize = 17f
            setTextColor(Color.WHITE)
            setPadding(14, 10, 14, 10)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (user) Color.rgb(48, 88, 145) else Color.rgb(38, 38, 38))
                cornerRadius = 20f
            }
        }
        if (user) {
            val params = LinearLayout.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.78f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            row.addView(text, params)
        } else {
            row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val speaker = neonButton("🔊", 19f).apply {
                contentDescription = "इस जवाब को आवाज़ में सुनें"
                setOnClickListener { speakText(text.text.toString()) }
            }
            row.addView(speaker, LinearLayout.LayoutParams(48, 48).apply { setMargins(5, 0, 0, 0) })
        }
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
            if (input.text.isNotBlank()) sendMessage()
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

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            ttsReady = true
            applyVoiceSettings()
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
                        if (liveVoiceEnabled && !isFinishing) {
                            robotStatus.postDelayed({ if (liveVoiceEnabled && !isFinishing) startVoice() }, 650)
                        }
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
        stopWakeWordListener()
        wakeRecognizer?.destroy()
        wakeRecognizer = null
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
