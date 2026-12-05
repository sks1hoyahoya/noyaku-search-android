package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

/** 作物階層展開・除外判定のテスト。作物名は FAMIC データ（2026年12月1日掲載分）に実在する文字列を使う。 */
class CropMatcherTest {
    private val h = TestData.hierarchy
    private val m = CropMatcher(h)
    private fun c(name: String) = m.classify(name, "こまつな")

    private fun assertMatch(name: String, level: String, depth: Int) {
        val r = c(name)
        assertEquals("$name → ${r.reason}", CropMatch.Kind.MATCH, r.kind)
        assertEquals(name, level, r.node!!.name)
        assertEquals(name, depth, r.depth)
    }
    private fun assertExcluded(name: String) {
        val r = c(name)
        assertEquals("$name → ${r.reason}", CropMatch.Kind.EXCLUDED, r.kind)
    }
    private fun assertNotIncluded(name: String) {
        val r = c(name)
        assertNotEquals("$name は含めてはいけない (${r.reason})", CropMatch.Kind.MATCH, r.kind)
    }

    // ---------- 階層 ----------
    @Test fun hierarchyChain() {
        val chain = h.selfAndAncestors("こまつな").map { it.first.name to it.second }
        assertEquals(listOf("こまつな" to 0, "非結球あぶらな科葉菜類" to 1, "あぶらな科野菜" to 2, "葉菜類" to 2, "野菜類" to 3), chain)
    }

    // ---------- 個別・群登録（含める） ----------
    @Test fun individual() = assertMatch("こまつな", "こまつな", 0)
    @Test fun groupPlain() {
        assertMatch("非結球あぶらな科葉菜類", "非結球あぶらな科葉菜類", 1)
        assertMatch("あぶらな科野菜", "あぶらな科野菜", 2)
        assertMatch("野菜類", "野菜類", 3)
        assertMatch("葉菜類", "葉菜類", 2) // 現データには無いが仕様書の階層
    }
    @Test fun groupWithUnrelatedExclusions() {
        assertMatch("非結球あぶらな科葉菜類(チンゲンサイを除く)", "非結球あぶらな科葉菜類", 1)
        assertMatch("非結球あぶらな科葉菜類(ケール、からしな、ルッコラ、四川搾菜(茎葉)、畑わさび、畑わさび(葉)を除く)", "非結球あぶらな科葉菜類", 1)
        assertMatch("非結球あぶらな科葉菜類(みずな、非結球はくさいを除く)", "非結球あぶらな科葉菜類", 1)
        assertMatch("野菜類(はくさいを除く)", "野菜類", 3)
        assertMatch("野菜類(トマト、ミニトマトを除く)", "野菜類", 3)
        assertMatch("野菜類(豆類(種実)を除く)", "野菜類", 3)
    }
    @Test fun nestedParenthesesInExclusionList() {
        // 入れ子の「ただし、…を除く」を含む長い除外リスト（こまつなは入っていない）
        assertMatch("野菜類(えだまめ、キャベツ、はつかだいこん、だいこん、とうがらし類、にんじん、ピーマン、ねぎ、たまねぎ、アスパラガス、オリーブ(葉)、きゅうり、たらのき、トマト、なす、びわ(葉)、ほうれんそう、レタス、薬用にんじん、豆類(種実、ただし、らっかせいを除く)、かんしょを除く)", "野菜類", 3)
    }
    @Test fun cultivationConditions() {
        val r = c("野菜類(施設栽培、ただし、トマト、ミニトマトを除く)")
        assertEquals(CropMatch.Kind.MATCH, r.kind); assertEquals(listOf("施設栽培"), r.conditions)
        assertEquals(listOf("露地栽培"), c("野菜類(露地栽培)").conditions)
        assertEquals(listOf("水耕栽培"), c("野菜類(水耕栽培)").conditions)
    }
    @Test fun enumeratedList() {
        val r = c("稲、麦類、果樹類、野菜類、花き類、茶、芝 等")
        assertEquals(CropMatch.Kind.MATCH, r.kind); assertTrue(r.viaList); assertEquals("野菜類", r.node!!.name)
        assertMatch("果樹類、野菜類、花き類・観葉植物、その他の一般畑作物", "野菜類", 3)
    }

    // ---------- 除外（含めない） ----------
    @Test fun excludedDirectly() {
        assertExcluded("非結球あぶらな科葉菜類(こまつなを除く)")
        assertExcluded("非結球あぶらな科葉菜類(こまつな、チンゲンサイを除く)")
        assertExcluded("非結球あぶらな科葉菜類(なばな類、のざわな、チンゲンサイ、こまつなを除く)") // 末尾
        assertExcluded("非結球あぶらな科葉菜類(非結球メキャベツ、こまつな、非結球はくさい、なばな類、チンゲンサイ、みずなを除く)") // 途中
        assertExcluded("あぶらな科野菜(キャベツ、こまつなを除く)") // 上位群での除外
    }
    @Test fun excludedViaGroupInExclusionList() {
        // こまつなを含む群（非結球あぶらな科葉菜類）が除外リストにある
        assertExcluded("野菜類(いちご、はくさい、アスパラガス、セルリー、非結球あぶらな科葉菜類、キャベツ、レタス、非結球レタス、ふき、れんこんを除く)")
        assertExcluded("野菜類(結球あぶらな科葉菜類、非結球あぶらな科葉菜類、あぶらな科野菜(花蕾及び茎)、だいこん、ねぎ、トマト、ミニトマト、なすを除く)")
    }
    @Test fun rawHalfWidthAndFullWidthVariants() {
        // FAMIC の生データ（半角カナ・半角読点）と、全角カッコ・空白入りの表記ゆれ
        assertExcluded("非結球あぶらな科葉菜類(こまつな､ﾁﾝｹﾞﾝｻｲを除く)")
        assertExcluded("非結球あぶらな科葉菜類（こまつなを除く）")
        assertExcluded("非結球アブラナ科葉菜類 （ コマツナ を除く）")
        assertExcluded("あぶらな科野菜(ｷｬﾍﾞﾂ､こまつなを除く)")
        assertExcluded("野菜類（非結球あぶらな科葉菜類を除く）")
        assertExcluded("野菜類(あぶらな科野菜を除く)")
        assertExcluded("野菜類(キャベツ及びこまつなを除く)")
        assertMatch("ｺﾏﾂﾅ", "こまつな", 0)
        assertMatch("小松菜", "こまつな", 0)
    }
    @Test fun doubleNegationInsideExclusionList() {
        // 除外項目そのものが「こまつなを除く」群 → 論理上はこまつなは外側の群に含まれたままだが、
        // 紛らわしい表記なので安全策で REVIEW（検索結果には出さず「要確認」に出す）
        assertEquals(CropMatch.Kind.REVIEW, c("野菜類(非結球あぶらな科葉菜類(こまつなを除く)を除く)").kind)
    }
    @Test fun otherGroupsNotIncluded() {
        assertNotIncluded("結球あぶらな科葉菜類")
        assertNotIncluded("結球あぶらな科葉菜類(はくさい、キャベツを除く)")
        assertNotIncluded("あぶらな科野菜(花蕾及び茎)")
        assertNotIncluded("しそ科葉菜類")
        assertNotIncluded("せり科葉菜類(セルリーを除く)")
        assertNotIncluded("なばな類")
        assertNotIncluded("はくさい")
        assertNotIncluded("水田作物(水田畦畔)")
    }
    @Test fun genericNamesGoToReview() {
        assertEquals(CropMatch.Kind.REVIEW, c("コナガ、オオタバコガが加害する農作物等").kind)
        assertEquals(CropMatch.Kind.REVIEW, c("畑作物").kind)
        assertEquals(CropMatch.Kind.REVIEW, c("果樹、野菜等で薬液のつきやすい作物").kind)
        assertEquals(CropMatch.Kind.REVIEW, c("果実、野菜、種苗等").kind)
    }
    @Test fun uninterpretableMentionGoesToReview() {
        assertEquals(CropMatch.Kind.REVIEW, c("こまつな(漬物用)").kind)
        assertEquals(CropMatch.Kind.REVIEW, c("野菜類(こまつな(水耕栽培)を除く)").kind)
        assertEquals(CropMatch.Kind.REVIEW, c("あぶらな科野菜(葉)").kind)
    }

    // ---------- 実データ全件の検査 ----------
    @Test fun everyRealNameMentioningKomatsunaIsIndividualOrExcluded() {
        val names = TestData.cropNames.keys.filter { TextNorm.key(it).contains("こまつな") }
        assertTrue(names.size >= 15)
        for (n in names) {
            val r = c(n)
            assertTrue("$n → ${r.kind} ${r.reason}", (r.kind == CropMatch.Kind.MATCH && r.depth == 0) || r.kind == CropMatch.Kind.EXCLUDED)
        }
    }
    @Test fun noRealNameIsLeftForReviewBecauseOfParsing() {
        // 実データで REVIEW になるのは「汎用的な記載」だけ（除外表現の解釈失敗は 0 件）
        val bad = TestData.cropNames.keys.map { c(it) }.filter { it.kind == CropMatch.Kind.REVIEW && !it.reason.startsWith("汎用的") }
        assertEquals(bad.joinToString("\n") { it.cropName + " : " + it.reason }, 0, bad.size)
    }
    @Test fun everyMatchedNameIsChainNodeAndHasNoChainNodeInExclusions() {
        val chain = h.selfAndAncestors("こまつな").map { it.first.name }.toSet()
        val r = CropReport.build(h, "こまつな", TestData.cropNames)
        for (x in r.matched) {
            assertTrue(x.cropName, x.node!!.name in chain)
            for (t in CropNameParser.parse(x.cropName).items) for (e in t.exclusions) {
                val en = h.resolve(e.identity)?.name
                assertFalse("${x.cropName} の除外「${e.text}」はこまつなの階層", en != null && en in chain)
            }
        }
    }
    @Test fun realDataCounts() {
        val r = CropReport.build(h, "こまつな", TestData.cropNames)
        val byLevel = r.levels.associate { it.first.name to r.rowsAt(it.first) }
        // 2026年12月1日掲載データでの値（データ更新で変わるので、ずれたら docs/crop_report を見直す）
        assertEquals(172, byLevel["こまつな"])
        assertEquals(184, byLevel["非結球あぶらな科葉菜類"])
        assertEquals(5, byLevel["あぶらな科野菜"])
        assertEquals(0, byLevel["葉菜類"])
        assertEquals(540, byLevel["野菜類"])
        assertEquals(16, r.excluded.size)
        assertEquals(110, r.excluded.sumOf { r.rows(it) })
    }
}
