package jp.noyaku.app.core

/**
 * FAMIC の「作物名」1 項目を構造に分解する。
 *
 * 例:
 *  - 「こまつな」                                         → base=こまつな
 *  - 「野菜類(トマト、ミニトマトを除く)」                  → base=野菜類, 除外=[トマト, ミニトマト]
 *  - 「野菜類(施設栽培、ただし、いちごを除く)」            → base=野菜類, 条件=[施設栽培], 除外=[いちご]
 *  - 「あぶらな科野菜(花蕾及び茎)」                        → identity=あぶらな科野菜(花蕾及び茎)（限定付きの別の群）
 *  - 「野菜類(…、豆類(種実、ただし、らっかせいを除く)、…を除く)」 → 入れ子の除外も再帰的に分解
 *  - 「稲、麦類、果樹類、野菜類、花き類、茶、芝 等」       → 列挙（items が複数）
 */
object CropNameParser {

    data class Term(
        /** 元の文字列（正規化後） */
        val text: String,
        /** カッコより前の部分 */
        val base: String,
        /** 作物を限定する修飾（花蕾及び茎、漬物用、種実 など）。identity に含める */
        val qualifiers: List<String> = emptyList(),
        /** 栽培条件（施設栽培、露地栽培 など）。作物は同じで、使用場面の条件 */
        val conditions: List<String> = emptyList(),
        /** 除外される作物（「〜を除く」の中身） */
        val exclusions: List<Term> = emptyList(),
        /** 除外される栽培条件（「容器栽培を除く」など） */
        val conditionExclusions: List<String> = emptyList(),
        /** カッコの対応が取れない等で分解できなかった */
        val opaque: Boolean = false,
    ) {
        val identity: String get() = if (qualifiers.isEmpty()) base else base + "(" + qualifiers.joinToString("、") + ")"
    }

    data class Expr(val text: String, val items: List<Term>) {
        val enumerated: Boolean get() = items.size > 1
    }

    fun parse(raw: String): Expr {
        val t = TextNorm.display(raw)
        val parts = splitTopLevel(t, listOf("、"))
        if (parts.size <= 1) return Expr(t, listOf(parseTerm(stripEtc(t))))
        return Expr(t, parts.map { parseTerm(stripEtc(it)) })
    }

    private fun stripEtc(s: String): String {
        var x = s.trim()
        if (x.length > 1 && x.endsWith("等") && !x.endsWith("(")) x = x.dropLast(1).trim()
        return x
    }

    fun isCondition(s: String): Boolean = s.contains("栽培")

    fun parseTerm(text0: String): Term {
        val text = text0.trim()
        val open = text.indexOf('(')
        if (open < 0) return Term(text, text)
        if (!balanced(text)) return Term(text, text, opaque = true)
        val base = text.substring(0, open).trim()
        val groups = ArrayList<String>()
        var pos = open
        while (pos < text.length) {
            if (text[pos].isWhitespace()) { pos++; continue }
            if (text[pos] != '(') return Term(text, text, opaque = true) // カッコの後ろに文字が続く
            val close = matching(text, pos)
            if (close < 0) return Term(text, text, opaque = true)
            groups.add(text.substring(pos + 1, close))
            pos = close + 1
        }
        if (base.isEmpty()) return Term(text, text, opaque = true)
        val qualifiers = ArrayList<String>()
        val conditions = ArrayList<String>()
        val exclusions = ArrayList<Term>()
        val condEx = ArrayList<String>()
        for (g in groups) {
            val c = g.trim()
            val exSuffix = when {
                c.endsWith("を除く") -> "を除く"
                c.endsWith("除く") -> "除く"
                else -> null
            }
            if (exSuffix != null) {
                val body = c.dropLast(exSuffix.length).trim()
                val (pre, ex) = splitTadashi(body)
                for (p in splitTopLevel(pre, listOf("、"))) if (p.isNotBlank()) (if (isCondition(p)) conditions else qualifiers).add(p.trim())
                for (e in splitTopLevel(ex, listOf("、", "及び", "および", "並びに"))) {
                    val et = e.trim()
                    if (et.isEmpty()) continue
                    if (isCondition(et) && !et.contains('(')) condEx.add(et) else exclusions.add(parseTerm(et))
                }
            } else {
                for (p in splitTopLevel(c, listOf("、"))) if (p.isNotBlank()) (if (isCondition(p)) conditions else qualifiers).add(p.trim())
            }
        }
        return Term(text, base, qualifiers, conditions, exclusions, condEx)
    }

    /** 「施設栽培、ただし、いちご」→ ("施設栽培", "いちご")。ただし が無ければ ("", body)。 */
    private fun splitTadashi(body: String): Pair<String, String> {
        var depth = 0
        var i = 0
        while (i < body.length) {
            val ch = body[i]
            if (ch == '(') depth++ else if (ch == ')') depth--
            else if (depth == 0 && body.startsWith("ただし", i)) {
                val pre = body.substring(0, i).trim().trimEnd('、').trim()
                val rest = body.substring(i + 3).trim().trimStart('、').trim()
                return pre to rest
            }
            i++
        }
        return "" to body
    }

    fun balanced(s: String): Boolean {
        var d = 0
        for (ch in s) { if (ch == '(') d++ else if (ch == ')') { d--; if (d < 0) return false } }
        return d == 0
    }

    private fun matching(s: String, open: Int): Int {
        var d = 0
        for (i in open until s.length) {
            if (s[i] == '(') d++ else if (s[i] == ')') { d--; if (d == 0) return i }
        }
        return -1
    }

    /** カッコの外側にある区切りで分割する。 */
    fun splitTopLevel(s: String, seps: List<String>): List<String> {
        val out = ArrayList<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '(') { depth++; i++; continue }
            if (ch == ')') { depth--; i++; continue }
            if (depth == 0) {
                val sep = seps.firstOrNull { s.startsWith(it, i) }
                if (sep != null) {
                    out.add(s.substring(start, i))
                    i += sep.length
                    start = i
                    continue
                }
            }
            i++
        }
        out.add(s.substring(start))
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }
}
