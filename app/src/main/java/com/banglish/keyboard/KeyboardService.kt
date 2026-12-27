package com.banglish.keyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.method.ScrollingMovementMethod
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

class KeyboardService : InputMethodService() {

    // ---------- colours ----------
    private val cBgTop = Color.parseColor("#0B1E3A")
    private val cBgBottom = Color.parseColor("#060F1F")
    private val cKey = Color.parseColor("#1C3050")
    private val cFn = Color.parseColor("#152741")
    private val cSpace = Color.parseColor("#243A5E")
    private val cText = Color.parseColor("#F2F6FF")
    private val cFnText = Color.parseColor("#B9C7DE")
    private val cAccent = Color.parseColor("#1E90FF")
    private val cGreen = Color.parseColor("#0FBF8F")
    private val cRed = Color.parseColor("#E5484D")
    private val cGray = Color.parseColor("#2A3F63")

    // ---------- state ----------
    private var bangla = false
    private var bnPage = 0          // 0 = ব্যঞ্জন, 1 = স্বর/চিহ্ন
    private var shift = false
    private var panelOpen = false
    private lateinit var keys: LinearLayout
    private lateinit var suggestRow: LinearLayout
    private lateinit var karRow: LinearLayout
    private var lastConsonant: String? = null
    private lateinit var panel: LinearLayout
    private lateinit var chipRow: LinearLayout
    private lateinit var emojiPanel: LinearLayout
    private lateinit var emojiTabs: LinearLayout
    private lateinit var emojiGrid: LinearLayout
    private lateinit var emojiScroll: ScrollView
    private var emojiOpen = false
    private var emojiCat = 1
    private lateinit var resultView: TextView
    private lateinit var micBtn: Button
    private lateinit var transBtn: Button
    private lateinit var speakBarBtn: Button
    private lateinit var bnToEnBtn: Button
    private lateinit var enToBnBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("kb", Context.MODE_PRIVATE) }

    // voice typing
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val voiceLang: String get() = if (bangla) "bn-BD" else "en-US"

    // text-to-speech (মুখে পড়ে শোনানো)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speaking = false
    private var pendingSpeakText: String? = null
    private var pendingSpeakLang: String? = null

    // sound
    private var sp: SoundPool? = null
    private var sKey = 0
    private var sFn = 0
    private var soundOn = true

    // translate
    private var targetCode = "bn"
    private var lastSource = ""
    private var lastFromBox = true
    private var lastResult = ""
    private var reqId = 0

    private val langs = listOf(
        "বাংলা" to "bn", "English" to "en", "हिन्दी" to "hi", "اردو" to "ur",
        "العربية" to "ar", "Español" to "es", "Français" to "fr", "Deutsch" to "de",
        "Português" to "pt", "Русский" to "ru", "中文" to "zh-CN", "日本語" to "ja",
        "한국어" to "ko", "Türkçe" to "tr", "Indonesia" to "id", "Melayu" to "ms",
        "Italiano" to "it", "தமிழ்" to "ta", "ਪੰਜਾਬੀ" to "pa", "नेपाली" to "ne",
        "ไทย" to "th", "Tiếng Việt" to "vi", "فارسی" to "fa"
    )

    private val enRows = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val bnConsonants = listOf(
        listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ"),
        listOf("ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন"),
        listOf("প", "ফ", "ব", "ভ", "ম", "য", "র", "ল", "শ", "ষ"),
        listOf("স", "হ", "\u09DC", "\u09DD", "\u09DF", "ৎ", "ং", "ঃ", "ঁ", "্")
    )
    private val bnVowels = listOf(
        listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০"),
        listOf("অ", "আ", "ই", "ঈ", "উ", "ঊ", "ঋ", "এ", "ঐ", "ও", "ঔ"),
        listOf("া", "ি", "ী", "ু", "ূ", "ৃ", "ে", "ৈ", "ো", "ৌ", "্"),
        listOf("।", ",", "?", "!", "'", "\"", "-", "(", ")", ":", ";")
    )

    // ---------------------------------------------------------------
    override fun onCreate() {
        super.onCreate()
        soundOn = prefs.getBoolean("sound", true)
        targetCode = prefs.getString("target", "bn") ?: "bn"
        initSound()
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            handler.post {
                                speaking = true
                                updateSpeakBtns()
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            handler.post {
                                speaking = false
                                updateSpeakBtns()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            handler.post {
                                speaking = false
                                updateSpeakBtns()
                                toast("পড়তে সমস্যা হয়েছে")
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handler.post {
                                speaking = false
                                updateSpeakBtns()
                                toast("ভয়েস প্লে করা যায়নি ($errorCode)")
                            }
                        }
                    })

                    val queuedText = pendingSpeakText
                    val queuedLang = pendingSpeakLang
                    pendingSpeakText = null
                    pendingSpeakLang = null
                    if (!queuedText.isNullOrBlank()) {
                        speakText(queuedText, queuedLang)
                    }
                } else {
                    ttsReady = false
                    toast("এই ফোনে টেক্সট-টু-স্পিচ চালু করা যায়নি")
                }
            }
        } catch (e: Exception) {
            ttsReady = false
            toast("ভয়েস ইঞ্জিন চালু করতে সমস্যা হয়েছে")
        }
    }

    private fun resolveLocale(langCode: String?): Locale {
        val code = (langCode ?: "").lowercase(Locale.ROOT)
        return when {
            code.startsWith("bn") -> Locale.forLanguageTag("bn-BD")
            code.startsWith("hi") -> Locale.forLanguageTag("hi-IN")
            code.startsWith("ur") -> Locale.forLanguageTag("ur-PK")
            code.startsWith("ar") -> Locale.forLanguageTag("ar-SA")
            code.startsWith("es") -> Locale.forLanguageTag("es-ES")
            code.startsWith("fr") -> Locale.forLanguageTag("fr-FR")
            code.startsWith("de") -> Locale.forLanguageTag("de-DE")
            code.startsWith("pt") -> Locale.forLanguageTag("pt-BR")
            code.startsWith("ru") -> Locale.forLanguageTag("ru-RU")
            code.startsWith("zh") -> Locale.forLanguageTag("zh-CN")
            code.startsWith("ja") -> Locale.forLanguageTag("ja-JP")
            code.startsWith("ko") -> Locale.forLanguageTag("ko-KR")
            code.startsWith("tr") -> Locale.forLanguageTag("tr-TR")
            code.startsWith("id") -> Locale.forLanguageTag("id-ID")
            code.startsWith("ms") -> Locale.forLanguageTag("ms-MY")
            code.startsWith("it") -> Locale.forLanguageTag("it-IT")
            code.startsWith("ta") -> Locale.forLanguageTag("ta-IN")
            code.startsWith("pa") -> Locale.forLanguageTag("pa-IN")
            code.startsWith("ne") -> Locale.forLanguageTag("ne-NP")
            code.startsWith("th") -> Locale.forLanguageTag("th-TH")
            code.startsWith("vi") -> Locale.forLanguageTag("vi-VN")
            code.startsWith("fa") -> Locale.forLanguageTag("fa-IR")
            code.startsWith("en") -> Locale.forLanguageTag("en-US")
            else -> if (bangla) Locale.forLanguageTag("bn-BD") else Locale.forLanguageTag("en-US")
        }
    }

    private fun speakText(rawText: String, langCode: String? = null) {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            toast("পড়ার মতো কোনো লেখা নেই")
            return
        }

        if (speaking) {
            stopSpeaking()
            return
        }

        if (!ttsReady || tts == null) {
            pendingSpeakText = clean
            pendingSpeakLang = langCode
            toast("ভয়েস প্রস্তুত হচ্ছে…")
            if (tts == null) initTts()
            return
        }

        val engine = tts ?: return
        val locale = resolveLocale(langCode)
        val availability = engine.isLanguageAvailable(locale)

        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = Locale.forLanguageTag("bn-BD")
            if (locale != fallback && engine.isLanguageAvailable(fallback) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = fallback
            } else {
                toast("এই ভাষার ভয়েস ডেটা ফোনে ইনস্টল করা নেই")
                return
            }
        } else {
            engine.language = locale
        }

        // সবচেয়ে স্বাভাবিক (high-quality) কণ্ঠ বেছে নেওয়া, রোবোটিক ভাব কমাতে
        try {
            val best = engine.voices
                ?.filter { it.locale.language == locale.language }
                ?.maxByOrNull { it.quality }
            if (best != null) engine.voice = best
        } catch (_: Exception) {
        }
        engine.setSpeechRate(0.95f)
        engine.setPitch(1.0f)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        speaking = true
        updateSpeakBtns()

        val result = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, "kb_tts_${System.currentTimeMillis()}")
        if (result == TextToSpeech.ERROR) {
            speaking = false
            updateSpeakBtns()
            toast("লেখাটি মুখে বলা যাচ্ছে না")
        }
    }

    private fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        speaking = false
        updateSpeakBtns()
    }

    private fun updateSpeakBtns() {
        if (::speakBarBtn.isInitialized) {
            speakBarBtn.text = if (speaking) "⏹" else "🔊"
            setBg(speakBarBtn, if (speaking) cRed else cGray)
        }
    }

    private fun updateConvertBtns() {
        if (::bnToEnBtn.isInitialized) {
            bnToEnBtn.alpha = 1.0f
            bnToEnBtn.isEnabled = true
        }
        if (::enToBnBtn.isInitialized) {
            // ইংরেজি (EN) মোডে থাকলে Banglish→বাংলা বাটন আধা হয়ে যাবে, বাংলা মোডে থাকলে স্বাভাবিক হবে
            val active = bangla
            enToBnBtn.alpha = if (active) 1.0f else 0.42f
            enToBnBtn.isEnabled = active
            setBg(enToBnBtn, if (active) cAccent else cGray)
        }
    }

    override fun onCreateInputView(): View {
        panelOpen = false
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(cBgTop, cBgBottom)
            )
            setPadding(dp(3), dp(4), dp(3), dp(5))
        }

        // suggestion bar: লেখা অনুযায়ী শব্দ সাজেশন
        suggestRow = row()
        root.addView(suggestRow)
        buildSuggestions()

        // কার সারি: ব্যঞ্জন চাপলে ওই অক্ষরের কারগুলো দেখায়
        karRow = row()
        buildKarRow()

        // top toolbar (সুন্দরভাবে সাজানো ও সব বাটন এক সারিতে ফিট করা)
        val bar = row()
        bnToEnBtn = key("বাংলা→Banglish", 1.75f, 10.5f, cAccent, 32, Color.WHITE, true) {
            convert(true)
        }.apply { maxLines = 1 }
        bar.addView(bnToEnBtn)

        enToBnBtn = key("Banglish→বাংলা", 1.75f, 10.5f, cAccent, 32, Color.WHITE, true) {
            if (bangla) convert(false) else toast("বাংলা মোডে গিয়ে চাপুন")
        }.apply { maxLines = 1 }
        bar.addView(enToBnBtn)

        micBtn = key("", 1.25f, 11f, cGreen, 32, Color.WHITE, true) { toggleVoice() }.apply { maxLines = 1 }
        bar.addView(micBtn)

        speakBarBtn = key("🔊", 0.85f, 13.5f, cGray, 32, Color.WHITE, true) {
            val textToRead = if (panelOpen && lastResult.isNotBlank()) lastResult else boxText()
            val langToRead = if (panelOpen && lastResult.isNotBlank()) targetCode else if (bangla) "bn" else "en"
            speakText(textToRead, langToRead)
        }
        bar.addView(speakBarBtn)

        transBtn = key("🌐", 0.85f, 13.5f, cGray, 32, Color.WHITE, true) {
            if (panelOpen) closePanel() else openPanel()
        }
        bar.addView(transBtn)

        root.addView(bar)
        root.addView(karRow)

        keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(keys)

        // translate panel
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(214)
            )
        }
        val pr1 = row()
        pr1.addView(key("✏ লেখা অনুবাদ", 1f, 14f, cKey, 38, cText, true) { translate(boxText(), true) })
        pr1.addView(key("📋 কপি করা মেসেজ", 1f, 14f, cKey, 38, cText, true) { translate(clipText(), false) })
        panel.addView(pr1)

        val hs = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40)
            )
        }
        chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hs.addView(chipRow)
        panel.addView(hs)
        buildChips()

        // বক্সের ভেতরে লেখার পাশাপাশি ভয়েস অপশন
        val boxContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rect(cFn, 10)
            setPadding(dp(10), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        }

        resultView = TextView(this).apply {
            textSize = 15.5f
            setTextColor(cFnText)
            movementMethod = ScrollingMovementMethod()
            text = "যা অনুবাদ করতে চান: লিখে \"লেখা অনুবাদ\" চাপুন, অথবা মেসেজ কপি করে \"কপি করা\" চাপুন।"
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
            ).apply { setMargins(0, 0, dp(8), 0) }
        }
        boxContainer.addView(resultView)

        val boxVoiceBtn = Button(this).apply {
            text = "🔊"
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            setPadding(dp(10), 0, dp(10), 0)
            stateListAnimator = null
            background = bgDrawable(cAccent, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)
            )
            setOnClickListener {
                click(true)
                val targetSpoken = if (lastResult.isNotBlank()) lastResult else boxText()
                val spokenLang = if (lastResult.isNotBlank()) targetCode else if (bangla) "bn" else "en"
                speakText(targetSpoken, spokenLang)
            }
        }
        boxContainer.addView(boxVoiceBtn)
        panel.addView(boxContainer)

        val pr4 = row()
        pr4.addView(key("✓ বসাও", 1f, 15f, cGreen, 34, Color.WHITE, true) { insertResult() })
        panel.addView(pr4)
        root.addView(panel)

        // emoji panel
        emojiPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(214)
            )
        }
        emojiTabs = row()
        emojiPanel.addView(emojiTabs)
        emojiScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        emojiGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        emojiScroll.addView(emojiGrid)
        emojiPanel.addView(emojiScroll)
        val eb = row()
        eb.addView(key("ABC", 1.5f, 15f, cFn, 34, cFnText, true) { closeEmoji() })
        eb.addView(key("space", 4f, 14f, cSpace, 34, cFnText, true) { commit(" ") })
        eb.addView(repeatKey("⌫", 1.5f) { backspace() })
        emojiPanel.addView(eb)
        root.addView(emojiPanel)

        render()
        updateMic()
        updateTransBtn()
        updateSpeakBtns()
        updateConvertBtns()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting && ::panel.isInitialized && panelOpen) closePanel()
        if (!restarting && ::emojiPanel.isInitialized && emojiOpen) closeEmoji()
    }

    // ---------------------------------------------------------------
    // keyboard layout
    private fun render() {
        keys.removeAllViews()
        if (bangla) {
            val rows = if (bnPage == 0) bnConsonants else bnVowels
            for (r in rows) {
                val row = row()
                for (s in r) row.addView(key(label(s), 1f, 18f) {
                    commit(s)
                    if (bnPage == 0 && s.length == 1 &&
                        (s[0] in '\u0995'..'\u09B9' || s[0] in '\u09DC'..'\u09DF')) {
                        lastConsonant = s
                        buildKarRow()
                    } else if (bnPage == 0) {
                        // সংখ্যা/চিহ্নের পর পুরনো কার-সারি রাখা যাবে না
                        lastConsonant = null
                        buildKarRow()
                    }
                })
                keys.addView(row)
            }
        } else {
            enRows.forEachIndexed { idx, r ->
                val row = row()
                if (idx == 3) {
                    row.addView(key("⇧", 1.5f, 18f, if (shift) cAccent else cFn,
                        40, if (shift) Color.WHITE else cFnText, true) {
                        shift = !shift; render()
                    })
                }
                for (c in r) {
                    val ch = if (shift && idx > 0) c.uppercaseChar() else c
                    row.addView(key(ch.toString(), 1f, 19f) {
                        commit(ch.toString())
                        if (shift) { shift = false; render() }
                    })
                }
                keys.addView(row)
            }
        }

        val bottom = row()
        bottom.addView(key(if (bangla) "EN" else "বাং", 1.4f, 16f, cFn, 34, cFnText, true) {
            bangla = !bangla; shift = false; lastConsonant = null; buildKarRow(); render()
        })
        if (bangla) {
            bottom.addView(key(if (bnPage == 0) "অআ" else "কখ", 1.4f, 15f, cFn, 34, cFnText, true) {
                bnPage = if (bnPage == 0) 1 else 0; render()
            }.also { b -> b.setOnLongClickListener { openEmoji(); true } })
        } else {
            bottom.addView(key(",", 1f, 18f, cFn, 34, cFnText, true) { commit(",") }
                .also { b -> b.setOnLongClickListener { openEmoji(); true } })
        }
        bottom.addView(key(if (bangla) "বাংলা" else "English", 4f, 14f, cSpace, 34, cFnText, true) { commit(" ") })
        bottom.addView(key(".", 1f, 18f, cFn, 34, cFnText, true) { commit(".") })
        bottom.addView(repeatKey("⌫", 1.4f) { backspace() })
        bottom.addView(key("⏎", 1.4f, 18f, cAccent, 34, Color.WHITE, true) { enter() })
        keys.addView(bottom)
        updateMic()
        updateConvertBtns()
    }

    // ---------------------------------------------------------------
    // typing
    private fun commit(s: String) {
        currentInputConnection?.commitText(s, 1)
        if (s == " " || s == "।" || s == "." || s == "," || s in karSigns ||
            s in vowelRow || s in listOf("ং", "ঃ", "ঁ", "ৎ")) {
            lastConsonant = null
            if (::karRow.isInitialized) buildKarRow()
        }
        if (::suggestRow.isInitialized) buildSuggestions()
    }

    private val karSigns = listOf("া", "ি", "ী", "ু", "ূ", "ৃ", "ে", "ৈ", "ো", "ৌ", "্")
    private val vowelRow = listOf("অ", "আ", "ই", "ঈ", "উ", "ঊ", "ঋ", "এ", "ঐ", "ও", "ঔ")

    private fun buildKarRow() {
        if (!::karRow.isInitialized) return
        karRow.removeAllViews()
        karRow.visibility = if (bangla) View.VISIBLE else View.GONE
        val c = lastConsonant
        if (c == null) {
            for (v in vowelRow) {
                karRow.addView(key(v, 1f, 15f, cFn, 30, cText, true) { commit(v) })
            }
        } else {
            for (sign in karSigns) {
                karRow.addView(key(c + sign, 1f, 15f, cFn, 30, cText, true) { commit(sign) })
            }
        }
    }

    private val bnWords = listOf(
        "আমি", "তুমি", "তোমার", "আমার", "কেমন", "আছো", "আছি", "ভালো", "ধন্যবাদ", "করবো",
        "করতে", "হবে", "আজকে", "কালকে", "এখন", "পরে", "বাড়ি", "কাজ", "সময়", "মানুষ",
        "বাংলা", "কথা", "বলো", "শোনো", "দেখো", "জানি", "চাই", "পারবো", "যাবো", "আসবো",
        "খাবো", "দিবো", "নিবো", "হয়েছে", "করেছে", "গিয়েছে", "এসেছে", "ভাই", "বন্ধু", "মা",
        "বাবা", "ছেলে", "মেয়ে", "স্কুল", "বাজার", "টাকা", "ফোন", "মেসেজ", "ভিডিও", "ছবি",
        "সুন্দর", "নতুন", "বড়", "ছোট", "অনেক", "একটু", "সবাই", "কেউ", "কিছু", "কেন",
        "কখন", "কোথায়", "কিভাবে", "ঠিক", "আচ্ছা", "হ্যাঁ", "না", "আর", "কিন্তু", "তাহলে",
        "যখন", "তখন", "সকালে", "রাতে", "দিনে", "বছর", "মাস", "সপ্তাহ", "ঘণ্টা", "মিনিট"
    )

    private fun buildSuggestions() {
        if (!::suggestRow.isInitialized) return
        suggestRow.removeAllViews()
        val before = currentInputConnection?.getTextBeforeCursor(100, 0)?.toString() ?: ""
        val current = before.takeLastWhile { !it.isWhitespace() && it != '।' && it != '.' && it != ',' }
        val matches = when {
            !bangla -> emptyList()
            current.isEmpty() -> listOf("আমি", "তোমার", "করবো")
            else -> bnWords.filter { it.startsWith(current) && it != current }.take(3)
                .ifEmpty { listOf(current) }
        }
        for (w in matches) {
            suggestRow.addView(key(w, 1f, 14f, Color.TRANSPARENT, 26, cText, true) {
                val ic = currentInputConnection
                if (ic != null && current.isNotEmpty()) {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(current.length, 0)
                    ic.commitText("$w ", 1)
                    ic.endBatchEdit()
                    lastConsonant = null
                    buildKarRow()
                    buildSuggestions()
                } else {
                    commit("$w ")
                }
            })
        }
    }

    private fun backspace() {
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        if (sel.isNullOrEmpty()) ic.deleteSurroundingText(1, 0) else ic.commitText("", 1)
        lastConsonant = null
        if (::karRow.isInitialized) buildKarRow()
        if (::suggestRow.isInitialized) buildSuggestions()
    }

    private fun enter() {
        val ei = currentInputEditorInfo
        val action = ei?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val noEnter = ei != null && (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnter && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            currentInputConnection?.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    // ---------------------------------------------------------------
    // Bangla <-> Banglish on the whole text box
    private fun convert(toEnglish: Boolean) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
        val full = before + after
        if (full.isEmpty()) {
            toast("আগে কিছু লিখুন")
            return
        }
        val result = if (toEnglish) Transliterator.toBanglish(full) else Transliterator.toBangla(full)
        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length, after.length)
        ic.commitText(result, 1)
        ic.endBatchEdit()
    }

    // ---------------------------------------------------------------
    // translate panel
    private fun openPanel() {
        panelOpen = true
        emojiOpen = false
        emojiPanel.visibility = View.GONE
        keys.visibility = View.GONE
        panel.visibility = View.VISIBLE
        updateTransBtn()
    }

    private fun closePanel() {
        panelOpen = false
        panel.visibility = View.GONE
        keys.visibility = View.VISIBLE
        updateTransBtn()
    }

    private fun updateTransBtn() {
        if (!::transBtn.isInitialized) return
        transBtn.text = if (panelOpen) "⌨" else "🌐"
        setBg(transBtn, if (panelOpen) cAccent else cGray)
    }

    private fun buildChips() {
        chipRow.removeAllViews()
        for ((name, code) in langs) {
            val sel = code == targetCode
            val b = Button(this).apply {
                text = name
                textSize = 13f
                isAllCaps = false
                setTextColor(if (sel) Color.WHITE else cFnText)
                minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
                setPadding(dp(13), 0, dp(13), 0)
                stateListAnimator = null
                background = rect(if (sel) cAccent else cFn, 17)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)
                ).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
                setOnClickListener {
                    click(true)
                    targetCode = code
                    prefs.edit().putString("target", code).apply()
                    buildChips()
                    if (lastSource.isNotEmpty()) translate(lastSource, lastFromBox)
                }
            }
            chipRow.addView(b)
        }
    }

    private fun boxText(): String {
        val ic = currentInputConnection ?: return ""
        val b = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
        val a = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
        return b + a
    }

    private fun clipText(): String {
        return try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).coerceToText(this)?.toString() ?: ""
            } else ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun translate(text: String, fromBox: Boolean) {
        if (text.isBlank()) {
            toast(if (fromBox) "আগে কিছু লিখুন" else "কিছু কপি করা নেই")
            return
        }
        lastSource = text
        lastFromBox = fromBox
        val id = ++reqId
        resultView.setTextColor(cFnText)
        resultView.text = "অনুবাদ হচ্ছে…"
        val tl = targetCode
        Thread {
            val out = translateText(text, tl)
            handler.post {
                if (id != reqId) return@post
                if (out.isNullOrBlank()) {
                    lastResult = ""
                    resultView.setTextColor(cRed)
                    resultView.text = "অনুবাদ হয়নি। ইন্টারনেট চেক করে আবার চেষ্টা করুন।"
                } else {
                    lastResult = out
                    resultView.setTextColor(cText)
                    resultView.text = if (out.trim() == text.trim())
                        "$out\n\n(এই লেখা আগে থেকেই এই ভাষায় আছে)" else out
                }
            }
        }.start()
    }

    private fun translateText(text: String, tl: String): String? {
        val a = try { googleMobile(text, tl) } catch (e: Exception) { null }
        if (!a.isNullOrBlank()) return a
        return try { googleTranslate(text, tl) } catch (e: Exception) { null }
    }

    private fun googleMobile(text: String, tl: String): String? {
        val q = URLEncoder.encode(text.take(1800), "UTF-8")
        val url = URL("https://translate.google.com/m?sl=auto&tl=$tl&hl=en&q=$q")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        try {
            val html = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val m = Regex("class=\"result-container\">(.*?)</div>", RegexOption.DOT_MATCHES_ALL).find(html)
                ?: return null
            return android.text.Html.fromHtml(m.groupValues[1], android.text.Html.FROM_HTML_MODE_LEGACY)
                .toString().trim()
        } finally {
            c.disconnect()
        }
    }

    private fun googleTranslate(text: String, tl: String): String {
        val q = URLEncoder.encode(text.take(1800), "UTF-8")
        val url = URL(
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$tl&dt=t&q=$q"
        )
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            val body = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONArray(body).getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                val seg = arr.optJSONArray(i) ?: continue
                sb.append(seg.optString(0, ""))
            }
            return sb.toString()
        } finally {
            c.disconnect()
        }
    }

    private fun insertResult() {
        if (lastResult.isEmpty()) {
            toast("আগে অনুবাদ করুন")
            return
        }
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        if (lastFromBox) {
            val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
            ic.deleteSurroundingText(before.length, after.length)
        }
        ic.commitText(lastResult, 1)
        ic.endBatchEdit()
        closePanel()
    }

    // ---------------------------------------------------------------
    // voice typing
    private fun toggleVoice() {
        stopSpeaking()
        if (listening) {
            recognizer?.stopListening()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("মাইক্রোফোনের অনুমতি দিন")
            val i = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("perm_only", true)
            startActivity(i)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("এই ফোনে ভয়েস সার্ভিস পাওয়া যায়নি")
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
                it.setRecognitionListener(listener)
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        listening = true
        updateMic()
        recognizer?.startListening(intent)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            currentInputConnection?.finishComposingText()
            listening = false
            updateMic()
            toast(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কিছু শোনা যায়নি, আবার বলুন"
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ইন্টারনেট চেক করুন"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোনের অনুমতি দিন"
                    else -> "ভয়েস এরর ($error)"
                }
            )
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            val ic = currentInputConnection
            if (!text.isNullOrBlank()) ic?.commitText("$text ", 1) else ic?.finishComposingText()
            listening = false
            updateMic()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!t.isNullOrBlank()) currentInputConnection?.setComposingText(t, 1)
        }
    }

    private fun updateMic() {
        if (!::micBtn.isInitialized) return
        val lang = if (voiceLang == "bn-BD") "বাং" else "EN"
        micBtn.text = if (listening) "⏹ শুনছি…" else "🎤 $lang"
        setBg(micBtn, if (listening) cRed else cGreen)
    }

    private fun stopVoiceCompletely() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        listening = false
        updateMic()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopVoiceCompletely()
        stopSpeaking()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        stopVoiceCompletely()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        sp?.release()
        sp = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------
    // key-press sound (generated in code, no audio files needed)
    private fun initSound() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            val f1 = File(cacheDir, "k1.wav").also { it.writeBytes(wav(1500.0, 28, 0.55)) }
            val f2 = File(cacheDir, "k2.wav").also { it.writeBytes(wav(900.0, 34, 0.6)) }
            sKey = pool.load(f1.absolutePath, 1)
            sFn = pool.load(f2.absolutePath, 1)
            sp = pool
        } catch (e: Exception) {
            sp = null
        }
    }

    private fun wav(freq: Double, ms: Int, vol: Double): ByteArray {
        val sr = 22050
        val n = sr * ms / 1000
        val data = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val att = minOf(1.0, i / (sr * 0.002))
            val env = Math.exp(-i.toDouble() / (n * 0.22))
            val v = (Math.sin(2 * Math.PI * freq * t) + 0.35 * Math.sin(2 * Math.PI * freq * 2 * t)) / 1.35
            data.putShort((v * env * att * vol * 32767).toInt().toShort())
        }
        val pcm = data.array()
        val out = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray())
        out.putInt(36 + pcm.size)
        out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray())
        out.putInt(16)
        out.putShort(1.toShort())
        out.putShort(1.toShort())
        out.putInt(sr)
        out.putInt(sr * 2)
        out.putShort(2.toShort())
        out.putShort(16.toShort())
        out.put("data".toByteArray())
        out.putInt(pcm.size)
        out.put(pcm)
        return out.array()
    }

    private fun click(fn: Boolean) {
        if (!soundOn) return
        sp?.play(if (fn) sFn else sKey, 0.6f, 0.6f, 1, 0, 1f)
    }

    // ---------------------------------------------------------------
    // emoji keyboard (long-press the key left of the space bar)
    private val emojiCats = listOf(
        "🕘" to "",
        "😀" to "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👿 👹 👺 🤡 💩 👻 💀 👽 👾 🤖",
        "👋" to "👋 🤚 ✋ 🖖 👌 🤏 ✌ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍ 💅 🤳 💪 🦵 🦶 👂 👃 🧠 👀 👅 👄 💋 👶 👦 👧 👨 👩 👴 👵 🙋 🙆 🙅 🤦 🤷 💃 🕺 🚶 🏃 👪 💑 💏",
        "❤" to "❤ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 💕 💞 💓 💗 💖 💘 💝 💟 ⭐ 🌟 ✨ ⚡ 🔥 💥 💫 💦 💨 ✔ ✅ ❌ ❎ ➕ ➖ ➗ ❓ ❗ 💯 🔔 🔕 🎵 🎶 ⚠ 🚫 ♻ 🆗 🆒 🆕 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪",
        "🐶" to "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 🐜 🐢 🐍 🦎 🐙 🦑 🦐 🦀 🐡 🐠 🐟 🐬 🐳 🐋 🦈 🐊 🐅 🐆 🦓 🦍 🐘 🦏 🐪 🐫 🦒 🐃 🐂 🐄 🐎 🐖 🐏 🐑 🐐 🦌 🐕 🐩 🐈 🐓 🦃 🐇 🐁 🐀 🌲 🌳 🌴 🌵 🌾 🌿 🍀 🍁 🍂 🍃 🌺 🌻 🌹 🥀 🌷 🌼 🌸 💐 🍄 🌍 🌙 ☀ ⛅ ☁ 🌈 ❄ ⛄ 🌊",
        "🍔" to "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥒 🌽 🥕 🥔 🍠 🥐 🍞 🥖 🥨 🧀 🥚 🍳 🥞 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍙 🍚 🍘 🍥 🍢 🍡 🍧 🍨 🍦 🥧 🧁 🍰 🎂 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🥛 ☕ 🍵 🥤 🍶 🍺 🍻 🥂 🍷 🥃 🍸 🍹",
        "⚽" to "⚽ 🏀 🏈 ⚾ 🥎 🎾 🏐 🏉 🎱 🏓 🏸 🥅 🏒 🏑 🏏 ⛳ 🏹 🎣 🥊 🥋 ⛸ 🛹 🎿 🏂 🤼 🤸 🏇 🧘 🏄 🏊 🚣 🚴 🏆 🥇 🥈 🥉 🏅 🎪 🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 🎲 🎯 🎳 🎮 🎰 🧩",
        "🚗" to "🚗 🚕 🚙 🚌 🚎 🚓 🚑 🚒 🚐 🚚 🚛 🚜 🛵 🚲 🛴 🚨 🚔 🚍 🚘 🚖 ✈ 🚀 🛸 🚁 ⛵ 🚤 🚂 🚆 🚇 🏠 🏡 🏢 🏥 🏦 🏨 🏫 ⛪ 🕌 🕍 🕋 ⛲ ⛺ 🌄 🌅 🌆 🌇 🌉 📱 💻 ⌨ 🖥 📷 📹 📺 📻 ☎ 🔋 🔌 💡 🔦 💰 💳 💎 🔧 🔨 ⚙ 🔒 🔓 🔑 📚 📖 ✏ 📝 📅 📌 📎 ✂ 🎁 🎈 🎉 🎊"
    )

    private fun recentList(): List<String> =
        (prefs.getString("recent", "") ?: "").split(" ").filter { it.isNotEmpty() }

    private fun addRecent(e: String) {
        val l = recentList().toMutableList()
        l.remove(e)
        l.add(0, e)
        prefs.edit().putString("recent", l.take(32).joinToString(" ")).apply()
    }

    private fun openEmoji() {
        emojiOpen = true
        panelOpen = false
        panel.visibility = View.GONE
        keys.visibility = View.GONE
        emojiPanel.visibility = View.VISIBLE
        emojiCat = if (recentList().isEmpty()) 1 else 0
        buildEmojiTabs()
        buildEmojiGrid()
        updateTransBtn()
    }

    private fun closeEmoji() {
        emojiOpen = false
        emojiPanel.visibility = View.GONE
        keys.visibility = View.VISIBLE
    }

    private fun buildEmojiTabs() {
        emojiTabs.removeAllViews()
        emojiCats.forEachIndexed { idx, cat ->
            val sel = idx == emojiCat
            val b = Button(this).apply {
                text = cat.first
                textSize = 17f
                isAllCaps = false
                setTextColor(cText)
                minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
                setPadding(0, 0, 0, 0)
                stateListAnimator = null
                background = rect(if (sel) cAccent else cFn, 8)
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
                setOnClickListener {
                    click(true)
                    emojiCat = idx
                    buildEmojiTabs()
                    buildEmojiGrid()
                }
            }
            emojiTabs.addView(b)
        }
    }

    private fun buildEmojiGrid() {
        emojiGrid.removeAllViews()
        val list = if (emojiCat == 0) recentList()
        else emojiCats[emojiCat].second.split(" ").filter { it.isNotEmpty() }
        if (list.isEmpty()) {
            emojiGrid.addView(TextView(this).apply {
                text = "এখনো কোনো ইমোজি ব্যবহার করেননি"
                setTextColor(cFnText)
                textSize = 14f
                setPadding(dp(12), dp(24), dp(12), 0)
            })
            return
        }
        for (chunk in list.chunked(8)) {
            val r = row()
            for (e in chunk) r.addView(emojiCell(e))
            repeat(8 - chunk.size) {
                r.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
                })
            }
            emojiGrid.addView(r)
        }
        emojiScroll.scrollTo(0, 0)
    }

    private fun emojiCell(e: String): Button = Button(this).apply {
        text = e
        textSize = 24f
        isAllCaps = false
        setTextColor(cText)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(0, 0, 0, 0)
        stateListAnimator = null
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), rect(cKey, 8))
            addState(intArrayOf(), rect(Color.TRANSPARENT, 8))
        }
        layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            click(false)
            commit(e)
            addRecent(e)
        }
    }

    // ---------------------------------------------------------------
    // helpers
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun label(s: String): String {
        val t = Character.getType(s.codePointAt(0))
        val mark = t == Character.NON_SPACING_MARK.toInt() ||
            t == Character.COMBINING_SPACING_MARK.toInt()
        return if (mark) "◌$s" else s
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun rect(color: Int, radiusDp: Int = 12): GradientDrawable = GradientDrawable().apply {
        if (color == Color.TRANSPARENT) {
            setColor(color)
        } else {
            orientation = GradientDrawable.Orientation.TOP_BOTTOM
            colors = intArrayOf(lighten(color), color)
            setStroke(dp(1), lighten(lighten(color)))
        }
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun lighten(c: Int): Int {
        val f = 0.22f
        val r = Color.red(c) + ((255 - Color.red(c)) * f).toInt()
        val g = Color.green(c) + ((255 - Color.green(c)) * f).toInt()
        val b = Color.blue(c) + ((255 - Color.blue(c)) * f).toInt()
        return Color.rgb(r, g, b)
    }

    private fun bgDrawable(color: Int, radiusDp: Int = 12): StateListDrawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), rect(lighten(color), radiusDp))
            addState(intArrayOf(), rect(color, radiusDp))
        }

    private fun setBg(b: Button, color: Int) {
        b.background = bgDrawable(color)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun repeatKey(label: String, weight: Float, onTick: () -> Unit): Button {
        val b = key(label, weight, 18f, cFn, 34, cFnText, true) {}
        val runner = object : Runnable {
            override fun run() {
                onTick()
                handler.postDelayed(this, 45)
            }
        }
        b.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(50).start()
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    click(true)
                    onTick()
                    handler.postDelayed(runner, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                    handler.removeCallbacks(runner)
                }
            }
            true
        }
        return b
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun key(
        label: String,
        weight: Float = 1f,
        size: Float = 18f,
        bg: Int = cKey,
        h: Int = 34,
        tc: Int = cText,
        fn: Boolean = false,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        textSize = size
        isAllCaps = false
        setTextColor(tc)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(dp(4), 0, dp(4), 0)
        stateListAnimator = null
        background = bgDrawable(bg)
        layoutParams = LinearLayout.LayoutParams(0, dp(h), weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(50).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
            }
            false
        }
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            click(fn)
            onClick()
        }
    }
}
