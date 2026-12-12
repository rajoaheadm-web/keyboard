package com.banglish.keyboard

object Transliterator {

    // =====================================================
    //  বাংলা -> Banglish
    // =====================================================
    private val consMap: Map<Char, String> = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng",
        'চ' to "ch", 'ছ' to "chh", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n",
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

    // বাগ ফিক্স: আগে এখানে "ত্ম" -> "ত্ত্ম" রিপ্লেস ছিল। ওটা শব্দ বদলে দিত,
    // তাই ডিকশনারি মিলত না। এখন ওই লাইন নেই; ত্ম নিচে ঠিকভাবে হ্যান্ডেল হয়।
    private fun normalize(t: String): String = t
        .replace("\u200C", "")
        .replace("\u200D", "")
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
                    } else if (n == '\u09AE' && last == "t") {  // ত্ম -> ttm (আত্মা -> attma)
                        sb.append("tm"); last = "m"
                        ya = true                               // স্বর ছাড়া হলে শেষে 'o'
                    } else if (n == '\u099E' && last == "j" && sb.toString().endsWith("j")) { // জ্ঞ -> gy
                        sb.setLength(sb.length - 1); sb.append("gy"); last = "gy"
                        ya = true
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
        "chchh" to "চ্ছ", "cchh" to "চ্ছ", "chch" to "চ্চ", "cch" to "চ্ছ",
        "kkh" to "ক্ষ", "ksh" to "ক্ষ", "gy" to "জ্ঞ", "chh" to "ছ", "ng" to "ঙ",
        "Th" to "ঠ", "Dh" to "ঢ", "kh" to "খ", "gh" to "ঘ", "ch" to "চ", "jh" to "ঝ",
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
        "atmobishwas" to "আত্মবিশ্বাস",
        "atmabishwas" to "আত্মবিশ্বাস",
        "atmbishwas" to "আত্মবিশ্বাস",
        "attmbishwas" to "আত্মবিশ্বাস",
        "attmobishwashi" to "আত্মবিশ্বাসী",
        "attmobishwasi" to "আত্মবিশ্বাসী",
        "attmoshomman" to "আত্মসম্মান",
        "attmosmman" to "আত্মসম্মান",
        "attmohatta" to "আত্মহত্যা",
        "attma" to "আত্মা"
    )

    // ---------- শব্দতালিকা থেকে স্বয়ংক্রিয় ডিকশনারি ----------
    // WordList-এর প্রতিটি বাংলা শব্দকে toBanglish() দিয়ে Banglish বানিয়ে উল্টো ম্যাপ তৈরি হয়।
    // ফলে বাংলা -> Banglish -> বাংলা সবসময় একই শব্দে ফেরে।
    private val wordList: List<String> by lazy {
        WordList.RAW.split(Regex("\\s+")).filter { it.isNotEmpty() }.map { normalize(it) }.distinct()
    }
    private val exactRev: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        for (w in wordList) m.putIfAbsent(toBanglish(w).lowercase(), w)
        m
    }
    private val fuzzyRev: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        for (w in wordList) m.putIfAbsent(fuzzyKey(toBanglish(w)), w)
        m
    }

    // বানানের ভিন্নতা (bhalo/valo, shundor/sundor, dhonnobad/dhonnobaad) এক করে ফেলে
    private fun fuzzyKey(s: String): String {
        var t = s.lowercase()
        for ((a, b) in listOf(
            "chh" to "ch", "ee" to "i", "oo" to "u", "bh" to "v", "ph" to "f",
            "sh" to "s", "z" to "j", "q" to "k", "w" to "v", "y" to ""
        )) t = t.replace(a, b)
        t = Regex("([aeiu])\\1+").replace(t) { it.groupValues[1] }   // aa -> a
        return t.replace("o", "u").replace("e", "i")                   // o/u, e/i একই ধরা
    }

    private fun lookupWord(lower: String): String? {
        exactRev[lower]?.let { return it }
        if (lower.length >= 3) fuzzyRev[fuzzyKey(lower)]?.let { return it }
        return null
    }

    // ক্রিয়ার রূপে (বলতে, জানতে, বললাম, বলল...) দুই ব্যঞ্জনের মাঝখানে যুক্তাক্ষর হয় না।
    // শব্দের বাকি অংশ ক্রিয়ার প্রত্যয় হলে যুক্তাক্ষর বানানো হবে না।
    private val verbTail = Regex("^(e|ei|en|ilam|am|e?chh?(i|e|o|en|is|ish|ilam)?)$")
    private val verbTailL = Regex("^(am|e|en|o|ei|ish|i|ilam|e?chh?(i|e|o|en|is)?)$")

    private fun verbBoundary(a: String, b: String, rest: String): Boolean {
        if (b == "t" && a != "t") return rest.isNotEmpty() && rest.matches(verbTail)
        if (a == "l" && b == "l") return rest.matches(verbTailL)
        return false
    }

    private fun isConj(a: String, b: String): Boolean =
        b == "r" || a == b || conjPairs.contains("$a+$b")

    private fun sentenceStart(s: String, idx: Int): Boolean {
        var j = idx - 1
        while (j >= 0 && (s[j] == ' ' || s[j] == '\t')) j--
        return j < 0 || s[j] in ".!?\n\r\u0964"
    }

    fun toBangla(s: String): String {
        val cleanedInput = s.replace("\u200C", "").replace("\u200D", "")
        val converted = Regex("[A-Za-z]+").replace(cleanedInput) { m ->
            val w = m.value
            val lower = w.lowercase()
            dict[lower]?.let { return@replace normalize(it) }

            val keep = w.length >= 2 && (
                w.all { it.isUpperCase() } ||
                    (!sentenceStart(cleanedInput, m.range.first) && w[0].isUpperCase() &&
                        w.drop(1).all { it.isLowerCase() })
                )
            if (keep) w else (lookupWord(lower) ?: convertRun(w))
        }
        // বাংলা অক্ষরের পরে বাক্যের শেষের "." হলে দাঁড়ি (।) বসাও
        return Regex("(?<=[\\u0980-\\u09FF])\\.(?=\\s|$)").replace(converted, "\u0964")
    }

    private fun convertRun(w: String): String {
        val out = StringBuilder()
        var i = 0
        var state = 0          // 0 = none/vowel, 1 = after consonant, 2 = after consonant + inherent 'o'
        var prev = ""
        var lc = false         // last consonant was part of a conjunct
        while (i < w.length) {
            val seg = w.substring(i, minOf(i + 5, w.length))
            val n = if (seg[0] in "TDN") seg[0] + seg.substring(1).lowercase() else seg.lowercase()

            if (n.startsWith("ng")) {
                val nx = w.getOrNull(i + 2)?.lowercaseChar()
                if (nx == null || nx !in "aeiou") {
                    out.append("ং"); state = 0; i += 2; continue
                }
            }

            // ttm -> ত্ম (attmobishwas -> আত্মবিশ্বাস)
            if (n.startsWith("ttm")) {
                out.append("ত্ম")
                lc = true; prev = "m"; state = 1; i += 3
                continue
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
                // 'w' ব্যঞ্জনের পরপরই এলে ব-ফলা (shw -> শ্ব)
                val restAfter = w.substring(i + con.first.length).lowercase()
                if (state == 1 && ((isConj(prev, con.first) && !verbBoundary(prev, con.first, restAfter)) || con.first == "w")) {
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

/**
 * সাধারণ বাংলা শব্দের তালিকা।
 * Transliterator এখান থেকে নিজে নিজে Banglish -> বাংলা ডিকশনারি বানায়,
 * তাই এখানে শব্দ যোগ করলেই দুই দিকেই ঠিক রূপান্তর হবে (আলাদা করে Banglish লিখতে হয় না)।
 *
 * নিয়ম:
 *  - শব্দ স্পেস/নতুন লাইন দিয়ে আলাদা।
 *  - একই Banglish দুই শব্দের হলে (যেমন কি/কী) যেটা আগে আছে সেটা জিতবে।
 */
object WordList {
    val RAW: String = """
কি পরে আমি তুমি সে আপনি আমরা তোমরা তারা আপনারা
এই ওই সেই এটা ওটা সেটা কে কী কেন কোথায়
কখন কিভাবে কত কোন কোনো আমার তোমার তার আপনার আমাদের
তোমাদের তাদের আপনাদের আমাকে তোমাকে তাকে আপনাকে আমায় তোমায় ভালো
খারাপ সুন্দর বড় ছোট নতুন পুরনো ভাল মন্দ সত্য মিথ্যা
সহজ কঠিন দ্রুত ধীরে অনেক কম বেশি সব সবাই কিছু
কিছুই আছি আছো আছে আছেন ছিলাম ছিলে ছিল হব হবে
হয় হয়েছে হচ্ছে হলো হল করি করো করে করেন করছি
করছে করবো করব করেছি করেছে করেছিলাম যাই যাও যায় যাচ্ছি
যাচ্ছে যাবো যাব গিয়েছি গিয়েছে গেলাম গেল আসি আসো আসে
আসছি আসছে আসবো আসব এসেছি এসেছে এলাম এলো খাই খাও
খায় খাচ্ছি খেয়েছি খেলাম দেখি দেখো দেখে দেখছি দেখেছি দেখলাম
বলি বলো বলে বলছি বলেছি বললাম শুনি শুনো শুনে শুনছি
শুনেছি লিখি লিখো লিখে লিখছি পড়ি পড়ো পড়ে পড়ছি পড়েছি
জানি জানো জানে জানতাম জানবো বুঝি বুঝো বুঝে বুঝছি বুঝেছি
চাই চাও চায় চাইছি পারি পারো পারে পারবো পারব পারছি
দিই দাও দেয় দিচ্ছি দিয়েছি দিলাম নিই নাও নেয় নিচ্ছি
নিয়েছি নিলাম ধন্যবাদ শুভেচ্ছা স্বাগতম নমস্কার সালাম অভিনন্দন দুঃখিত মাফ
ক্ষমা অনুরোধ দয়া অনুগ্রহ প্রিয় প্রিয়জন বাংলা বাংলাদেশ ঢাকা চট্টগ্রাম
সিলেট রাজশাহী খুলনা বরিশাল রংপুর ময়মনসিংহ কুমিল্লা ভারত পাকিস্তান আমেরিকা
ইংরেজি ইংল্যান্ড মা বাবা ভাই বোন দাদা দাদি নানা নানি
চাচা চাচি মামা মামি খালা ফুফু স্বামী স্ত্রী ছেলে মেয়ে
বন্ধু বান্ধবী শিক্ষক ছাত্র ছাত্রী আত্মবিশ্বাস আত্মবিশ্বাসী আত্মসম্মান আত্মহত্যা আত্মা
আত্মীয় বিশ্বাস বিশ্ব বিশ্বস্ত স্বাধীন স্বাধীনতা স্বপ্ন স্বর স্বভাব স্বাস্থ্য
স্বাভাবিক শব্দ বাক্য অক্ষর বর্ণ ভাষা কথা গল্প কবিতা গান
সুর ছবি বই খাতা কলম পেন্সিল কাগজ পাতা পদ্মা মেঘনা
যমুনা নদী নদীর পদ্ম শাপলা গোলাপ ফুল ফল গাছ আকাশ
বাতাস মাটি পানি জল আগুন সূর্য চাঁদ রাত দিন সকাল
বিকাল সন্ধ্যা দুপুর বিদ্যালয় বিদ্যা বিদ্যুৎ বিজ্ঞান গণিত ইতিহাস ভূগোল
সমাজ অর্থ অর্থনীতি রাজনীতি সংস্কৃতি সাহিত্য শিক্ষা পরীক্ষা ফলাফল সময়
বছর মাস সপ্তাহ ঘণ্টা মিনিট সেকেন্ড আজ কাল আগামীকাল গতকাল
এখন তখন আগে সবসময় কখনো কখনও এক দুই তিন চার
পাঁচ ছয় সাত আট নয় দশ এগারো বারো তেরো চৌদ্দ
পনেরো ষোলো সতেরো আঠারো উনিশ বিশ ত্রিশ চল্লিশ পঞ্চাশ ষাট
সত্তর আশি নব্বই একশ হাজার লক্ষ কোটি টাকা পয়সা দাম
মূল্য বাজার দোকান কেনা বেচা ব্যবসা চাকরি কাজ অফিস কর্ম
পেশা বাড়ি ঘর রান্নাঘর বারান্দা দরজা জানালা রাস্তা শহর গ্রাম
দেশ পৃথিবী ভাত ডাল মাছ মাংস সবজি তরকারি রুটি পরোটা
চা কফি দুধ চিনি লবণ মরিচ তেল ডিম মিষ্টি ফলমূল
আম কলা আপেল কমলা আঙুর শরীর মাথা চোখ কান নাক
মুখ হাত পা পেট বুক পিঠ হৃদয় মন প্রাণ জীবন
মৃত্যু অসুখ ওষুধ ডাক্তার হাসপাতাল ভালোবাসা ভালোবাসি প্রেম মায়া স্নেহ
শ্রদ্ধা সম্মান ঘৃণা রাগ দুঃখ কষ্ট সুখ আনন্দ হাসি কান্না
ভয় সাহস চিন্তা আশা হ্যাঁ না ঠিক ভুল দরকার প্রয়োজন
সমস্যা সমাধান উত্তর প্রশ্ন সাহায্য সাহায্যকারী মোবাইল ফোন কম্পিউটার ইন্টারনেট
কিবোর্ড অ্যাপ স্ক্রিন বাটন মেসেজ ইমেইল পাসওয়ার্ড অ্যাকাউন্ট আল্লাহ ঈশ্বর
ভগবান নামাজ রোজা ঈদ পূজা ধর্ম মসজিদ মন্দির গির্জা তবে
কিন্তু এবং অথবা অথচ যদি তাহলে কারণ তাই যেহেতু সুতরাং
অতএব বরং শুধু শুধুমাত্র ছাড়া সাথে সঙ্গে জন্য থেকে পর্যন্ত
মধ্যে ভিতরে বাইরে উপর নিচে পাশে সামনে পিছনে উচ্চারণ ট্রান্সলেট
অনুবাদ রূপান্তর লেখা পড়া শেখা শেখানো ব্যবহার ব্যবহারকারী পরিবর্তন সংরক্ষণ
মুছে ফেলা খোঁজা শ্রেষ্ঠ শ্রম শ্রী শান্তি শক্তি সফল সফলতা
ব্যর্থ চেষ্টা পরিশ্রম লক্ষ্য উদ্দেশ্য ইচ্ছা বন্ধ খোলা চালু শুরু
শেষ সম্পূর্ণ অসম্পূর্ণ বিরাট বিশাল গভীর উঁচু নিচু লম্বা খাটো
মোটা চিকন কৃষক কৃষি ফসল ধান গম পাট চাষ জমি
রবীন্দ্রনাথ নজরুল জীবনানন্দ বঙ্গবন্ধু শেখ মুজিবুর রহমান সম্পর্ক সম্পদ সম্ভব
অসম্ভব সম্মতি সম্প্রদায় সম্পাদক সম্পাদনা প্রথম দ্বিতীয় তৃতীয় চতুর্থ পঞ্চম
প্রকৃতি প্রকাশ প্রচার প্রতি প্রতিদিন প্রতিটি প্রস্তুত প্রশংসা বিক্রি ক্রয়
ক্রেতা বিক্রেতা মূল্যবান গুরুত্বপূর্ণ গুরুত্ব উন্নতি অবনতি উপস্থিত অনুপস্থিত উদাহরণ
উপায় উপকার অপকার নিশ্চয় নিশ্চিত সন্দেহ অবশ্যই অবশ্য হয়তো সম্ভবত
কেমন
মানুষ মানুষের মানবিক মানব দুনিয়া প্রযুক্তি বিশ্ববিদ্যালয় ছাত্রছাত্রী অভিজ্ঞতা মন্ত্রী
মন্ত্রণালয় রাষ্ট্র রাষ্ট্রপতি বৃষ্টি কৃতজ্ঞ কৃতজ্ঞতা জ্ঞান জ্ঞানী সংখ্যা সংখ্যক
সরকার প্রধানমন্ত্রী নির্বাচন ভোট দল নেতা জনগণ জনতা আইন আদালত
বিচার ন্যায় অন্যায় অধিকার দায়িত্ব কর্তব্য নাগরিক নাগরিকত্ব আজকে কালকে
পরশু গত আগামী সোমবার মঙ্গলবার বুধবার বৃহস্পতিবার শুক্রবার শনিবার রবিবার
জানুয়ারি ফেব্রুয়ারি মার্চ এপ্রিল মে জুন জুলাই আগস্ট সেপ্টেম্বর অক্টোবর
নভেম্বর ডিসেম্বর গ্রীষ্ম বর্ষা শরৎ হেমন্ত শীত বসন্ত ঋতু গরম
ঠান্ডা ঝড় বন্যা কুয়াশা রোদ মেঘ নাম ঠিকানা বয়স জন্ম
জন্মদিন বিয়ে বিবাহ পরিবার আত্মীয়স্বজন প্রতিবেশী অতিথি মেহমান স্কুল কলেজ
মাদ্রাসা ক্লাস শ্রেণী পাঠ পাঠ্যবই অধ্যায় প্রশ্নপত্র নম্বর সনদ সার্টিফিকেট
ডিগ্রি গাড়ি বাস ট্রেন রিকশা নৌকা জাহাজ বিমান সাইকেল মোটরসাইকেল
টিকিট ভাড়া যাত্রী যাত্রা ভ্রমণ সফর কাপড় জামা শার্ট প্যান্ট
শাড়ি লুঙ্গি জুতা টুপি চশমা ঘড়ি ব্যাগ রং লাল নীল
সবুজ হলুদ কালো সাদা বেগুনি গোলাপি ধূসর বাদামি দক্ষিণ পূর্ব
পশ্চিম ডান বাম মাঝে কাছে দূরে এখানে সেখানে কোথাও আসলে
সত্যিই আসলেই প্রায় খুব বেশ একদম মোটেই মোটামুটি যথেষ্ট পর্যাপ্ত
মুখ্য প্রধান মূল বিশেষ সাধারণ অসাধারণ বিখ্যাত পরিচিত অপরিচিত চিঠি
খবর সংবাদ পত্রিকা টেলিভিশন রেডিও সিনেমা নাটক অভিনেতা অভিনেত্রী শিল্পী
গায়ক লেখক কবি খেলা ক্রিকেট ফুটবল খেলোয়াড় জয় পরাজয় হার
জিত রোগী চিকিৎসা চিকিৎসক নার্স জ্বর সর্দি কাশি ব্যথা যন্ত্রণা
আঘাত রক্ত আকাশি সমুদ্র পাহাড় বন জঙ্গল পাখি পশু কুকুর
বিড়াল গরু ছাগল হাঁস মুরগি বাঘ হাতি সিংহ ঘোড়া তাড়াতাড়ি
তাড়া অপেক্ষা অপেক্ষায় দাঁড়াও বসো ওঠো শোনো থামো চলো এসো
বাহ বাহ্ আহা ইস উফ ওহ হায় শোন দেখ স্যার
ম্যাডাম ভাইয়া আপু আপা ভাবি দোস্ত বন্ধুরা ঠিকই ঠিকমতো একসাথে
একটি একটা দুটি দুটো তিনটি কয়েকটি অনেকগুলো সবগুলো বলা কথোপকথন
আলোচনা বিতর্ক মতামত পরামর্শ নির্দেশ নির্দেশনা তথ্য সংবাদদাতা ধৈর্য সহ্য
সহনশীল ক্ষমতা সামর্থ্য যোগ্যতা দক্ষতা অভিজ্ঞ প্রশিক্ষণ দায়ী কারণে ফলে
সেজন্য এজন্য কীভাবে কোনদিন যেকোনো অফিসার ম্যানেজার ইঞ্জিনিয়ার উকিল ব্যবসায়ী
শ্রমিক ইসলাম মুসলিম হিন্দু বৌদ্ধ খ্রিষ্টান কোরআন হাদিস দোয়া ইবাদত
ফেসবুক হোয়াটসঅ্যাপ ইউটিউব গুগল ভিডিও অডিও ফাইল ফোল্ডার ডাউনলোড আপলোড
সেটিংস পরিষ্কার পরিচ্ছন্ন নোংরা সাজানো গোছানো ব্যস্ত অলস পরিশ্রমী মুক্তি
বিজয় একুশ আন্দোলন শহীদ মুক্তিযুদ্ধ মুক্তিযোদ্ধা কৃতি সৃষ্টি স্রষ্টা দৃষ্টি
দৃশ্য ঋণ ঋষি অতৃপ্ত তৃপ্তি তৃষ্ণা উৎসব উৎপাদন উৎসাহ উত্তম
উত্তরণ ছাড়পত্র লড়াই সংগ্রাম প্রতিবাদ প্রতিরোধ প্রতিযোগিতা প্রতিযোগী সংগীত সঙ্গীত
সংস্কার সংসার সংযোগ সংযুক্ত সংকট সংক্রান্ত দুঃসময় দুঃসাহস নিঃসন্দেহে নিঃশব্দ
নিঃস্বার্থ অতঃপর কাঁদা বাঁধা হাঁটা মাঁছি আঁকা ধাঁধা
যাইতেছি যাইতেছে যাইতেছেন যাইতেছিলাম যাবেন যেতে যেতেছি যাওয়া যেমন যেখানে যখন যত যার যাকে যারা যিনি যে মস্তিষ্ক উঠতেছি উঠো উঠে উঠেছি পড়তেছি পড়তে পড়েছিলাম চলতে চললাম বলল বললে খেললাম খেলতেছি খেলতে বলতেছি করতেছি দেখতেছি শুনতেছি আসতেছি যাচ্ছিলাম করতেছিলাম বলতেছিলাম লিখতেছিলাম ছেলেরা ছোটো ছাতা ছুটি ছুরি চাল চুল চাপ
ছোটবেলা বড়বেলা ছোটভাই বড়ভাই ছোটবোন বড়বোন
"""
}
