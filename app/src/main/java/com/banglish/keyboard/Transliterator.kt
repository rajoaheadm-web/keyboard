package com.banglish.keyboard

object Transliterator {

    // =====================================================
    //  বাংলা -> Banglish
    // =====================================================
    private val consMap: Map<Char, String> = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng",
        'চ' to "ch", 'ছ' to "ch", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n",
        'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh", 'ণ' to "n",
        'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
        'প' to "p", 'ফ' to "f", 'ব' to "b", 'ভ' to "v", 'ম' to "m",
        'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
        'স' to "s", 'হ' to "h",
        '\u09DC' to "r", '\u09DD' to "rh", '\u09DF' to "y", '\u09CE' to "t"
    )
    private val signMap: Map<Char, String> = mapOf(
        'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u", 'ৃ' to "ri",
        'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou"
    )
    private val indepMap: Map<Char, String> = mapOf(
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u",
        'ঋ' to "ri", 'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou"
    )
    private val markMap: Map<Char, String> = mapOf(
        '\u0982' to "ng", '\u0983' to "h", '\u0981' to "", '\u09BC' to ""
    )

    // বিশেষ শব্দ ম্যাপিং (বাংলা -> Banglish)
    private val bnWordDict: Map<String, String> = mapOf(
        "আত্মবিশ্বাস" to "attmobishwas",
        "আত্মবিশ্বাসী" to "attmobishwashi",
        "আত্মসম্মান" to "attmoshomman",
        "আত্মহত্যা" to "attmohatta",
        "আত্মা" to "attma"
    )

    private class Unit(
        val base: String,
        val vowel: String?,
        val noInherent: Boolean,
        val ya: Boolean = false,
        val conj: Boolean = false
    ) {
        var suffix = ""
    }

    private fun normalize(t: String): String = t
        .replace("\u200C", "")
        .replace("\u200D", "")
        .replace("\u09AF\u09BC", "\u09DF")
        .replace("\u09A1\u09BC", "\u09DC")
        .replace("\u09A2\u09BC", "\u09DD")
        .replace("\u09C7\u09BE", "\u09CB")
        .replace("\u09C7\u09D7", "\u09CC")
        .replace("ত\u09CDম", "ত্ত্ম")

    fun toBanglish(text: String): String {
        val converted = Regex("[\u0980-\u09E3]+").replace(normalize(text)) { convertWord(it.value) }
        val sb = StringBuilder()
        for (c in converted) {
            when {
                c in '\u09E6'..'\u09EF' -> sb.append('0' + (c - '\u09E6'))
                c == '\u0964' -> sb.append('.')
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun convertWord(w: String): String {
        bnWordDict[w]?.let { return it }

        val units = ArrayList<Unit>()
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val cons = consMap[c]
            if (cons != null) {
                val first = units.isEmpty()
                val sb = StringBuilder(cons)
                var last: String = cons
                var ya = false
                var conj = false
                var yaInit = false
                i++
                while (i + 1 < w.length && w[i] == '\u09CD' && consMap.containsKey(w[i + 1])) {
                    val n = w[i + 1]
                    conj = true
                    if (n == '\u09AF') {                          // য-ফলা
                        ya = true
                        if (last == "r") {
                            sb.append("j"); last = "j"          // র্য -> rj
                        } else if (first && sb.toString() == cons) {
                            sb.append("y"); yaInit = true; ya = false   // ব্য -> by
                        } else {
                            sb.append(last)                     // ত্য -> tt
                        }
                    } else if (n == '\u09AC') {                 // ব-ফলা
                        ya = true
                        if (last == "t") {
                            sb.append("t")                      // ত্ব -> tt
                        } else if (first && sb.toString() == cons) {
                            ya = false                          // স্ব at start: silent
                        } else {
                            sb.append("w"); last = "w"
                        }
                    } else if (n == '\u09B7' && last == "k") { // ক্ষ -> kkh
                        sb.append("kh"); last = "kh"
                    } else {
                        last = consMap[n]!!
                        sb.append(last)
                    }
                    i += 2
                }
                var vowel: String? = null
                var noInh = c == '\u09CE'
                if (i < w.length && signMap.containsKey(w[i])) {
                    vowel = signMap[w[i]]
                    i++
                } else if (i < w.length && w[i] == '\u09CD') {
                    noInh = true
                    i++
                }
                if (yaInit && vowel == null) vowel = "a"
                units.add(Unit(sb.toString(), vowel, noInh, ya, conj))
            } else if (indepMap.containsKey(c)) {
                units.add(Unit("", indepMap[c], true))
                i++
            } else {
                if (units.isEmpty()) units.add(Unit("", null, true))
                units.last().suffix += (markMap[c] ?: "")
                i++
            }
        }

        val out = StringBuilder()
        for ((k, u) in units.withIndex()) {
            out.append(u.base)
            if (u.vowel != null) {
                out.append(u.vowel)
            } else if (!u.noInherent) {
                if (u.ya) {
                    out.append('o')
                } else {
                    val isLast = k == units.size - 1 && u.suffix.isEmpty()
                    if (isLast && u.conj) {
                        out.append('o')                         // শব্দ -> shobdo
                    } else {
                        val nextExplicit = k + 1 < units.size && units[k + 1].vowel != null
                        if (!isLast && (k == 0 || !nextExplicit)) out.append('o')
                    }
                }
            }
            out.append(u.suffix)
        }
        return out.toString()
    }

    // =====================================================
    //  Banglish -> বাংলা
    // =====================================================
    private val rCons = listOf(
        "chchh" to "চ্ছ", "cchh" to "চ্ছ", "chch" to "চ্ছ", "cch" to "চ্ছ",
        "kkh" to "ক্ষ", "ksh" to "ক্ষ", "chh" to "ছ", "ng" to "ঙ",
        "Th" to "ঠ", "Dh" to "ঢ", "kh" to "খ", "gh" to "ঘ", "ch" to "ছ", "jh" to "ঝ",
        "th" to "থ", "dh" to "ধ", "ph" to "ফ", "bh" to "ভ", "sh" to "শ",
        "T" to "ট", "D" to "ড", "N" to "ণ",
        "k" to "ক", "g" to "গ", "c" to "চ", "j" to "জ", "t" to "ত", "d" to "দ", "n" to "ন",
        "p" to "প", "f" to "ফ", "b" to "ব", "v" to "ভ", "m" to "ম", "y" to "Y", "r" to "র",
        "l" to "ল", "s" to "স", "h" to "হ", "z" to "জ", "q" to "ক", "w" to "ব"
    )
    private val vowelTokens = listOf("oi", "ou", "ee", "oo", "a", "e", "i", "o", "u")
    private val independent = mapOf(
        "a" to "আ", "e" to "এ", "i" to "ই", "o" to "ও", "u" to "উ",
        "ee" to "ঈ", "oo" to "ঊ", "oi" to "ঐ", "ou" to "ঔ"
    )
    private val signs = mapOf(
        "a" to "া", "e" to "ে", "i" to "ি", "o" to "ো", "u" to "ু",
        "ee" to "ী", "oo" to "ূ", "oi" to "ৈ", "ou" to "ৌ"
    )
    private val conjPairs = setOf(
        "n+d", "n+t", "n+dh", "n+th", "m+b", "m+p", "s+t", "s+th", "s+k", "s+p",
        "s+n", "s+m", "k+t", "l+p", "l+t", "l+d", "l+m", "n+j", "n+ch",
        "sh+th", "sh+t", "sh+k", "sh+p", "sh+n", "sh+m", "b+d", "g+n", "t+m", "d+m"
    )
    private val dict = mapOf(
        "tomake" to "তোমাকে", "tomar" to "তোমার", "tomra" to "তোমরা",
        "tomader" to "তোমাদের", "tomay" to "তোমায়", "kothay" to "কোথায়",
        "kono" to "কোনো", "ora" to "ওরা", "ota" to "ওটা", "ore" to "ওরে",
        "oke" to "ওকে", "ok" to "ওকে",
        "attmobishwas" to "আত্মবিশ্বাস",
        "atmabishwas" to "আত্মবিশ্বাস",
        "atmbishwas" to "আত্মবিশ্বাস",
        "attmobishwashi" to "আত্মবিশ্বাসী",
        "attmoshomman" to "আত্মসম্মান",
        "attmohatta" to "আত্মহত্যা",
        "attma" to "আত্মা"
    )

    private fun isConj(a: String, b: String): Boolean =
        b == "r" || a == b || conjPairs.contains("$a+$b")

    private fun sentenceStart(s: String, idx: Int): Boolean {
        var j = idx - 1
        while (j >= 0 && (s[j] == ' ' || s[j] == '\t')) j--
        return j < 0 || s[j] in ".!?\n\r\u0964"
    }

    fun toBangla(s: String): String {
        val cleanedInput = s.replace("\u200C", "").replace("\u200D", "")
        return Regex("[A-Za-z]+").replace(cleanedInput) { m ->
            val w = m.value
            val lower = w.lowercase()
            dict[lower]?.let { return@replace it }

            val keep = w.length >= 2 && (
                w.all { it.isUpperCase() } ||
                    (!sentenceStart(cleanedInput, m.range.first) && w[0].isUpperCase() &&
                        w.drop(1).all { it.isLowerCase() })
                )
            if (keep) w else convertRun(w)
        }
    }

    private fun convertRun(w: String): String {
        val out = StringBuilder()
        var i = 0
        var state = 0          // 0 = none/vowel, 1 = after consonant, 2 = after consonant + inherent 'o'
        var prev = ""
        var lc = false         // last consonant was part of a conjunct
        while (i < w.length) {
            val seg = w.substring(i, minOf(i + 4, w.length))
            val n = if (seg[0] in "TDN") seg[0] + seg.substring(1).lowercase() else seg.lowercase()

            if (n.startsWith("ng")) {
                val nx = w.getOrNull(i + 2)?.lowercaseChar()
                if (nx == null || nx !in "aeiou") {
                    out.append("ং"); state = 0; i += 2; continue
                }
            }

            val vow = vowelTokens.firstOrNull { n.startsWith(it) }
            if (vow != null) {
                val len = vow.length
                val atEnd = i + len >= w.length
                if (vow == "o") {
                    if (state == 1) {
                        if (atEnd) {
                            if (!lc) out.append("ো")
                            state = 0
                        } else {
                            state = 2                          // inherent vowel, write nothing
                        }
                    } else if (state == 0 && i == 0) {
                        val nx = w.getOrNull(1)?.lowercaseChar()
                        out.append(if (nx == null || nx == 'y') "ও" else "অ")
                        state = 0
                    } else {
                        out.append("ও"); state = 0
                    }
                } else {
                    out.append(if (state == 1) signs[vow] else independent[vow])
                    state = 0
                }
                i += len
                continue
            }

            val con = rCons.firstOrNull { n.startsWith(it.first) }
            if (con != null) {
                var hs = false
                if (state == 1 && isConj(prev, con.first)) {
                    out.append('\u09CD'); hs = true
                }
                out.append(
                    if (con.second == "Y") (if (i == 0) "য" else "\u09DF") else con.second
                )
                lc = hs || con.second.contains('\u09CD')
                prev = con.first
                state = 1
                i += con.first.length
                continue
            }
            out.append(w[i]); state = 0; i++
        }
        return out.toString()
    }
}
