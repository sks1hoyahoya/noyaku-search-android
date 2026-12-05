package jp.noyaku.app.core

/**
 * 病害虫名の分類（病気 / 害虫 / その他）とまとめ方。
 *
 * FAMIC の「用途」（殺菌剤・殺虫剤 …）は農薬（商品）単位の分類で、適用表の行ごとではない
 * （例: 土壌くん蒸剤は「殺虫剤」でも 立枯病・萎凋病 の行を持つ）。そこで行ごとに病害虫名で判定し、
 * 名前で決まらないときだけ用途を使う。殺虫殺菌剤は行ごとに病気・害虫のどちらにも入る。
 */
object PestClass {
    enum class Kind(val label: String) { DISEASE("病気"), PEST("害虫"), OTHER("その他") }

    /** 雑草・生育調整・鳥獣など（病気でも害虫でもない） */
    private val otherWords = listOf(
        "雑草", "促進", "防止", "軽減", "抑制", "生育", "活着", "発根", "着果", "着色", "落果", "熟期", "摘果", "摘花",
        "肥大", "伸長", "休眠", "藻類", "コケ", "ゆ合", "癒合", "倒伏", "増収", "鮮度", "萌芽", "草丈", "除草", "落葉促進",
    )
    /** 鳥獣（名前全体で一致したときだけ。「セスジスズメ」「ダイコンサルハムシ」などの虫は含めない） */
    private val vertebrates = setOf(
        "ハト", "カラス", "スズメ", "キジ", "キジバト", "ムクドリ", "ヒヨドリ", "カモ", "鳥", "鳥類", "野ソ", "ネズミ", "ノネズミ", "野ネズミ",
        "ウサギ", "野ウサギ", "ノウサギ", "モグラ", "シカ", "ニホンジカ", "イノシシ", "サル", "獣類", "鳥獣",
    )
    private val diseaseWords = listOf("病", "症", "菌", "かび", "カビ", "ウイルス", "ウイロイド", "腐敗", "細菌", "立枯", "穂枯")
    private val pestWords = listOf(
        "虫", "ムシ", "ダニ", "センチュウ", "ヨトウ", "バエ", "ハエ", "アザミウマ", "スリップス", "コナジラミ", "カメムシ", "ウンカ",
        "ヨコバイ", "アブラムシ", "キジラミ", "カイガラ", "ナメクジ", "カタツムリ", "マイマイ", "ガイ", "ハムシ", "ゾウムシ", "コガネ",
        "ネキリ", "シンクイ", "ハマキ", "メイガ", "ノミ", "トビムシ", "ダンゴムシ", "ワラジ", "ケラ", "コオロギ", "バッタ", "イナゴ",
        "ハバチ", "ウワバ", "ミバエ", "ハモグリ", "ユスリカ", "アゲハ", "ミミズ", "ザリガニ", "テントウ", "コナガ", "シャクトリ",
        "ジラミ", "グンバイ", "アリ", "シロアリ", "キクイ", "カミキリ", "ハチ", "チョウ", "ワタミ", "タバコガ",
    )

    /** グループ化用の名前: 表示用に正規化し、末尾のカッコ書き（菌名・時期などの注記）を外す。 */
    fun groupName(pest: String): String {
        var s = TextNorm.display(pest)
        while (s.endsWith(")")) {
            val open = openOfTrailing(s)
            if (open <= 0) break
            s = s.substring(0, open).trim()
        }
        return s
    }

    private fun openOfTrailing(s: String): Int {
        var d = 0
        for (i in s.length - 1 downTo 0) {
            if (s[i] == ')') d++ else if (s[i] == '(') { d--; if (d == 0) return i }
        }
        return -1
    }

    fun classify(pest: String, use: String): Kind {
        val name = groupName(pest)
        if (name.isEmpty() || name == "-" || name == "－") return Kind.OTHER
        if (otherWords.any { name.contains(it) }) return Kind.OTHER
        val u = TextNorm.display(use)
        if (u.contains("除草")) {
            // 除草剤・殺虫除草剤の行は雑草名が多い（「ヒルムシロ」等）。はっきり虫・貝とわかる名前だけ害虫
            return if (name.contains("虫") || Regex("(ムシ|ガイ|ガ)(類)?$").containsMatchIn(name)) Kind.PEST else Kind.OTHER
        }
        if (diseaseWords.any { name.contains(it) }) return Kind.DISEASE
        if (name in vertebrates || name.removeSuffix("類") in vertebrates) return Kind.OTHER
        if (pestWords.any { name.contains(it) }) return Kind.PEST
        // カタカナの虫名で「…ガ」「…ガ類」（コナガ・ヨトウガ・オオタバコガ 等）
        if (Regex("[ァ-ヶー]+ガ(類|幼虫|成虫)?$").containsMatchIn(name)) return Kind.PEST
        return when {
            u.contains("植物成長調整") -> Kind.OTHER
            u.contains("殺虫") -> Kind.PEST
            u.contains("殺菌") -> Kind.DISEASE
            else -> Kind.OTHER
        }
    }
}

/** 検索結果を農薬（商品名）ごとにまとめた 1 件。 */
class ProductGroup(
    val name: String,
    /** 表示する適用表の行（上位群の重複を除いたもの。showShadowed のときは全行） */
    val rows: List<AppRow>,
) {
    val regNos: List<Int> = rows.map { it.regNo }.distinct()
    val use: String = rows.map { it.use }.distinct().joinToString("・")
    /** 病害虫名（原文、重複なし、出てきた順） */
    val pests: List<String> = rows.filter { it.shadowedBy < 0 }.map { TextNorm.display(it.pest) }.filter { it.isNotEmpty() }.distinct()
    /** 一番具体的な登録の階層（0=個別） */
    val bestDepth: Int = rows.filter { it.shadowedBy < 0 }.minOfOrNull { it.match.depth } ?: rows.minOf { it.match.depth }
    val bestRow: AppRow = rows.filter { it.shadowedBy < 0 }.minByOrNull { it.match.depth } ?: rows.first()

    /** 登録されている階層: (群/作物名, 階層, その階層の作物名原文) 。浅い順 */
    val levels: List<Level> = rows.filter { it.shadowedBy < 0 }.groupBy { it.match.node!!.name to it.match.depth }
        .map { (k, v) -> Level(k.first, k.second, v.map { it.crop }.distinct()) }.sortedBy { it.depth }

    data class Level(val node: String, val depth: Int, val cropNames: List<String>)
}

object Grouping {
    /** 適用表の行を農薬名ごとにまとめる（行の並び順＝最初に出てきた順を保つ）。 */
    fun byProduct(rows: List<AppRow>, includeShadowed: Boolean = false): List<ProductGroup> {
        val m = LinkedHashMap<String, MutableList<AppRow>>()
        for (r in rows) {
            if (!includeShadowed && r.shadowedBy >= 0) continue
            m.getOrPut(TextNorm.key(r.name)) { ArrayList() }.add(r)
        }
        return m.values.map { ProductGroup(TextNorm.display(it.first().name), it) }
    }

    /** 病害虫の一覧（病気 / 害虫）。登録農薬の数が多い順。 */
    data class PestStat(val name: String, val kind: PestClass.Kind, val products: Int, val rows: Int, val variants: List<String>)

    fun pestStats(rows: List<AppRow>, kind: PestClass.Kind): List<PestStat> {
        val by = LinkedHashMap<String, MutableList<AppRow>>()
        for (r in rows) {
            if (r.shadowedBy >= 0) continue
            if (PestClass.classify(r.pest, r.use) != kind) continue
            by.getOrPut(PestClass.groupName(r.pest)) { ArrayList() }.add(r)
        }
        return by.map { (k, v) ->
            PestStat(k, kind, v.map { TextNorm.key(it.name) }.distinct().size, v.size, v.map { TextNorm.display(it.pest) }.distinct().sorted())
        }.sortedWith(compareByDescending<PestStat> { it.products }.thenBy { it.name })
    }

    fun rowsForPest(rows: List<AppRow>, pestGroup: String, kind: PestClass.Kind): List<AppRow> =
        rows.filter { PestClass.groupName(it.pest) == pestGroup && PestClass.classify(it.pest, it.use) == kind }

    /**
     * 「野菜から探す」で農薬を開いたとき: 選んだ作物の全登録のうち、同じ農薬・同じ病気/害虫区分。
     * 個別優先（shadowed）を除き、選んだ病害虫を先頭、残りは FAMIC 適用表の行順（id）。
     */
    fun cropKindRowsForProduct(
        allCropRows: List<AppRow>,
        productName: String,
        kind: PestClass.Kind,
        selectedPest: String,
    ): List<AppRow> {
        val key = TextNorm.key(productName)
        val selected = PestClass.groupName(selectedPest)
        val visible = allCropRows.filter {
            TextNorm.key(it.name) == key &&
                PestClass.classify(it.pest, it.use) == kind &&
                it.shadowedBy < 0
        }
        val (first, rest) = visible.partition { PestClass.groupName(it.pest) == selected }
        return first.sortedBy { it.id } + rest.sortedBy { it.id }
    }
}
