package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

/** v0.5.3: 追加した野菜の品目と、作物群「非結球あぶらな科葉菜類」の判定。 */
class AddedCropsTest {
    private val h = TestData.hierarchy
    private val m = CropMatcher(h)
    private val group = "非結球あぶらな科葉菜類"

    private fun products(crop: String) = Grouping.byProduct(TestData.search(crop).filter { it.shadowedBy < 0 }).map { it.name }.toSet()

    @Test fun addedCropsAreSelectableAndGrouped() {
        val cats = h.categories
        assertEquals(listOf("果菜類", "葉茎菜類", "根菜類", "豆類"), cats.keys.toList())
        assertEquals(69, h.selectableCrops.size)
        val added = mapOf(
            "果菜類" to listOf("にがうり", "とうがらし"),
            "葉茎菜類" to listOf(group, "みずな", "なばな類", "ルッコラ", "ケール", "タアサイ", "非結球はくさい", "非結球レタス", "カリフラワー",
                "メキャベツ", "セルリー", "パセリ", "みつば", "しそ", "モロヘイヤ", "ふき", "うど", "わけぎ", "あさつき"),
            "根菜類" to listOf("はつかだいこん", "らっきょう", "こんにゃく", "れんこん"),
        )
        for ((cat, names) in added) for (n in names) assertTrue("$cat に $n", cats[cat]!!.any { it.name == n })
        // 既存の並びは先頭のまま
        assertEquals("こまつな", cats["葉茎菜類"]!!.first().name)
    }

    @Test fun everyAddedCropReturnsResults() {
        for (c in h.selectableCrops) {
            val n = products(c.name).size
            assertTrue("${c.name} の結果が少なすぎる: $n", n >= 100)
        }
    }

    @Test fun groupIsRecognizedAsGroup() {
        assertTrue(h.isGroup(group))
        assertFalse(h.isGroup("こまつな"))
        val d = h.descendants(group).map { it.name }
        assertTrue(d.containsAll(listOf("こまつな", "みずな", "チンゲンサイ", "なばな類")))
    }

    @Test fun groupIncludesItselfAndParents() {
        assertEquals(CropMatch.Kind.MATCH, m.classify(group, group).kind)
        assertEquals(CropMatch.Kind.MATCH, m.classify("あぶらな科野菜", group).kind)
        assertEquals(CropMatch.Kind.MATCH, m.classify("葉菜類", group).kind)
        assertEquals(CropMatch.Kind.MATCH, m.classify("野菜類", group).kind)
    }

    @Test fun groupDoesNotIncludeIndividualMemberCrops() {
        for (member in listOf("こまつな", "みずな", "チンゲンサイ", "なばな類")) {
            assertNotEquals("$member の個別登録は群に含めない", CropMatch.Kind.MATCH, m.classify(member, group).kind)
        }
    }

    @Test fun groupRegistrationExcludingAMemberIsExcludedForTheGroup() {
        for (name in listOf(
            "非結球あぶらな科葉菜類(こまつなを除く)",
            "非結球あぶらな科葉菜類(チンゲンサイを除く)",
            "非結球あぶらな科葉菜類(みずな、非結球はくさいを除く)",
            "あぶらな科野菜(キャベツ、こまつなを除く)",
        )) {
            assertEquals("$name", CropMatch.Kind.EXCLUDED, m.classify(name, group).kind)
        }
        // 群の外の作物を除くだけなら群全体に使える
        assertEquals(CropMatch.Kind.MATCH, m.classify("野菜類(いちごを除く)", group).kind)
    }

    @Test fun memberCropsKeepTheirBehaviour() {
        // こまつなを選んだときは従来どおり: 群登録は含み、「こまつなを除く」は除外
        assertEquals(CropMatch.Kind.MATCH, m.classify(group, "こまつな").kind)
        assertEquals(CropMatch.Kind.EXCLUDED, m.classify("非結球あぶらな科葉菜類(こまつなを除く)", "こまつな").kind)
        assertEquals(CropMatch.Kind.MATCH, m.classify("非結球あぶらな科葉菜類(チンゲンサイを除く)", "こまつな").kind)
    }

    @Test fun groupProductsAreSubsetOfEachMember() {
        val g = products(group)
        for (member in listOf("こまつな", "みずな", "チンゲンサイ")) {
            val mp = products(member)
            assertTrue("$member: 群の結果が個別作物の結果に含まれない", mp.containsAll(g))
            assertTrue("$member の方が多い", mp.size > g.size)
        }
    }
}
