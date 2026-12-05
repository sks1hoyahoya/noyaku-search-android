package jp.noyaku.app.core

import java.io.Reader

/**
 * 有効成分ごとの「どんな薬か」（assets/ingredient_traits.csv）。参考情報。
 * 殺菌剤: 予防(予)・治療(治)・浸透移行の評価記号、殺虫剤: 効き方のタグ。
 * 出典に記載のない成分は表に無い → 画面では「—」（推測では埋めない）。
 */
/** 出典1件（タイトルと URL。URL が無いときは空文字）。 */
data class SourceRef(val title: String, val url: String)

/** 「タイトル https://… / タイトル https://…」形式を分解する。 */
fun parseSourceList(source: String): List<SourceRef> {
    val out = ArrayList<SourceRef>()
    for (part in source.split(" / ")) {
        val p = part.trim()
        if (p.isEmpty()) continue
        val i = p.indexOf("http")
        if (i < 0) out.add(SourceRef(p, ""))
        else out.add(SourceRef(p.substring(0, i).trim(), p.substring(i).trim()))
    }
    return out
}

data class IngredientTrait(
    val name: String,
    val kind: String,          // 殺菌 / 殺虫
    val prevent: String,       // ◎ ○ △ × または空欄(出典に記載なし)
    val cure: String,
    val systemic: String,
    val tags: List<String>,
    val text: String,
    val basis: String,         // 成分 / 系統(FRAC 3) など
    val source: String,
) {
    private fun good(s: String) = s == "◎" || s == "○"
    val hasPrevent get() = good(prevent)
    val hasCure get() = good(cure)
    val hasSystemic get() = good(systemic)
    /** 評価が1つでも書かれているか（空欄だけなら 予/治 は不明） */
    val rated get() = prevent.isNotEmpty() || cure.isNotEmpty()
    val sourceRefs: List<SourceRef> get() = parseSourceList(source)
}

/** 製品(複数成分の混合を含む)としての要約。 */
data class ProductTraits(
    val fungicide: Boolean,          // 殺菌の表示対象（用途に 殺菌 を含む）
    val insecticide: Boolean,        // 殺虫の表示対象
    val label: String,               // 予 / 治 / 予/治 / —
    val partial: Boolean,            // 一部の殺菌成分は不明（ラベルは分かる成分だけ）
    val systemic: Boolean,
    val tags: List<String>,          // 殺虫の効き方
    val traits: List<IngredientTrait>,
) {
    /** 一覧用の 1 行。表示対象でなければ null。 */
    fun listLine(maxTags: Int = 4): String? {
        val parts = ArrayList<String>()
        if (fungicide) {
            val l = if (label == "—") "—" else label + (if (partial) "*" else "")
            parts.add("【$l】" + (if (systemic) "浸透移行" else ""))
        }
        if (insecticide && tags.isNotEmpty()) parts.add(tags.take(maxTags).joinToString("・") + (if (tags.size > maxTags) " ほか" else ""))
        if (insecticide && tags.isEmpty() && !fungicide) parts.add("—")
        if (parts.isEmpty()) return null
        return "どんな薬か(参考): " + parts.joinToString(" ／ ")
    }

    /** 重複を除いた出典（URL 優先、同じ URL は1回だけ）。 */
    fun uniqueSources(): List<SourceRef> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<SourceRef>()
        for (t in traits) for (s in t.sourceRefs) {
            val k = s.url.ifEmpty { s.title }
            if (seen.add(k)) out.add(s)
        }
        return out
    }
}

class TraitTable(private val map: Map<String, IngredientTrait>) {
    val size: Int get() = map.size
    fun get(ingredient: String): IngredientTrait? = map[TextNorm.key(ingredient)]

    /** 製品の有効成分と用途(殺菌剤/殺虫剤/殺虫殺菌剤…)から要約。 */
    fun summarize(ingredients: List<String>, use: String): ProductTraits {
        val fung = use.contains("殺菌")
        val ins = use.contains("殺虫")
        val found = ingredients.mapNotNull { get(it) }
        val fTraits = if (fung) found.filter { it.kind == "殺菌" } else emptyList()
        val iTraits = if (ins) found.filter { it.kind == "殺虫" } else emptyList()
        val p = fTraits.any { it.hasPrevent }
        val c = fTraits.any { it.hasCure }
        val label = when { p && c -> "予/治"; p -> "予"; c -> "治"; else -> "—" }
        // 殺菌剤のうち、殺菌の特徴が無い／評価が空欄の成分があれば一部不明
        val unknownCount = if (!fung) 0 else ingredients.count { ing ->
            val t = get(ing)
            val isInsecticidePart = t != null && t.kind == "殺虫" && use.contains("殺虫")
            !isInsecticidePart && (t == null || t.kind != "殺菌" || !t.rated)
        }
        val tags = LinkedHashSet<String>()
        for (t in iTraits) tags.addAll(t.tags)
        return ProductTraits(
            fungicide = fung, insecticide = ins, label = label,
            partial = label != "—" && unknownCount > 0,
            systemic = fTraits.any { it.hasSystemic },
            tags = tags.toList(), traits = fTraits + iTraits,
        )
    }

    companion object {
        fun parse(reader: Reader): TraitTable {
            val rows = Csv.parseConfig(reader)
            val m = HashMap<String, IngredientTrait>()
            for ((i, r) in rows.withIndex()) {
                val name = TextNorm.display(r.getOrNull(0))
                if (i == 0 && name == "有効成分") continue
                if (name.isEmpty()) continue
                val kind = r.getOrNull(1)?.trim().orEmpty()
                require(kind == "殺菌" || kind == "殺虫") { "${i + 1}行目「$name」: 種別は 殺菌 か 殺虫 にしてください" }
                fun g(idx: Int) = r.getOrNull(idx)?.trim().orEmpty()
                for (idx in 2..4) require(g(idx) in setOf("", "◎", "○", "△", "×")) { "${i + 1}行目「$name」: 評価は ◎ ○ △ × か空欄にしてください" }
                m[TextNorm.key(name)] = IngredientTrait(
                    name, kind, g(2), g(3), g(4),
                    g(5).split('・').map { it.trim() }.filter { it.isNotEmpty() },
                    g(6), g(7), g(8),
                )
            }
            require(m.isNotEmpty()) { "どんな薬か表: 行がありません（列: 有効成分,種別,予防,治療,浸透移行,タグ,特徴,根拠,出典）" }
            return TraitTable(m)
        }
    }
}
