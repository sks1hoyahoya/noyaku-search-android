package jp.noyaku.app.core

/** 作物名 1 件の判定結果。 */
data class CropMatch(
    val cropName: String,
    val kind: Kind,
    /** 当たった作物/群（MATCH・EXCLUDED のとき） */
    val node: CropNode? = null,
    /** 選んだ作物からの距離（0=個別登録、1以上=群登録） */
    val depth: Int = -1,
    val reason: String = "",
    val conditions: List<String> = emptyList(),
    val viaList: Boolean = false,
    /** 除外リストにあったが作物階層表に無い名前（こまつなを含まないと判断した） */
    val unknownExclusions: List<String> = emptyList(),
) {
    enum class Kind {
        /** 検索結果に含める */
        MATCH,
        /** 群としては該当するが、除外リストにより対象外 */
        EXCLUDED,
        /** 自動判定せず要確認（汎用的な記載・解釈できない除外表現） */
        REVIEW,
        /** 階層表にある別の作物/群 */
        OTHER,
        /** 階層表に無い作物（無関係） */
        UNKNOWN,
    }
}

/**
 * 「選んだ作物」に対して FAMIC の作物名が該当するかを判定する。
 * 判定規則:
 *  1. 作物名を分解し（CropNameParser）、identity を作物階層表で引く。
 *  2. 選んだ作物そのもの、またはその祖先の群なら候補。
 *  3. 除外リストの各項目について、その項目が「選んだ作物を含む」なら除外（入れ子も再帰判定）。
 *     例: 「非結球あぶらな科葉菜類(こまつなを除く)」「野菜類(…、非結球あぶらな科葉菜類、…を除く)」
 *  4. 列挙型（「稲、麦類、果樹類、野菜類、…等」）は、どれかの項目が該当すれば該当。
 *  5. 安全策: 作物名に選んだ作物名が出てくるのに除外として解釈できなかったもの、
 *     「除」を含むのに除外を読み取れなかったもの、汎用的な記載（〜が加害する農作物等 など）は REVIEW。
 */
class CropMatcher(private val hierarchy: CropHierarchy) {

    private val descendantsOfTarget = HashMap<String, Set<String>>()

    private val reviewKeywords = listOf("作物", "野菜", "葉菜", "あぶらな", "つけな", "菜類")

    fun classify(cropName: String, targetName: String): CropMatch {
        val target = hierarchy.resolve(targetName) ?: error("作物「$targetName」が作物階層表にありません")
        val depthOf = HashMap<String, Int>()
        for ((n, d) in hierarchy.selfAndAncestors(target.name)) depthOf[n.name] = d
        val expr = CropNameParser.parse(cropName)
        val results = expr.items.map { termMatch(it, target, depthOf) }
        var res = results.filter { it.kind == CropMatch.Kind.MATCH }.minByOrNull { it.depth }
            ?: results.firstOrNull { it.kind == CropMatch.Kind.REVIEW }
            ?: results.firstOrNull { it.kind == CropMatch.Kind.EXCLUDED }
            ?: results.firstOrNull { it.kind == CropMatch.Kind.OTHER }
            ?: results.first()
        res = res.copy(cropName = expr.text, viaList = expr.enumerated && res.kind == CropMatch.Kind.MATCH)

        // ---- 安全策 ----
        val k = TextNorm.key(expr.text)
        val targetKeys = (listOf(target.name) + target.aliases).map { TextNorm.key(it) }
        val mentionsTarget = expr.items.any { mentions(it, target, targetKeys) }
        if (mentionsTarget && res.kind != CropMatch.Kind.EXCLUDED && res.kind != CropMatch.Kind.OTHER && !(res.kind == CropMatch.Kind.MATCH && res.depth == 0)) {
            // 別の作物の除外リストに名前があるだけ（例: 「なばな類(こまつなを除く)」= OTHER）は無関係
            return res.copy(kind = CropMatch.Kind.REVIEW, reason = "作物名に「${target.name}」を含むが、個別登録・除外のどちらとも解釈できない")
        }
        if (res.kind == CropMatch.Kind.MATCH && (k.contains("除") || k.contains("ただし"))) {
            val term = expr.items.firstOrNull { hierarchy.resolve(it.identity)?.name == res.node?.name }
            if (term == null || (term.exclusions.isEmpty() && term.conditionExclusions.isEmpty())) {
                return res.copy(kind = CropMatch.Kind.REVIEW, reason = "「除く」等を含むが除外内容を読み取れない")
            }
        }
        val genericItem = expr.items.any { it.opaque || hierarchy.resolve(it.identity) == null && hierarchy.resolve(it.base) == null && reviewKeywords.any { kw -> TextNorm.key(it.text).contains(kw) } }
        if ((res.kind == CropMatch.Kind.UNKNOWN && reviewKeywords.any { k.contains(it) }) || (res.kind == CropMatch.Kind.OTHER && expr.enumerated && genericItem)) {
            return res.copy(kind = CropMatch.Kind.REVIEW, reason = "汎用的・説明的な作物名のため自動判定しない（ラベルで確認）")
        }
        return res
    }

    /**
     * 作物名の中に「選んだ作物」が（表で解決できない形で）出てくるか。
     * 表にある別の作物（ミニトマト・たまねぎ・なす科果菜類 など）は部分一致でも「出てくる」に数えない。
     */
    private fun mentions(t: CropNameParser.Term, target: CropNode, keys: List<String>): Boolean {
        val k = TextNorm.key(if (t.opaque) t.text else t.identity)
        if (t.opaque) return keys.any { k.contains(it) }
        val node = hierarchy.resolve(t.identity)
        if (node != null) {
            if (node.name == target.name) return true
        } else {
            // 表に無い名前: 「こまつな(漬物用)」のような限定付き、または表に無い作物名に選んだ作物名が含まれる
            val baseNode = hierarchy.resolve(t.base)
            if (baseNode?.name == target.name) return true
            if (baseNode == null && keys.any { k.contains(it) }) return true
        }
        return t.exclusions.any { mentions(it, target, keys) }
    }

    private fun termMatch(term: CropNameParser.Term, target: CropNode, depthOf: Map<String, Int>): CropMatch {
        val node = if (term.opaque) null else hierarchy.resolve(term.identity)
        if (node == null) {
            // 限定付き（「水田作物(水田畦畔)」「あぶらな科野菜(○○)」など）で表に無い場合は、カッコ前の名前で判断する
            val baseNode = if (term.opaque || term.qualifiers.isEmpty()) null else hierarchy.resolve(term.base)
            if (baseNode != null) {
                return if (depthOf.containsKey(baseNode.name))
                    CropMatch(term.text, CropMatch.Kind.REVIEW, baseNode, depthOf[baseNode.name]!!,
                        reason = "限定付きの群名「${term.identity}」が作物階層表に無く、${target.name}を含むか判定できない")
                else CropMatch(term.text, CropMatch.Kind.OTHER, node = baseNode, reason = "別の作物/群（限定付き）")
            }
            return CropMatch(term.text, CropMatch.Kind.UNKNOWN)
        }
        val depth = depthOf[node.name] ?: return CropMatch(term.text, CropMatch.Kind.OTHER, node = node, reason = "別の作物/群")
        val unknown = ArrayList<String>()
        for (e in term.exclusions) {
            val c = termMatch(e, target, depthOf)
            when (c.kind) {
                CropMatch.Kind.MATCH -> {
                    if (c.conditions.isNotEmpty()) {
                        return CropMatch(term.text, CropMatch.Kind.REVIEW, node, depth,
                            reason = "条件付きの除外「${e.text}」があるため自動判定しない")
                    }
                    val why = if (c.depth == 0) "除外リストに「${e.text}」"
                    else "除外リストに「${e.text}」（${c.node!!.name}は${target.name}を含む群）"
                    return CropMatch(term.text, CropMatch.Kind.EXCLUDED, node, depth, reason = why)
                }
                CropMatch.Kind.REVIEW -> return CropMatch(term.text, CropMatch.Kind.REVIEW, node, depth,
                    reason = "除外項目「${e.text}」を判定できない: ${c.reason}")
                CropMatch.Kind.UNKNOWN -> unknown.add(e.text)
                else -> {
                    // 選んだ作物が群（下位の作物を持つ）で、除外リストにその下位の作物がある
                    // （例: 群「非結球あぶらな科葉菜類」を選び「非結球あぶらな科葉菜類(こまつなを除く)」）
                    // → 群全体には使えないので除外する。個別の作物を選んだときは今までどおり（下位は無いので変わらない）。
                    val ex = if (e.opaque) null else (hierarchy.resolve(e.identity) ?: hierarchy.resolve(e.base))
                    if (ex != null && ex.name in descendantsOfTarget.getOrPut(target.name) { hierarchy.descendants(target.name).map { it.name }.toHashSet() }) {
                        return CropMatch(term.text, CropMatch.Kind.EXCLUDED, node, depth,
                            reason = "除外リストに「${e.text}」（${target.name}の下位の作物）があるため、${target.name}全体には使えない")
                    }
                }
            }
        }
        val conds = term.conditions + term.conditionExclusions.map { "${it}を除く" }
        val reason = if (depth == 0) "個別登録" else "群登録（${node.name}）"
        return CropMatch(term.text, CropMatch.Kind.MATCH, node, depth, reason, conds, unknownExclusions = unknown)
    }
}
