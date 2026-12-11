package com.banglish.keyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

class KeyboardService : InputMethodService() {

    private var bangla = false
    private var bnPage = 0          // 0 = ব্যঞ্জন, 1 = স্বর/চিহ্ন
    private var shift = false
    private lateinit var keys: LinearLayout
    private lateinit var micBtn: Button

    // voice
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val voiceLang: String get() = if (bangla) "bn-BD" else "en-US"
    private val handler = Handler(Looper.getMainLooper())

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
    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#202124"))
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }
        val bar = row()
        bar.addView(key("বাংলা→Banglish", 2f, 12f, "#1A73E8", 36) { convert(true) })
        bar.addView(key("Banglish→বাংলা", 2f, 12f, "#1A73E8", 36) { convert(false) })
        micBtn = key("", 1.4f, 12f, "#188038", 36) { toggleVoice() }
        bar.addView(micBtn)
        bar.addView(key("Translate", 1.5f, 12f, "#5F6368", 36) {
            toast("Translate পরের ধাপে যোগ হবে")
        })
        root.addView(bar)

        keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(keys)
        render()
        updateMic()
        return root
    }

    private fun render() {
        keys.removeAllViews()
        if (bangla) {
            val rows = if (bnPage == 0) bnConsonants else bnVowels
            for (r in rows) {
                val row = row()
                for (s in r) row.addView(key(label(s)) { commit(s) })
                keys.addView(row)
            }
        } else {
            enRows.forEachIndexed { idx, r ->
                val row = row()
                if (idx == 3) {
                    row.addView(key("⇧", 1.5f, bg = if (shift) "#8AB4F8" else "#3C4043") {
                        shift = !shift; render()
                    })
                }
                for (c in r) {
                    val ch = if (shift && idx > 0) c.uppercaseChar() else c
                    row.addView(key(ch.toString()) {
                        commit(ch.toString())
                        if (shift) { shift = false; render() }
                    })
                }
                keys.addView(row)
            }
        }

        val bottom = row()
        bottom.addView(key(if (bangla) "EN" else "বাং", 1.4f) {
            bangla = !bangla; shift = false; render()
        })
        if (bangla) {
            bottom.addView(key(if (bnPage == 0) "অআ" else "কখ", 1.4f, 15f) {
                bnPage = if (bnPage == 0) 1 else 0; render()
            })
        } else {
            bottom.addView(key(",") { commit(",") })
        }
        bottom.addView(key(if (bangla) "বাংলা" else "English", 4f, 14f) { commit(" ") })
        bottom.addView(key(".") { commit(".") })
        bottom.addView(repeatKey("⌫", 1.4f) { backspace() })
        bottom.addView(key("⏎", 1.4f) { enter() })
        keys.addView(bottom)
        updateMic()
    }

    // ---------------------------------------------------------------
    // typing
    private fun commit(s: String) {
        currentInputConnection?.commitText(s, 1)
    }

    private fun backspace() {
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        if (sel.isNullOrEmpty()) ic.deleteSurroundingText(1, 0) else ic.commitText("", 1)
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
    // voice typing
    private fun toggleVoice() {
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
        setBg(micBtn, if (listening) "#D93025" else "#188038")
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
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        stopVoiceCompletely()
        super.onDestroy()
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

    private fun setBg(b: Button, color: String) {
        b.background = GradientDrawable().apply {
            setColor(Color.parseColor(color))
            cornerRadius = dp(6).toFloat()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun repeatKey(label: String, weight: Float, onTick: () -> Unit): Button {
        val b = key(label, weight) {}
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
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onTick()
                    handler.postDelayed(runner, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    handler.removeCallbacks(runner)
                }
            }
            true
        }
        return b
    }

    private fun key(
        label: String,
        weight: Float = 1f,
        size: Float = 17f,
        bg: String = "#3C4043",
        h: Int = 40,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        textSize = size
        isAllCaps = false
        setTextColor(Color.WHITE)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(0, 0, 0, 0)
        setBg(this, bg)
        layoutParams = LinearLayout.LayoutParams(0, dp(h), weight).apply {
            setMargins(dp(1), dp(1), dp(1), dp(1))
        }
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }
}
