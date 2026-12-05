package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test
import java.io.StringReader

class ParserAndDedupTest {
    @Test fun parseExclusion() {
        val t = CropNameParser.parse("野菜類(施設栽培、ただし、いちごを除く)").items.single()
        assertEquals("野菜類", t.identity)
        assertEquals(listOf("施設栽培"), t.conditions)
        assertEquals(listOf("いちご"), t.exclusions.map { it.text })
    }
    @Test fun parseQualifierBecomesIdentity() {
        val t = CropNameParser.parse("あぶらな科野菜(花蕾及び茎)").items.single()
        assertEquals("あぶらな科野菜(花蕾及び茎)", t.identity)
        assertTrue(t.exclusions.isEmpty())
    }
    @Test fun parseNested() {
        val t = CropNameParser.parse("野菜類(だいこん、豆類(種実、ただし、らっかせいを除く)、いも類を除く)").items.single()
        assertEquals(listOf("だいこん", "豆類(種実、ただし、らっかせいを除く)", "いも類"), t.exclusions.map { it.text })
        val bean = t.exclusions[1]
        assertEquals("豆類(種実)", bean.identity)
        assertEquals(listOf("らっかせい"), bean.exclusions.map { it.text })
    }
    @Test fun parseTwoGroups() {
        val t = CropNameParser.parse("うり類(漬物用)(しろうり、とうがんを除く)").items.single()
        assertEquals("うり類(漬物用)", t.identity)
        assertEquals(2, t.exclusions.size)
    }
    @Test fun parseEnumerated() {
        val e = CropNameParser.parse("稲､麦類､果樹類､野菜類､花き類､茶､芝\u3000等")
        assertTrue(e.enumerated)
        assertEquals(listOf("稲", "麦類", "果樹類", "野菜類", "花き類", "茶", "芝"), e.items.map { it.text })
    }
    @Test fun unbalancedIsOpaque() {
        assertTrue(CropNameParser.parse("野菜類(トマトを除く").items.single().opaque)
    }
    @Test fun normalizationKey() {
        assertEquals(TextNorm.key("こまつな"), TextNorm.key("ｺﾏﾂﾅ"))
        assertEquals(TextNorm.key("非結球あぶらな科葉菜類(こまつなを除く)"), TextNorm.key("非結球あぶらな科葉菜類（こまつなを除く）"))
        assertEquals("野菜類(いちご、トマト)", TextNorm.display("野菜類(いちご､ﾄﾏﾄ)"))
    }
    @Test fun csvQuoted() {
        val rows = Csv.parseAll(StringReader("a,\"b,c\",\"d\"\"e\"\r\n1,2,3\n"))
        assertEquals(listOf(listOf("a", "b,c", "d\"e"), listOf("1", "2", "3")), rows)
    }
    @Test fun hierarchyRejectsMissingParent() {
        try { CropHierarchy.parse(StringReader("作物名,親\nこまつな,存在しない群\n")); fail() } catch (e: IllegalArgumentException) {}
    }

    private fun row(id: Long, reg: Int, pest: String, crop: String): AppRow {
        val r = CropMatcher(TestData.hierarchy).classify(crop, "こまつな")
        return AppRow(id, reg, "農薬$reg", "殺虫剤", "成分", crop, pest, r)
    }
    @Test fun dedupPrefersIndividual() {
        val rows = Dedup.mark(listOf(
            row(1, 100, "アブラムシ類", "こまつな"),
            row(2, 100, "アブラムシ類", "非結球あぶらな科葉菜類"),
            row(3, 100, "ｱﾌﾞﾗﾑｼ類", "野菜類"), // 表記ゆれも同じ病害虫とみなす
            row(4, 100, "コナガ", "非結球あぶらな科葉菜類"), // 個別登録が無い病害虫は群登録を表示
            row(5, 200, "アブラムシ類", "野菜類"),            // 別の農薬
        ))
        assertEquals(listOf(-1, 0, 0, -1, -1), rows.map { it.shadowedBy })
    }
}
