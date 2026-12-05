package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

class PopularityTest {
    @Test fun gfSeries() {
        assertTrue(HomeGarden.isHome("GFベンレート水和剤", "水和剤"))
        assertTrue(HomeGarden.isHome("GFオルトラン液剤", "液剤"))
        assertTrue(HomeGarden.isHome("ＧＦワイドヒッター顆粒水和剤", "水和剤")) // NFKC
        assertEquals(listOf("GFシリーズ"), HomeGarden.reasons("GFダコニールアルファ", "水和剤"))
        assertFalse(HomeGarden.isHome("ベンレート水和剤", "水和剤"))
    }

    @Test fun benikaSpraysOnly() {
        assertTrue(HomeGarden.isHome("ベニカXファインスプレー", "水和剤"))
        assertTrue(HomeGarden.isHome("ベニカベジフルスプレー", "液剤"))
        assertTrue(HomeGarden.isHome("ベニカX", "エアゾル"))
        assertTrue(HomeGarden.isHome("ベニカXファインエアゾール", "エアゾル"))
        assertTrue(HomeGarden.isHome("パイベニカVスプレー", "乳剤"))
        // 依頼は「ベニカのスプレー」。乳剤・粒剤は下げない
        assertFalse(HomeGarden.isHome("ベニカ粒剤", "粒剤"))
        assertFalse(HomeGarden.isHome("ベニカX乳剤", "乳剤"))
        assertFalse(HomeGarden.isHome("ベニカ水溶剤", "水溶剤"))
        assertFalse(HomeGarden.isHome("ベニカベジフル乳剤", "乳剤"))
    }

    @Test fun readyToUseSpraysAndAl() {
        assertTrue(HomeGarden.isHome("ガーデンアシストVスプレー", "液剤"))
        assertTrue(HomeGarden.isHome("カダンK", "エアゾル"))
        assertTrue(HomeGarden.isHome("ラウンドアップマックスロードAL", "液剤"))
        assertTrue(HomeGarden.isHome("ラウンドアップマックスロードALIII", "液剤"))
        assertTrue(HomeGarden.isHome("サンヨーール液剤AL".replace("ヨーー","ヨー"), "液剤") || HomeGarden.isHome("サンヨール液剤AL", "液剤"))
        assertTrue(HomeGarden.isHome("グリホエースAL", "液剤"))
        // ポリオキシンAL は成分・ブランド名
        assertFalse(HomeGarden.isHome("ポリオキシンAL水和剤", "水和剤"))
        assertFalse(HomeGarden.isHome("日農ポリオキシンAL乳剤", "乳剤"))
        assertFalse(HomeGarden.isHome("モスピラン顆粒水溶剤", "水溶剤"))
        assertFalse(HomeGarden.isHome("ベンレート水和剤", "水和剤"))
    }

    @Test fun popularSortDemotesHomeGarden() {
        val node = CropNode("こまつな", emptyList(), emptyList(), true, "")
        fun g(name: String) = ProductGroup(name, listOf(AppRow(1, 1, name, "殺菌剤", "", "こまつな", "べと病",
            CropMatch("こまつな", CropMatch.Kind.MATCH, node = node, depth = 0))))
        val groups = listOf(g("GFベンレート水和剤"), g("ベンレート水和剤"), g("AAA水和剤"))
        val rank = mapOf(
            "GFベンレート水和剤" to ProductRank(95, 90, 230, true, listOf("GFシリーズ")),
            "ベンレート水和剤" to ProductRank(99, 96, 269, false),
            "AAA水和剤" to ProductRank(10, 1, 1, false),
        )
        val popular = Popularity.sort(groups, ProductSort.POPULAR) { rank.getValue(it.name) }
        assertEquals(listOf("ベンレート水和剤", "AAA水和剤", "GFベンレート水和剤"), popular.map { it.name })
        val byName = Popularity.sort(groups, ProductSort.NAME) { rank.getValue(it.name) }
        assertEquals(listOf("AAA水和剤", "GFベンレート水和剤", "ベンレート水和剤"), byName.map { it.name })
    }
}
