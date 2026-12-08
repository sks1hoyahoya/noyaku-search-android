package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

/** v0.2.0 で追加した作物の階層展開・除外判定、病害虫の分類、農薬ごとのまとめのテスト。作物名は FAMIC 実データの文字列。 */
class NewCropsTest {
    private val h = TestData.hierarchy
    private val m = CropMatcher(h)

    private fun kind(name: String, crop: String): CropMatch {
        assertTrue("「$name」が実データに無い", TestData.cropNames.containsKey(name))
        return m.classify(name, crop)
    }
    private fun assertMatch(name: String, crop: String, level: String, depth: Int) {
        val r = kind(name, crop)
        assertEquals("$crop / $name → ${r.reason}", CropMatch.Kind.MATCH, r.kind)
        assertEquals("$crop / $name", level, r.node!!.name)
        assertEquals("$crop / $name", depth, r.depth)
    }
    private fun assertExcluded(name: String, crop: String) =
        assertEquals("$crop / $name", CropMatch.Kind.EXCLUDED, kind(name, crop).kind)
    private fun assertNotIncluded(name: String, crop: String) =
        assertNotEquals("$crop / $name は含めてはいけない", CropMatch.Kind.MATCH, kind(name, crop).kind)

    private fun chain(c: String) = h.selfAndAncestors(c).map { it.first.name to it.second }

    @Test fun chains() {
        assertEquals(listOf("トマト" to 0, "なす科果菜類" to 1, "なす科野菜" to 2, "野菜類" to 2), chain("トマト"))
        assertEquals(listOf("きゅうり" to 0, "うり類(未成熟)" to 1, "うり類" to 2, "うり科野菜" to 3, "野菜類" to 3), chain("きゅうり"))
        assertEquals(listOf("メロン" to 0, "うり類(成熟)" to 1, "うり類" to 2, "うり科野菜" to 3, "野菜類" to 3), chain("メロン"))
        assertEquals(listOf("えだまめ" to 0, "豆類(未成熟)" to 1, "豆類" to 2, "野菜類" to 2), chain("えだまめ"))
        assertEquals(listOf("だいず" to 0, "豆類(種実)" to 1, "豆類" to 2, "野菜類" to 2), chain("だいず"))
        assertEquals(listOf("ねぎ" to 0, "鱗茎類(葉物)" to 1, "鱗茎類" to 2, "野菜類" to 3), chain("ねぎ"))
        assertEquals(listOf("ばれいしょ" to 0, "いも類" to 1, "野菜類" to 2), chain("ばれいしょ"))
        assertEquals(listOf("いちご" to 0, "野菜類" to 1), chain("いちご"))
        // こまつなの階層は v0.1 と同じ
        assertEquals(listOf("こまつな" to 0, "非結球あぶらな科葉菜類" to 1, "あぶらな科野菜" to 2, "葉菜類" to 2, "野菜類" to 3), chain("こまつな"))
    }

    @Test fun everySelectableCropHasCategoryAndReachesVegetables() {
        val cats = h.categories
        assertEquals(listOf("果菜類", "葉茎菜類", "根菜類", "豆類"), cats.keys.toList())
        for ((_, crops) in cats) {
            assertTrue(crops.size in 8..40)   // v0.5.3 で品目を追加（葉茎菜類 31）
            for (c in crops) assertTrue(c.name, h.selfAndAncestors(c.name).any { it.first.name == "野菜類" })
        }
    }

    @Test fun tomato() {
        assertMatch("トマト", "トマト", "トマト", 0)
        assertExcluded("なす科果菜類(なす、トマト、ミニトマト、ピーマンを除く)", "トマト")
        assertExcluded("野菜類(いちご、トマト、ミニトマトを除く)", "トマト")
        assertNotIncluded("ミニトマト", "トマト")
        val r = kind("なす科果菜類(施設栽培)", "トマト")
        assertEquals(CropMatch.Kind.MATCH, r.kind); assertEquals(1, r.depth); assertEquals(listOf("施設栽培"), r.conditions)
    }

    @Test fun pepperAndShishito() {
        assertMatch("ピーマン及びとうがらし類", "ピーマン", "ピーマン及びとうがらし類", 1)
        assertNotIncluded("とうがらし類", "ピーマン")               // とうがらし類 はピーマンを含まない
        assertNotIncluded("とうがらし類(ししとうを除く)", "ピーマン")
        assertMatch("とうがらし類", "ししとう", "とうがらし類", 1)
        assertExcluded("とうがらし類(ししとうを除く)", "ししとう")
    }

    @Test fun cucurbits() {
        assertExcluded("うり科野菜(すいか、きゅうり、メロン、にがうり、うり類(漬物用)を除く)", "きゅうり")
        assertExcluded("うり科野菜(すいか、きゅうり、メロン、にがうり、うり類(漬物用)を除く)", "メロン")
        assertMatch("うり科野菜(すいか、きゅうり、メロン、にがうり、うり類(漬物用)を除く)", "かぼちゃ", "うり科野菜", 3)
        assertMatch("うり類(未成熟)", "きゅうり", "うり類(未成熟)", 1)
        assertNotIncluded("うり類(未成熟)", "メロン")
        assertMatch("うり類(成熟)", "メロン", "うり類(成熟)", 1)
        assertNotIncluded("うり類(漬物用)", "メロン")              // 漬物用メロンはメロンとは別の作物
        assertNotIncluded("うり類(漬物用、ただし、漬物用メロンを除く)", "メロン")
    }

    @Test fun beansImmatureAndDry() {
        assertExcluded("豆類(種実、ただし、だいずを除く)", "だいず")
        assertMatch("豆類(種実、ただし、いんげんまめを除く)", "だいず", "豆類(種実)", 1)
        assertNotIncluded("豆類(未成熟)", "だいず")
        assertNotIncluded("豆類(種実)", "えだまめ")
        assertExcluded("野菜類(豆類(種実)を除く)", "だいず")       // 群（豆類(種実)）が除外リストにある
        assertMatch("野菜類(豆類(種実)を除く)", "えだまめ", "野菜類", 2)
        assertExcluded("野菜類(豆類(未成熟)を除く)", "えだまめ")
        assertExcluded("豆類(未成熟、ただし、えだまめ、さやいんげん、未成熟そらまめを除く)", "えだまめ")
        assertMatch("豆類(未成熟、ただし、えだまめ、さやいんげん、未成熟そらまめを除く)", "さやえんどう", "豆類(未成熟)", 1)
        assertNotIncluded("豆類(未成熟、ただし、えだまめ、さやいんげん、未成熟そらまめを除く)", "そらまめ")
    }

    @Test fun potatoes() {
        assertExcluded("いも類(ばれいしょ、かんしょ、やまのいも、さといも、こんにゃく、みずいもを除く)", "ばれいしょ")
        assertExcluded("野菜類(いも類を除く)", "さといも")
        assertMatch("いも類(かんしょを除く)", "ばれいしょ", "いも類", 1)
        assertExcluded("いも類(かんしょを除く)", "かんしょ")
    }

    @Test fun alliums() {
        assertMatch("鱗茎類(たまねぎ、にら(花茎)を除く)", "ねぎ", "鱗茎類", 2)
        assertMatch("鱗茎類(たまねぎ、にら(花茎)を除く)", "にら", "鱗茎類", 2) // にら(花茎) は にら と別の作物
        assertExcluded("鱗茎類(たまねぎ、にら(花茎)を除く)", "たまねぎ")
        assertMatch("鱗茎類(根物、ただし、にんにく、らっきょうを除く)", "たまねぎ", "鱗茎類(根物)", 1)
        assertExcluded("鱗茎類(根物、ただし、にんにく、らっきょうを除く)", "にんにく")
        assertNotIncluded("鱗茎類(根物)", "ねぎ")
        assertEquals(CropMatch.Kind.REVIEW, kind("ねぎ類", "ねぎ").kind)  // 旧来の群で範囲が確かでない
    }

    @Test fun brassicas() {
        assertExcluded("結球あぶらな科葉菜類(はくさい、キャベツを除く)", "キャベツ")
        assertNotIncluded("結球あぶらな科葉菜類(はくさい、キャベツを除く)", "ブロッコリー")
        assertExcluded("あぶらな科野菜(キャベツ、こまつなを除く)", "キャベツ")
        assertMatch("あぶらな科野菜(キャベツ、こまつなを除く)", "だいこん", "あぶらな科野菜", 1)
        assertExcluded("はなやさい類(ブロッコリーを除く)", "ブロッコリー")
        assertExcluded("レタス類(レタスを除く)", "レタス")
    }

    @Test fun uninterpretableGoesToReview() {
        assertEquals(CropMatch.Kind.REVIEW, kind("いちご(親株床)", "いちご").kind)
    }

    @Test fun realDataNoParsingFailuresForAnyCrop() {
        for (c in h.selectableCrops) {
            val r = TestData.report(c.name)
            val bad = r.review.filter { !it.reason.startsWith("汎用的") && !it.reason.startsWith("作物名に") }
            assertEquals(c.name + ": " + bad.joinToString { it.cropName + " " + it.reason }, 0, bad.size)
            // 該当した群の除外リストに、その作物の階層の名前が入っていない
            val chainNames = h.selfAndAncestors(c.name).map { it.first.name }.toSet()
            for (x in r.matched) for (t in CropNameParser.parse(x.cropName).items) if (h.resolve(t.identity)?.name == x.node?.name) for (e in t.exclusions) {
                val en = h.resolve(e.identity)?.name
                assertFalse("${c.name}: ${x.cropName} の除外「${e.text}」", en != null && en in chainNames && e.exclusions.isEmpty())
            }
        }
    }

    // ---------- 病害虫の分類 ----------
    @Test fun pestClassification() {
        fun k(p: String, u: String) = PestClass.classify(p, u)
        assertEquals(PestClass.Kind.DISEASE, k("べと病", "殺菌剤"))
        assertEquals(PestClass.Kind.DISEASE, k("立枯病", "殺虫剤"))          // 土壌くん蒸剤（用途は殺虫剤）
        assertEquals(PestClass.Kind.DISEASE, k("苗立枯病(リゾクトニア菌)", "殺菌剤"))
        assertEquals(PestClass.Kind.PEST, k("ハダニ類", "殺菌剤"))           // 硫黄剤など（用途は殺菌剤）
        assertEquals(PestClass.Kind.PEST, k("コナガ", "殺虫剤"))
        assertEquals(PestClass.Kind.PEST, k("ハスモンヨトウ雄成虫", "その他")) // フェロモン剤
        assertEquals(PestClass.Kind.PEST, k("ネコブセンチュウ", "殺菌剤"))
        assertEquals(PestClass.Kind.PEST, k("セスジスズメ", "殺虫剤"))
        assertEquals(PestClass.Kind.PEST, k("ダイコンサルハムシ", "殺虫剤"))
        assertEquals(PestClass.Kind.DISEASE, k("うどんこ病", "殺虫殺菌剤"))
        assertEquals(PestClass.Kind.PEST, k("アブラムシ類", "殺虫殺菌剤"))
        assertEquals(PestClass.Kind.OTHER, k("一年生雑草", "除草剤"))
        assertEquals(PestClass.Kind.OTHER, k("ヒルムシロ", "殺虫除草剤"))
        assertEquals(PestClass.Kind.PEST, k("イネミズゾウムシ", "殺虫除草剤"))
        assertEquals(PestClass.Kind.OTHER, k("ハト", "その他"))
        assertEquals(PestClass.Kind.OTHER, k("根の生育促進", "殺菌剤"))
        assertEquals(PestClass.Kind.OTHER, k("", "殺菌剤"))
        assertEquals("苗立枯病", PestClass.groupName("苗立枯病(リゾクトニア菌)"))
        assertEquals("黒星病", PestClass.groupName("黒星病(開花後)"))
        assertEquals("センチュウ類", PestClass.groupName("センチュウ類(ハガレセンチュウを除く)"))
        assertEquals("べと病", PestClass.groupName("べと病"))
    }

    // ---------- 農薬ごとのまとめ ----------
    @Test fun eachProductAppearsOnce() {
        for (crop in listOf("こまつな", "トマト", "えだまめ")) {
            val rows = TestData.search(crop)
            val groups = Grouping.byProduct(rows)
            val names = groups.map { TextNorm.key(it.name) }
            assertEquals(crop, names.size, names.toSet().size)
            assertEquals(crop, rows.filter { it.shadowedBy < 0 }.map { TextNorm.key(it.name) }.toSet().size, groups.size)
            // 各グループの病害虫は、その農薬の（重複を除いた）行の病害虫を全部持つ
            for (g in groups) for (r in g.rows) if (r.pest.isNotBlank()) assertTrue(g.name, TextNorm.display(r.pest) in g.pests)
        }
    }

    @Test fun komatsunaDownyMildewList() {
        val rows = TestData.search("こまつな")
        val diseases = Grouping.pestStats(rows, PestClass.Kind.DISEASE)
        val bet = diseases.first { it.name == "べと病" }
        // 並びは登録農薬数の多い順
        assertEquals(diseases.map { it.products }, diseases.map { it.products }.sortedDescending())
        val list = Grouping.byProduct(Grouping.rowsForPest(rows, "べと病", PestClass.Kind.DISEASE))
        assertEquals(bet.products, list.size)
        // 除外された群登録（例: 非結球あぶらな科葉菜類(こまつなを除く)）の行は入らない
        for (g in list) for (r in g.rows) assertEquals(CropMatch.Kind.MATCH, r.match.kind)
        assertTrue(list.isNotEmpty())
    }
}
