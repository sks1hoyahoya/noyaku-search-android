package jp.noyaku.app.core

/**
 * 成分別の総使用回数（FAMIC「有効成分①〜⑤を含む農薬の総使用回数」）。
 *
 * FAMIC の適用表の ①〜⑤ は、登録基本部の「総使用回数における有効成分」を出てきた順に重複を除いて並べたものに対応する
 * （混合数と一致する。ピレトリン等は 1 つ、混合剤は成分の数だけ）。
 * 総使用回数の成分名が空の農薬（フェロモン剤など）は成分名を付けずに値だけ出す。
 */
object TotalUse {
    data class Entry(val label: String, val value: String)

    private val CIRCLED = listOf("①", "②", "③", "④", "⑤")
    const val SEP = '\u001f'

    /** DB の totals（U+001F 区切り）を ①〜⑤ の位置のまま分ける。 */
    fun split(totals: String?): List<String> = if (totals.isNullOrEmpty()) emptyList() else totals.split(SEP)

    /** 総使用回数における有効成分名（農薬の成分の並び順、重複なし・空を除く）。 */
    fun names(totalNames: List<String>): List<String> = totalNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun entries(totalNames: List<String>, totals: List<String>): List<Entry> {
        val names = names(totalNames)
        val nonEmpty = totals.withIndex().filter { it.value.isNotBlank() }
        if (nonEmpty.isEmpty()) return emptyList()
        val match = names.size == totals.size
        return nonEmpty.map { (i, v) ->
            val label = when {
                match -> names[i]
                names.isEmpty() && totals.size == 1 -> ""
                else -> "有効成分" + CIRCLED.getOrElse(i) { "${i + 1}" }
            }
            Entry(label, v)
        }
    }
}
