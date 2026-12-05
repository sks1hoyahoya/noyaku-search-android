package jp.noyaku.app.core

/**
 * 使用時期の要約。一覧の行で目立たせるための 1 つの表示を決める。
 *
 * 規則:
 *  1. 「収穫N日前まで」「収穫前日まで」「摘採N日前まで」など収穫（摘採）前日数が読める行があれば、
 *     その中で一番長い日数（＝一番厳しい）を採る。登録ごとに日数が違うときは range に範囲を付ける。
 *     例: 「発生初期 但し、収穫前日まで」→ 収穫前日まで / 「移植後15日~収穫45日前まで」→ 収穫45日前まで
 *  2. 収穫前日数が読めないとき（定植時・は種前・発生初期 など）は、一番多く出てくる表記を採る
 *     （同数なら先に出てきたもの）。表記が複数あれば others に「ほかN通り」。
 *  3. すべて空欄・「-」なら NONE。
 */
object Timing {
    enum class Kind { PRE_HARVEST, STAGE, NONE }

    data class Phi(val verb: String, val days: Int) {
        /** 「収穫前日まで」「収穫当日まで」「収穫7日前まで」「摘採14日前まで」 */
        val text: String get() = verb + when (days) { 0 -> "当日"; 1 -> "前日"; else -> "${days}日前" } + "まで"
        /** 範囲表示用の短い形: 「前日」「7日前」 */
        val short: String get() = when (days) { 0 -> "当日"; 1 -> "前日"; else -> "${days}日前" }
    }

    data class Summary(
        val kind: Kind,
        /** 目立たせる文字列（例: 収穫14日前まで / 定植時） */
        val primary: String,
        /** 登録ごとに違うときの補足（例: 登録により異なる: 前日〜14日前 / ほか2通り）。違わなければ空 */
        val range: String,
        val phiDays: Int?,
    ) {
        val isEmpty get() = kind == Kind.NONE
    }

    private val PHI = Regex("(収穫開始|収穫|摘採)(前日|当日|(\\d+)日前)まで")

    private fun clean(t: String?): String {
        val s = (t ?: "").trim()
        return if (s.isEmpty() || s == "-" || s == "－" || s == "ー") "" else s
    }

    /** 1 つの使用時期の文字列から収穫前日数を読む（無ければ null）。複数あれば一番長いもの。 */
    fun phi(timing: String?): Phi? {
        val s = clean(timing)
        if (s.isEmpty()) return null
        var best: Phi? = null
        for (m in PHI.findAll(s)) {
            val d = when (m.groupValues[2]) { "前日" -> 1; "当日" -> 0; else -> m.groupValues[3].toInt() }
            val p = Phi(m.groupValues[1], d)
            if (best == null || p.days > best.days) best = p
        }
        return best
    }

    fun summarize(timings: Collection<String?>): Summary {
        val all = timings.map { clean(it) }.filter { it.isNotEmpty() }
        if (all.isEmpty()) return Summary(Kind.NONE, "", "", null)
        val phis = all.mapNotNull { phi(it) }
        if (phis.isNotEmpty()) {
            val longest = phis.maxByOrNull { it.days }!!
            val shortest = phis.minByOrNull { it.days }!!
            val range = if (longest.days != shortest.days) "登録により異なる: ${shortest.short}〜${longest.short}" else ""
            return Summary(Kind.PRE_HARVEST, longest.text, range, longest.days)
        }
        val counts = LinkedHashMap<String, Int>()
        for (t in all) counts[t] = (counts[t] ?: 0) + 1
        val top = counts.entries.maxByOrNull { it.value }!!.key // maxBy は同数なら先に出たもの
        val others = counts.size - 1
        return Summary(Kind.STAGE, top, if (others > 0) "ほか${others}通り" else "", null)
    }
}
