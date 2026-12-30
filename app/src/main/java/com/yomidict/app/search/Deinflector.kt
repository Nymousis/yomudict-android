package com.yomidict.app.search

/**
 * Compact Japanese deinflector inspired by Yomitan's rule-based deinflector.
 * Maps conjugated surface forms (e.g. 食べさせられなかった, 美しくなかった) back to
 * dictionary forms together with required POS rule flags (v1, v5, vs, vk, adj-i).
 */
object Deinflector {
    const val R_NONE = 0
    const val R_V1 = 1 shl 0
    const val R_V5 = 1 shl 1
    const val R_VS = 1 shl 2
    const val R_VK = 1 shl 3
    const val R_VZ = 1 shl 4
    const val R_ADJ_I = 1 shl 5
    const val R_IRU = 1 shl 6
    const val R_ANY_VERB = R_V1 or R_V5 or R_VS or R_VK or R_VZ

    data class Rule(
        val kanaIn: String,
        val kanaOut: String,
        val rulesIn: Int,
        val rulesOut: Int,
        val reason: String
    )

    data class Candidate(
        val term: String,
        val rules: Int,
        val reasons: List<String>
    )

    fun parseRuleMask(rulesStr: String): Int {
        if (rulesStr.isBlank()) return R_NONE
        var mask = 0
        for (tok in rulesStr.split(' ')) {
            when (tok) {
                "v1" -> mask = mask or R_V1
                "v5" -> mask = mask or R_V5
                "vs" -> mask = mask or R_VS
                "vk" -> mask = mask or R_VK
                "vz" -> mask = mask or R_VZ
                "adj-i" -> mask = mask or R_ADJ_I
                "iru" -> mask = mask or R_IRU
            }
        }
        return mask
    }

    private val RULES: List<Rule> = listOf(
        // Polite / Masu forms (chained)
        Rule("ません", "ます", R_NONE, R_NONE, "polite negative"),
        Rule("ました", "ます", R_NONE, R_NONE, "polite past"),
        Rule("ませんでした", "ます", R_NONE, R_NONE, "polite past negative"),
        Rule("ましょう", "ます", R_NONE, R_NONE, "polite volitional"),
        Rule("まして", "ます", R_NONE, R_NONE, "polite -te"),
        Rule("ます", "る", R_NONE, R_V1, "polite"),
        Rule("います", "う", R_NONE, R_V5, "polite"),
        Rule("きます", "く", R_NONE, R_V5, "polite"),
        Rule("ぎます", "ぐ", R_NONE, R_V5, "polite"),
        Rule("します", "す", R_NONE, R_V5, "polite"),
        Rule("ちます", "つ", R_NONE, R_V5, "polite"),
        Rule("にます", "ぬ", R_NONE, R_V5, "polite"),
        Rule("びます", "ぶ", R_NONE, R_V5, "polite"),
        Rule("みます", "む", R_NONE, R_V5, "polite"),
        Rule("ります", "る", R_NONE, R_V5, "polite"),
        Rule("します", "する", R_NONE, R_VS, "polite"),
        Rule("きます", "くる", R_NONE, R_VK, "polite"),
        Rule("来ます", "来る", R_NONE, R_VK, "polite"),

        // Progressive / -te iru / -teru / -te shimau / -chau
        Rule("ている", "て", R_V1, R_NONE, "progressive"),
        Rule("てる", "て", R_V1, R_NONE, "progressive (casual)"),
        Rule("でいる", "で", R_V1, R_NONE, "progressive"),
        Rule("でる", "で", R_V1, R_NONE, "progressive (casual)"),
        Rule("ておく", "て", R_V5, R_NONE, "preparatory"),
        Rule("とく", "て", R_V5, R_NONE, "preparatory (casual)"),
        Rule("てしまう", "て", R_V5, R_NONE, "completion"),
        Rule("ちゃう", "て", R_V5, R_NONE, "completion (casual)"),
        Rule("じゃう", "で", R_V5, R_NONE, "completion (casual)"),
        Rule("てみる", "て", R_V1, R_NONE, "try"),
        Rule("てくる", "て", R_VK, R_NONE, "-te kuru"),
        Rule("ていく", "て", R_V5, R_NONE, "-te iku"),
        Rule("てください", "て", R_NONE, R_NONE, "request"),
        Rule("でください", "で", R_NONE, R_NONE, "request"),
        Rule("ても", "て", R_NONE, R_NONE, "concessive"),
        Rule("でも", "で", R_NONE, R_NONE, "concessive"),

        // Negative (-nai -> adj-i chain!)
        Rule("ない", "る", R_ADJ_I, R_V1, "negative"),
        Rule("わない", "う", R_ADJ_I, R_V5, "negative"),
        Rule("かない", "く", R_ADJ_I, R_V5, "negative"),
        Rule("がない", "ぐ", R_ADJ_I, R_V5, "negative"),
        Rule("さない", "す", R_ADJ_I, R_V5, "negative"),
        Rule("たない", "つ", R_ADJ_I, R_V5, "negative"),
        Rule("なない", "ぬ", R_ADJ_I, R_V5, "negative"),
        Rule("ばない", "ぶ", R_ADJ_I, R_V5, "negative"),
        Rule("まない", "む", R_ADJ_I, R_V5, "negative"),
        Rule("らない", "る", R_ADJ_I, R_V5, "negative"),
        Rule("しない", "する", R_ADJ_I, R_VS, "negative"),
        Rule("こない", "くる", R_ADJ_I, R_VK, "negative"),
        Rule("来ない", "来る", R_ADJ_I, R_VK, "negative"),
        Rule("ず", "ない", R_NONE, R_ADJ_I, "literary negative"),
        Rule("ずに", "ない", R_NONE, R_ADJ_I, "without doing"),
        Rule("ぬ", "ない", R_NONE, R_ADJ_I, "archaic negative"),
        Rule("ん", "ない", R_NONE, R_ADJ_I, "casual negative"),
        Rule("なきゃ", "ない", R_NONE, R_ADJ_I, "obligation"),
        Rule("なくちゃ", "ない", R_NONE, R_ADJ_I, "obligation"),
        Rule("なければ", "ない", R_NONE, R_ADJ_I, "negative conditional"),

        // Desire (-tai -> adj-i chain)
        Rule("たい", "ます", R_ADJ_I, R_NONE, "desiderative"),
        Rule("すぎる", "ます", R_V1, R_NONE, "excessive"),
        Rule("やすい", "ます", R_ADJ_I, R_NONE, "easy to"),
        Rule("にくい", "ます", R_ADJ_I, R_NONE, "hard to"),
        Rule("ながら", "ます", R_NONE, R_NONE, "while"),
        Rule("なさい", "ます", R_NONE, R_NONE, "polite imperative"),

        // Past (-ta / -da) & -te / -de & -tara / -tari
        Rule("たら", "た", R_NONE, R_NONE, "conditional"),
        Rule("だら", "だ", R_NONE, R_NONE, "conditional"),
        Rule("たり", "た", R_NONE, R_NONE, "-tari"),
        Rule("だり", "だ", R_NONE, R_NONE, "-tari"),
        Rule("た", "る", R_NONE, R_V1, "past"),
        Rule("て", "る", R_NONE, R_V1, "-te"),
        Rule("った", "う", R_NONE, R_V5, "past"),
        Rule("って", "う", R_NONE, R_V5, "-te"),
        Rule("った", "つ", R_NONE, R_V5, "past"),
        Rule("って", "つ", R_NONE, R_V5, "-te"),
        Rule("った", "る", R_NONE, R_V5, "past"),
        Rule("って", "る", R_NONE, R_V5, "-te"),
        Rule("いた", "く", R_NONE, R_V5, "past"),
        Rule("いて", "く", R_NONE, R_V5, "-te"),
        Rule("いった", "いく", R_NONE, R_V5, "past"),
        Rule("いって", "いく", R_NONE, R_V5, "-te"),
        Rule("行った", "行く", R_NONE, R_V5, "past"),
        Rule("行って", "行く", R_NONE, R_V5, "-te"),
        Rule("いだ", "ぐ", R_NONE, R_V5, "past"),
        Rule("いで", "ぐ", R_NONE, R_V5, "-te"),
        Rule("した", "す", R_NONE, R_V5, "past"),
        Rule("して", "す", R_NONE, R_V5, "-te"),
        Rule("んだ", "ぬ", R_NONE, R_V5, "past"),
        Rule("んで", "ぬ", R_NONE, R_V5, "-te"),
        Rule("んだ", "ぶ", R_NONE, R_V5, "past"),
        Rule("んで", "ぶ", R_NONE, R_V5, "-te"),
        Rule("んだ", "む", R_NONE, R_V5, "past"),
        Rule("んで", "む", R_NONE, R_V5, "-te"),
        Rule("した", "する", R_NONE, R_VS, "past"),
        Rule("して", "する", R_NONE, R_VS, "-te"),
        Rule("きた", "くる", R_NONE, R_VK, "past"),
        Rule("きて", "くる", R_NONE, R_VK, "-te"),
        Rule("来た", "来る", R_NONE, R_VK, "past"),
        Rule("来て", "来る", R_NONE, R_VK, "-te"),

        // Passive / Potential / Causative (produce v1 chains!)
        Rule("られる", "る", R_V1, R_V1, "passive/potential"),
        Rule("れる", "る", R_V1, R_V1, "casual potential"),
        Rule("させる", "る", R_V1, R_V1, "causative"),
        Rule("せる", "る", R_V1, R_V1, "causative"),
        Rule("われる", "う", R_V1, R_V5, "passive"),
        Rule("かれる", "く", R_V1, R_V5, "passive"),
        Rule("がれる", "ぐ", R_V1, R_V5, "passive"),
        Rule("される", "す", R_V1, R_V5, "passive"),
        Rule("たれる", "つ", R_V1, R_V5, "passive"),
        Rule("なれる", "ぬ", R_V1, R_V5, "passive"),
        Rule("ばれる", "ぶ", R_V1, R_V5, "passive"),
        Rule("まれる", "む", R_V1, R_V5, "passive"),
        Rule("られる", "る", R_V1, R_V5, "passive"),
        Rule("える", "う", R_V1, R_V5, "potential"),
        Rule("ける", "く", R_V1, R_V5, "potential"),
        Rule("げる", "ぐ", R_V1, R_V5, "potential"),
        Rule("せる", "す", R_V1, R_V5, "potential"),
        Rule("てる", "つ", R_V1, R_V5, "potential"),
        Rule("ねる", "ぬ", R_V1, R_V5, "potential"),
        Rule("べる", "ぶ", R_V1, R_V5, "potential"),
        Rule("める", "む", R_V1, R_V5, "potential"),
        Rule("れる", "る", R_V1, R_V5, "potential"),
        Rule("わせる", "う", R_V1, R_V5, "causative"),
        Rule("かせる", "く", R_V1, R_V5, "causative"),
        Rule("がせる", "ぐ", R_V1, R_V5, "causative"),
        Rule("させる", "す", R_V1, R_V5, "causative"),
        Rule("たせる", "つ", R_V1, R_V5, "causative"),
        Rule("なせる", "ぬ", R_V1, R_V5, "causative"),
        Rule("ばせる", "ぶ", R_V1, R_V5, "causative"),
        Rule("ませる", "む", R_V1, R_V5, "causative"),
        Rule("らせる", "る", R_V1, R_V5, "causative"),
        Rule("される", "する", R_V1, R_VS, "passive"),
        Rule("させる", "する", R_V1, R_VS, "causative"),
        Rule("できる", "する", R_V1, R_VS, "potential"),
        Rule("こられる", "くる", R_V1, R_VK, "passive/potential"),
        Rule("来られる", "来る", R_V1, R_VK, "passive/potential"),
        Rule("こさせる", "くる", R_V1, R_VK, "causative"),
        Rule("来させる", "来る", R_V1, R_VK, "causative"),

        // Conditional (-ba) & Volitional (-ou / -you) & Imperative
        Rule("れば", "る", R_NONE, R_V1, "conditional"),
        Rule("えば", "う", R_NONE, R_V5, "conditional"),
        Rule("けば", "く", R_NONE, R_V5, "conditional"),
        Rule("げば", "ぐ", R_NONE, R_V5, "conditional"),
        Rule("せば", "す", R_NONE, R_V5, "conditional"),
        Rule("てば", "つ", R_NONE, R_V5, "conditional"),
        Rule("ねば", "ぬ", R_NONE, R_V5, "conditional"),
        Rule("べば", "ぶ", R_NONE, R_V5, "conditional"),
        Rule("めば", "む", R_NONE, R_V5, "conditional"),
        Rule("れば", "る", R_NONE, R_V5, "conditional"),
        Rule("すれば", "する", R_NONE, R_VS, "conditional"),
        Rule("くれば", "くる", R_NONE, R_VK, "conditional"),
        Rule("来れば", "来る", R_NONE, R_VK, "conditional"),
        Rule("よう", "る", R_NONE, R_V1, "volitional"),
        Rule("おう", "う", R_NONE, R_V5, "volitional"),
        Rule("こう", "く", R_NONE, R_V5, "volitional"),
        Rule("ごう", "ぐ", R_NONE, R_V5, "volitional"),
        Rule("そう", "す", R_NONE, R_V5, "volitional"),
        Rule("とう", "つ", R_NONE, R_V5, "volitional"),
        Rule("のう", "ぬ", R_NONE, R_V5, "volitional"),
        Rule("ぼう", "ぶ", R_NONE, R_V5, "volitional"),
        Rule("もう", "む", R_NONE, R_V5, "volitional"),
        Rule("ろう", "る", R_NONE, R_V5, "volitional"),
        Rule("しよう", "する", R_NONE, R_VS, "volitional"),
        Rule("こよう", "くる", R_NONE, R_VK, "volitional"),
        Rule("来よう", "来る", R_NONE, R_VK, "volitional"),
        Rule("ろ", "る", R_NONE, R_V1, "imperative"),
        Rule("よ", "る", R_NONE, R_V1, "imperative"),
        Rule("しろ", "する", R_NONE, R_VS, "imperative"),
        Rule("せよ", "する", R_NONE, R_VS, "imperative"),
        Rule("こい", "くる", R_NONE, R_VK, "imperative"),
        Rule("来い", "来る", R_NONE, R_VK, "imperative"),

        // i-adjectives
        Rule("く", "い", R_NONE, R_ADJ_I, "adverbial"),
        Rule("くて", "い", R_NONE, R_ADJ_I, "-te"),
        Rule("かった", "い", R_NONE, R_ADJ_I, "past"),
        Rule("かったら", "い", R_NONE, R_ADJ_I, "conditional"),
        Rule("かったり", "い", R_NONE, R_ADJ_I, "-tari"),
        Rule("くない", "い", R_ADJ_I, R_ADJ_I, "negative"),
        Rule("ければ", "い", R_NONE, R_ADJ_I, "conditional"),
        Rule("さ", "い", R_NONE, R_ADJ_I, "nominalization"),
        Rule("そう", "い", R_NONE, R_ADJ_I, "appearance"),
        Rule("すぎる", "い", R_V1, R_ADJ_I, "excessive"),

        // Copula (です / だ) so でした / だった / ではない never split into で + し + た
        Rule("でした", "です", R_NONE, R_NONE, "polite past"),
        Rule("でしょう", "です", R_NONE, R_NONE, "polite presumptive"),
        Rule("ではありません", "です", R_NONE, R_NONE, "polite negative"),
        Rule("じゃありません", "です", R_NONE, R_NONE, "polite negative"),
        Rule("ではありませんでした", "です", R_NONE, R_NONE, "polite past negative"),
        Rule("じゃありませんでした", "です", R_NONE, R_NONE, "polite past negative"),
        Rule("だった", "だ", R_NONE, R_NONE, "past"),
        Rule("だろう", "だ", R_NONE, R_NONE, "presumptive"),
        Rule("じゃない", "だ", R_ADJ_I, R_NONE, "casual negative"),
        Rule("ではない", "だ", R_ADJ_I, R_NONE, "negative"),
        Rule("じゃなかった", "だ", R_NONE, R_NONE, "casual past negative"),
        Rule("ではなかった", "だ", R_NONE, R_NONE, "past negative")
    )

    fun deinflect(source: String): List<Candidate> {
        val results = ArrayList<Candidate>()
        results.add(Candidate(source, R_NONE, emptyList()))
        val seen = HashSet<String>()
        seen.add("$source|0")

        var i = 0
        while (i < results.size && results.size < 80) {
            val cur = results[i]
            i++
            if (cur.reasons.size >= 5) continue
            for (rule in RULES) {
                if (cur.rules != R_NONE && (cur.rules and rule.rulesIn) == 0) continue
                val allowExact = rule.kanaOut == "です" || rule.kanaOut == "だ"
                if (allowExact) {
                    if (cur.term != rule.kanaIn) continue
                } else {
                    if (cur.term.length <= rule.kanaIn.length) continue
                    if (!cur.term.endsWith(rule.kanaIn)) continue
                }
                val nextTerm = if (allowExact) rule.kanaOut else cur.term.dropLast(rule.kanaIn.length) + rule.kanaOut
                val key = "$nextTerm|${rule.rulesOut}"
                if (seen.add(key)) {
                    results.add(Candidate(nextTerm, rule.rulesOut, listOf(rule.reason) + cur.reasons))
                }
            }
        }
        return results
    }
}
