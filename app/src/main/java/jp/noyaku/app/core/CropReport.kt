package jp.noyaku.app.core

/**
 * 選んだ作物について、DB にある全作物名（重複なし）を判定した結果のまとめ。
 * 階層表示・件数表示・除外一覧・要確認一覧のもとになる。
 */
class CropReport(
    val target: CropNode,
    /** 階層（自分=0 から上位へ） */
    val levels: List<Pair<CropNode, Int>>,
    val all: List<CropMatch>,
    private val rowCounts: Map<String, Int>,
) {
    val matched: List<CropMatch> get() = all.filter { it.kind == CropMatch.Kind.MATCH }
    val excluded: List<CropMatch> get() = all.filter { it.kind == CropMatch.Kind.EXCLUDED }
    val review: List<CropMatch> get() = all.filter { it.kind == CropMatch.Kind.REVIEW }

    fun rows(m: CropMatch): Int = rowCounts[m.cropName] ?: 0

    /** 階層ごとの該当作物名 */
    fun matchedAt(node: CropNode): List<CropMatch> = matched.filter { it.node?.name == node.name }
    fun excludedAt(node: CropNode): List<CropMatch> = excluded.filter { it.node?.name == node.name }
    fun rowsAt(node: CropNode): Int = matchedAt(node).sumOf { rows(it) }
    fun excludedRowsAt(node: CropNode): Int = excludedAt(node).sumOf { rows(it) }

    val matchedNames: Set<String> get() = matched.map { it.cropName }.toSet()
    fun matchFor(cropName: String): CropMatch? = all.firstOrNull { it.cropName == cropName }

    /** 確認用テキスト（テスト出力・画面の「コピー」用） */
    fun toText(): String = buildString {
        appendLine("作物: ${target.name}")
        for ((n, d) in levels) {
            appendLine("[階層$d] ${n.name}: 該当 ${rowsAt(n)} 行 / 除外 ${excludedRowsAt(n)} 行")
            for (m in matchedAt(n)) appendLine("  ○ ${m.cropName}  (${rows(m)}行)${if (m.conditions.isNotEmpty()) " 条件:" + m.conditions.joinToString("・") else ""}${if (m.viaList) " [列挙]" else ""}")
            for (m in excludedAt(n)) appendLine("  × ${m.cropName}  (${rows(m)}行) 理由: ${m.reason}")
        }
        appendLine("[要確認・自動判定しない]")
        for (m in review) appendLine("  ? ${m.cropName}  (${rows(m)}行) 理由: ${m.reason}")
        val unk = matched.flatMap { it.unknownExclusions }.distinct().sorted()
        appendLine("[該当群の除外リストにあった、階層表に無い名前（${target.name}を含まないと判断）] ${unk.size}件")
        appendLine("  " + unk.joinToString("、"))
    }

    companion object {
        fun build(hierarchy: CropHierarchy, targetName: String, cropRowCounts: Map<String, Int>): CropReport {
            val matcher = CropMatcher(hierarchy)
            val target = hierarchy.resolve(targetName) ?: error("作物「$targetName」がありません")
            val all = cropRowCounts.keys.sorted().map { matcher.classify(it, target.name).copy(cropName = it) }
            return CropReport(target, hierarchy.selfAndAncestors(target.name), all, cropRowCounts)
        }
    }
}

/** 検索結果 1 行（適用表 1 行）。 */
data class AppRow(
    val id: Long,
    val regNo: Int,
    val name: String,
    val use: String,
    val ingredients: String,
    val crop: String,
    val pest: String,
    val match: CropMatch,
) {
    /** 個別登録が同じ農薬・病害虫にあるため、群登録として隠す行 */
    var shadowedBy: Int = -1
}

object Dedup {
    /**
     * 同じ農薬（登録番号）・同じ病害虫名で、より具体的な階層（個別登録など）の行があるとき、
     * 上位の群登録の行に shadowedBy（優先される側の階層）を付ける。
     */
    fun mark(rows: List<AppRow>): List<AppRow> {
        val best = HashMap<Pair<Int, String>, Int>()
        for (r in rows) {
            val k = r.regNo to TextNorm.key(r.pest)
            val d = r.match.depth
            if (d < (best[k] ?: Int.MAX_VALUE)) best[k] = d
        }
        for (r in rows) {
            val b = best[r.regNo to TextNorm.key(r.pest)]!!
            r.shadowedBy = if (r.match.depth > b) b else -1
        }
        return rows
    }
}
