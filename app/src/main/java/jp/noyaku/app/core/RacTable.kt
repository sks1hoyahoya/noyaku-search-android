package jp.noyaku.app.core

import java.io.Reader

/** 有効成分名 → RAC コード（クロップライフジャパンの表から作った rac_codes.csv）。 */
class RacTable(private val map: Map<String, String>) {
    val size: Int get() = map.size

    /** コードが無い（表に無い）ときは null。 */
    fun code(ingredient: String): String? = map[TextNorm.key(ingredient)]

    /** 表示用: 「4A」「M3」…。表に無いときは「—」。RAC 分類の対象外（-）は「対象外」。 */
    fun label(ingredient: String): String {
        val c = code(ingredient) ?: return "—"
        return when {
            c == "-" -> "対象外"
            c.startsWith("-(生") -> "対象外(生物剤)"
            c.startsWith("-(植") -> "対象外(植調剤)"
            c.isBlank() -> "—"
            else -> c
        }
    }

    companion object {
        fun parse(reader: Reader): RacTable {
            val rows = Csv.parseConfig(reader)
            val m = HashMap<String, String>()
            for ((i, r) in rows.withIndex()) {
                val name = TextNorm.display(r.getOrNull(0))
                if (i == 0 && name == "有効成分") continue
                val code = TextNorm.display(r.getOrNull(1))
                if (name.isNotEmpty()) m[TextNorm.key(name)] = code
            }
            require(m.isNotEmpty()) { "RACコード表: 行がありません（1列目=有効成分、2列目=RACコード）" }
            return RacTable(m)
        }
    }
}
