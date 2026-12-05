package jp.noyaku.app.core

/**
 * 結果一覧の RAC コード絞り込み。
 * 農薬ごとに「種別|コード」の集合を作り（混合剤はどれか 1 成分でも持っていれば当たり）、
 * 現在の一覧に出てくるコードを件数付きで選択肢にする。
 * 種別を付けるのは、FRAC（殺菌）と IRAC（殺虫）で同じ番号が別の意味になるため。
 */
object RacFilter {
    data class Option(val key: String, val label: String, val count: Int)

    private val TOKEN = Regex("^(.*?)(?:\\(([IFH])\\*\\))?$")

    /** コード表の 1 件（例 "UN(I*), M3(F*)"）を 種別→コード にする。種別の印が無いコードは '*'。 */
    fun parseCode(raw: String?): Map<Char, String> {
        val out = LinkedHashMap<Char, String>()
        if (raw.isNullOrBlank()) return out
        for (tok in raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
            val m = TOKEN.matchEntire(tok) ?: continue
            val code = m.groupValues[1].trim()
            val mark = m.groupValues[2].firstOrNull() ?: '*'
            out[mark] = code
        }
        return out
    }

    private fun kindsOf(use: String): List<Char> {
        val k = ArrayList<Char>()
        if (use.contains("殺菌")) k.add('F')
        if (use.contains("殺虫")) k.add('I')
        if (use.contains("除草")) k.add('H')
        return k
    }

    private fun kindLabel(k: Char) = when (k) { 'F' -> "殺菌"; 'I' -> "殺虫"; 'H' -> "除草"; else -> "他" }

    private fun display(code: String) = when {
        code == "-" || code.startsWith("-(") -> "対象外"
        else -> code
    }

    /**
     * 農薬(有効成分の並びと用途)が持つコードのキー集合。
     * @param traitKind 有効成分名 → 殺菌/殺虫（殺虫殺菌剤の成分がどちらか分かるときに使う）。null なら使わない
     */
    fun keys(ingredients: List<String>, use: String, rac: RacTable, traitKind: ((String) -> String?)? = null): Set<String> {
        val kinds = kindsOf(use)
        val mixedUse = use.contains("殺菌") && use.contains("殺虫")
        val out = LinkedHashSet<String>()
        for (ing in ingredients) {
            val parsed = parseCode(rac.code(ing))
            if (parsed.isEmpty()) continue
            // この成分がどの種別のコードとして働くか
            val want: List<Char> = when {
                mixedUse -> when (traitKind?.invoke(ing)) { "殺菌" -> listOf('F'); "殺虫" -> listOf('I'); else -> kinds }
                kinds.isEmpty() -> listOf('*')
                else -> kinds
            }
            var hit = false
            for (k in want) {
                val marked = parsed[k]
                val plain = parsed['*']
                val code = marked ?: plain ?: continue
                // 殺虫殺菌剤で成分の種別が分からず、印の無いコードだけのときは種別を付けない（二重に数えない）
                val kk = if (marked != null) k else if (mixedUse && want.size > 1) '*' else if (kinds.isEmpty()) '*' else k
                out.add(key(kk, display(code))); hit = true
            }
            if (!hit) { // 用途の種別に合うコードが無いとき: 載っているコードをその種別で出す
                val (k, code) = parsed.entries.first()
                out.add(key(k, display(code)))
            }
        }
        return out
    }

    fun key(kind: Char, code: String) = "$kind|$code"

    /** キー → 画面の表示（例 "F|11" → "殺菌 11"）。 */
    fun labelOf(key: String): String {
        val kind = key.substringBefore('|').firstOrNull() ?: '*'
        val code = key.substringAfter('|')
        return if (kind == '*') code else kindLabel(kind) + " " + code
    }

    private val KIND_ORDER = "FIH*"

    private fun codeOrder(code: String): Pair<Int, String> {
        val num = Regex("^(\\d+)").find(code)?.groupValues?.get(1)?.toIntOrNull()
        return when {
            num != null -> num to code
            code.startsWith("M") || code.startsWith("P") || code.startsWith("U") || code.startsWith("B") -> 1000 to code
            else -> 2000 to code
        }
    }

    /** 現在の一覧から選択肢を作る（件数＝そのコードを持つ農薬の数）。 */
    fun options(keySets: List<Set<String>>): List<Option> {
        val counts = HashMap<String, Int>()
        for (s in keySets) for (k in s) counts[k] = (counts[k] ?: 0) + 1
        return counts.entries
            .sortedWith(compareBy({ KIND_ORDER.indexOf(it.key.substringBefore('|').firstOrNull() ?: '*') },
                { codeOrder(it.key.substringAfter('|')).first }, { codeOrder(it.key.substringAfter('|')).second }))
            .map { Option(it.key, labelOf(it.key), it.value) }
    }

    /** selected が空なら絞らない。exclude=false: どれかを持つ農薬だけ / true: どれかを持つ農薬を除く。 */
    fun <T> apply(items: List<T>, keySets: List<Set<String>>, selected: Set<String>, exclude: Boolean): List<T> {
        require(items.size == keySets.size)
        if (selected.isEmpty()) return items
        return items.filterIndexed { i, _ ->
            val hit = keySets[i].any { it in selected }
            if (exclude) !hit else hit
        }
    }

    /** 「殺菌 11・殺虫 4A」のような現在の絞り込みの説明。 */
    fun describe(selected: Set<String>, exclude: Boolean): String =
        if (selected.isEmpty()) "すべて" else selected.sortedBy { KIND_ORDER.indexOf(it.substringBefore('|').firstOrNull() ?: '*') }.joinToString("・") { labelOf(it) } + (if (exclude) " を除く" else " のみ")
}
