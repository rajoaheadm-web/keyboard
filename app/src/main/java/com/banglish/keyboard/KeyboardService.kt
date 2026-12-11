package com.banglish.keyboard

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

class KeyboardService : InputMethodService() {

    private var bangla = false
    private var shift = false
    private lateinit var keys: LinearLayout

    private val enRows = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val bnRows = listOf(
        listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০"),
        listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ"),
        listOf("ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন"),
        listOf("প", "ফ", "ব", "ভ", "ম", "য", "র", "ল", "শ", "ষ"),
        listOf("স", "হ", "\u09DC", "\u09DD", "\u09DF", "ৎ", "ং", "ঃ", "ঁ", "্"),
        listOf("অ", "আ", "ই", "ঈ", "উ", "ঊ", "ঋ", "এ", "ঐ", "ও", "ঔ"),
        listOf("া", "ি", "ী", "ু", "ূ", "ৃ", "ে", "ৈ", "ো", "ৌ", "।")
    )

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#202124"))
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }
        val bar = row()
        bar.addView(key("বাংলা→Banglish", 2f, 13f, "#1A73E8") { convert(true) })
        bar.addView(key("Banglish→বাংলা", 2f, 13f, "#1A73E8") { convert(false) })
        bar.addView(key("Translate", 1.5f, 13f, "#5F6368") {
            Toast.makeText(this, "Translate পরের ধাপে যোগ হবে", Toast.LENGTH_SHORT).show()
        })
        root.addView(bar)

        keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(keys)
        render()
        return root
    }

    private fun render() {
        keys.removeAllViews()
        if (bangla) {
            for (r in bnRows) {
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
        bottom.addView(key(if (bangla) "EN" else "বাং", 1.5f) {
            bangla = !bangla; shift = false; render()
        })
        bottom.addView(key(",") { commit(",") })
        bottom.addView(key("space", 5f, 14f) { commit(" ") })
        bottom.addView(key(".") { commit(".") })
        bottom.addView(key("⌫", 1.5f) { backspace() })
        bottom.addView(key("⏎", 1.5f) { enter() })
        keys.addView(bottom)
    }

    // ---------- typing ----------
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

    // ---------- convert whole text box ----------
    private fun convert(toEnglish: Boolean) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
        val full = before + after
        if (full.isEmpty()) {
            Toast.makeText(this, "আগে কিছু লিখুন", Toast.LENGTH_SHORT).show()
            return
        }
        val result = if (toEnglish) Transliterator.toBanglish(full) else Transliterator.toBangla(full)
        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length, after.length)
        ic.commitText(result, 1)
        ic.endBatchEdit()
    }

    // ---------- helpers ----------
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

    private fun key(
        label: String,
        weight: Float = 1f,
        size: Float = 18f,
        bg: String = "#3C4043",
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        textSize = size
        isAllCaps = false
        setTextColor(Color.WHITE)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(0, 0, 0, 0)
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bg))
            cornerRadius = dp(6).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(0, dp(46), weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }
}
