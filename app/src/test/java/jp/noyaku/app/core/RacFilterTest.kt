package jp.noyaku.app.core

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class RacFilterTest {
    private val rac: RacTable by lazy {
        File(TestData.root, "app/src/main/assets/rac_codes.csv").reader(Charsets.UTF_8).use { RacTable.parse(it) }
    }

    private fun keys(use: String, vararg ings: String) = RacFilter.keys(ings.toList(), use, rac)

    @Test fun parseCodeKinds() {
        assertEquals(mapOf('*' to "11"), RacFilter.parseCode("11"))
        assertEquals(mapOf('I' to "UN", 'F' to "M3"), RacFilter.parseCode("UN(I*), M3(F*)"))
        assertEquals(mapOf('I' to "8F", 'F' to "-", 'H' to "-"), RacFilter.parseCode("8F(I*),-(F*),-(H*)"))
        assertTrue(RacFilter.parseCode(null).isEmpty())
    }

    @Test fun plainCodesGetUseKind() {
        assertEquals(setOf("F|11"), keys("殺菌剤", "アゾキシストロビン"))
        assertEquals(setOf("I|4A"), keys("殺虫剤", "クロチアニジン"))
    }

    @Test fun markedCodesPickTheKindOfTheProduct() {
        assertEquals(setOf("F|M3"), keys("殺菌剤", "マンゼブ"))
        assertEquals(setOf("I|UN"), keys("殺虫剤", "マンゼブ"))
    }

    @Test fun mixedIngredientsMatchOnAnyIngredient() {
        val k = keys("殺菌剤", "アゾキシストロビン", "ジメトモルフ")
        assertEquals(setOf("F|11", "F|40"), k)
        assertTrue("F|40" in k && "F|11" in k)
    }

    @Test fun insecticideFungicideUsesTraitKind() {
        val kind = { n: String -> if (n == "クロチアニジン") "殺虫" else "殺菌" }
        val k = RacFilter.keys(listOf("クロチアニジン", "アゾキシストロビン"), "殺虫殺菌剤", rac, kind)
        assertEquals(setOf("I|4A", "F|11"), k)
    }

    @Test fun kindsKeepFracAndIracApart() {
        // 同じ番号でも FRAC と IRAC は別の選択肢
        assertNotEquals(RacFilter.key('F', "4"), RacFilter.key('I', "4"))
        val opts = RacFilter.options(listOf(setOf("F|4"), setOf("I|4"), setOf("F|4")))
        assertEquals(listOf("殺菌 4" to 2, "殺虫 4" to 1), opts.map { it.label to it.count })
    }

    @Test fun optionsAreOrderedAndCounted() {
        val sets = listOf(setOf("F|11"), setOf("F|M3", "F|11"), setOf("F|3"), setOf("F|40"))
        val opts = RacFilter.options(sets)
        assertEquals(listOf("殺菌 3", "殺菌 11", "殺菌 40", "殺菌 M3"), opts.map { it.label })
        assertEquals(2, opts.first { it.key == "F|11" }.count)
    }

    @Test fun applyIncludeExcludeAndNoSelection() {
        val items = listOf("a", "b", "c", "d")
        val sets = listOf(setOf("F|11"), setOf("F|M3", "F|11"), setOf("F|3"), emptySet())
        assertEquals(items, RacFilter.apply(items, sets, emptySet(), false))
        assertEquals(listOf("a", "b"), RacFilter.apply(items, sets, setOf("F|11"), false))
        assertEquals(listOf("a", "b", "c"), RacFilter.apply(items, sets, setOf("F|11", "F|3"), false))
        assertEquals(listOf("c", "d"), RacFilter.apply(items, sets, setOf("F|11"), true))
    }

    @Test fun selectionSurvivesReSorting() {
        // 絞り込みは並べ替え後の一覧に適用するだけなので、並び順を変えても同じ集合が残る
        val items = listOf("a", "b", "c")
        val sets = listOf(setOf("F|11"), setOf("F|3"), setOf("F|11"))
        val byName = RacFilter.apply(items, sets, setOf("F|11"), false)
        val rev = items.reversed(); val revSets = sets.reversed()
        val reversed = RacFilter.apply(rev, revSets, setOf("F|11"), false)
        assertEquals(byName.toSet(), reversed.toSet())
    }

    @Test fun unknownAndNonClassifiedCodes() {
        assertTrue(keys("殺菌剤", "存在しない成分名XYZ").isEmpty())
        assertEquals(setOf("*|対象外"), keys("その他", "1-ナフタレン酢酸ナトリウム"))
    }

    @Test fun describeText() {
        assertEquals("すべて", RacFilter.describe(emptySet(), false))
        assertEquals("殺菌 11 のみ", RacFilter.describe(setOf("F|11"), false))
        assertEquals("殺菌 11 を除く", RacFilter.describe(setOf("F|11"), true))
    }
}
