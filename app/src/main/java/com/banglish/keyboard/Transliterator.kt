package com.banglish.keyboard

object Transliterator {

    // ---------- বাংলা -> Banglish ----------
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

    private class Unit(
        val base: String,
        val vowel: String?,
        val noInherent: Boolean,
        val ya: Boolean = false
    ) {
        var suffix = ""
    }

    private fun normalize(t: String): String = t
        .replace("\u09AF\u09BC", "\u09DF")
        .replace("\u09A1\u09BC", "\u09DC")
        .replace("\u09A2\u09BC", "\u09DD")
        .replace("\u09C7\u09BE", "\u09CB")
        .replace("\u09C7\u09D7", "\u09CC")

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
        val units = ArrayList<Unit>()
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val cons = consMap[c]
            if (cons != null) {
                val sb = StringBuilder(cons)
                var last: String = cons
                var ya = false
                i++
                while (i + 1 < w.length && w[i] == '\u09CD' && consMap.containsKey(w[i + 1])) {
                    val n = w[i + 1]
                    if (n == '\u09AF') {
                        sb.append(last)      // য-ফলা doubles the consonant: ত্য -> tt
                        ya = true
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
                units.add(Unit(sb.toString(), vowel, noInh, ya))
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
                    val nextExplicit = k + 1 < units.size && units[k + 1].vowel != null
                    if (!isLast && (k == 0 || !nextExplicit)) out.append('o')
                }
            }
            out.append(u.suffix)
        }
        return out.toString()
    }

    // ---------- Banglish -> বাংলা ----------
    private val consonants = listOf(
        "chh" to "ছ", "ng" to "ঙ",
        "Th" to "ঠ", "Dh" to "ঢ", "kh" to "খ", "gh" to "ঘ", "ch" to "ছ", "jh" to "ঝ",
        "th" to "থ", "dh" to "ধ", "ph" to "ফ", "bh" to "ভ", "sh" to "শ",
        "T" to "ট", "D" to "ড", "N" to "ণ",
        "k" to "ক", "g" to "গ", "c" to "চ", "j" to "জ", "t" to "ত", "d" to "দ",
        "n" to "ন", "p" to "প", "f" to "ফ", "b" to "ব", "v" to "ভ", "m" to "ম",
        "y" to "\u09DF", "r" to "র", "l" to "ল", "s" to "স", "h" to "হ",
        "z" to "জ", "q" to "ক"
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

    fun toBangla(s: String): String {
        val out = StringBuilder()
        var i = 0
        var afterCons = false
        while (i < s.length) {
            val c = s[i]
            if (c.code > 127 || !c.isLetter()) {
                out.append(c); afterCons = false; i++; continue
            }
            val seg = s.substring(i, minOf(i + 3, s.length))
            val n = if (seg[0] in "TDN") seg[0] + seg.substring(1).lowercase() else seg.lowercase()

            // "ng" before a consonant or at word end => ং
            if (n.startsWith("ng")) {
                val nxt = s.getOrNull(i + 2)?.lowercaseChar()
                if (nxt == null || nxt !in "aeiou") {
                    out.append("ং"); afterCons = false; i += 2; continue
                }
            }
            val vow = vowelTokens.firstOrNull { n.startsWith(it) }
            if (vow != null) {
                out.append(if (afterCons) signs[vow] else independent[vow])
                afterCons = false
                i += vow.length
                continue
            }
            val con = consonants.firstOrNull { n.startsWith(it.first) }
            if (con != null) {
                if (afterCons) out.append('\u09CD')
                out.append(con.second)
                afterCons = true
                i += con.first.length
                continue
            }
            out.append(c); afterCons = false; i++
        }
        return out.toString()
    }
}
