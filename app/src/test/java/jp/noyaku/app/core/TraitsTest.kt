package jp.noyaku.app.core

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TraitsTest {
    private val table: TraitTable by lazy {
        File(TestData.root, "app/src/main/assets/ingredient_traits.csv").reader(Charsets.UTF_8).use { TraitTable.parse(it) }
    }

    private fun label(vararg ings: String, use: String = "殺菌剤") = table.summarize(ings.toList(), use)

    @Test fun protectiveOnlyIsYobou() {
        assertEquals("予", label("TPN").label)
        assertEquals("予", label("マンゼブ").label)
        assertEquals("予", label("塩基性塩化銅").label)
    }

    @Test fun curativeOnlyIsChiryou() {
        assertEquals("治", label("炭酸水素ナトリウム").label)
    }

    @Test fun bothIsYobouChiryou() {
        assertEquals("予/治", label("ベンチアバリカルブイソプロピル").label)
        assertEquals("予/治", label("チオファネートメチル").label)
        assertTrue(label("チオファネートメチル").systemic)
    }

    @Test fun ingredientLevelOverridesGroup() {
        // SDHI の系統は 予○治△ だが、成分単位の出典(全農ながさき)があるものはそちらを使う
        assertEquals("予", label("フルトラニル").label)
        assertEquals("予/治", label("ペンチオピラド").label)
        assertEquals("成分", table.get("ペンチオピラド")!!.basis)
        assertTrue(table.get("フルトラニル")!!.basis.startsWith("系統"))
    }

    @Test fun unknownIsDash() {
        val s = label("プロベナゾール")
        assertEquals("—", s.label)
        assertEquals("【—】", s.listLine()!!.substringAfter(": ").trim())
        assertEquals("—", label("存在しない成分").label)
    }

    @Test fun ratedBlankMeansUnknown() {
        // ストレプトマイシン(25)は系統の説明はあるが予防/治療は出典に記載なし → —
        val s = label("ストレプトマイシン硫酸塩")
        assertEquals("—", s.label)
        assertEquals(1, s.traits.size)
    }

    @Test fun mixtureIsUnionAndMarksPartial() {
        val m = label("マンゼブ", "メタラキシルM")
        assertEquals("予/治", m.label)
        assertEquals(false, m.partial)
        val p = label("マンゼブ", "プロベナゾール")
        assertEquals("予", p.label)
        assertTrue(p.partial)
        assertTrue(p.listLine()!!.contains("【予*】"))
    }

    @Test fun insecticideTags() {
        val s = label("クロチアニジン", use = "殺虫剤")
        assertEquals(false, s.fungicide)
        assertTrue("浸透移行" in s.tags && s.tags.any { it.startsWith("食毒") } && s.tags.any { it.startsWith("接触") })
        assertTrue(label("BT(生菌)", use = "殺虫剤").tags.contains("食毒(経口)"))
        assertTrue(label("ミルベメクチン", use = "殺虫剤").listLine()!!.contains("速効"))
        assertNull(label("クロチアニジン", use = "殺虫剤").listLine()?.takeIf { it.contains("【") })
    }

    @Test fun kindMustMatchUse() {
        // フルオピラム: 殺線虫剤(殺虫剤扱い)の製品では 予/治 を出さない
        val nem = label("フルオピラム", use = "殺虫剤")
        assertEquals(false, nem.fungicide)
        assertTrue(nem.traits.isEmpty())
        assertEquals("予/治", label("フルオピラム", use = "殺菌剤").label)
    }

    @Test fun insecticideFungicideMix() {
        val s = label("クロチアニジン", "フルトラニル", use = "殺虫殺菌剤")
        assertTrue(s.fungicide && s.insecticide)
        assertEquals("予", s.label)
        assertEquals(false, s.partial) // クロチアニジンは殺虫成分なので「殺菌成分が不明」にはならない
        val line = s.listLine()!!
        assertTrue(line.contains("【予】") && line.contains("／"))
    }

    @Test fun herbicideShowsNothing() {
        val s = label("グリホサート", use = "除草剤")
        assertNull(s.listLine())
    }

    @Test fun sourcesPresentForEveryRow() {
        val rows = Csv.parseConfig(File(TestData.root, "app/src/main/assets/ingredient_traits.csv").reader(Charsets.UTF_8))
        assertTrue(rows.size > 150)
        for (r in rows.drop(1)) {
            assertTrue("出典URLなし: ${r[0]}", r[8].contains("http"))
            assertTrue("根拠が不正: ${r[0]}", r[7] == "成分" || r[7].startsWith("系統"))
            assertTrue("特徴が空: ${r[0]}", r[6].isNotBlank())
        }
    }

    @Test fun parseSourceListSplitsTitleAndUrl() {
        val raw = "JA全農ちば「主な園芸殺菌剤の分類①」(2022年3月) https://www.zennoh.or.jp/cb/producer/einou/base/pdf/22-2002_r4.pdf / クロップライフジャパン FRACコード表日本語版(2025年5月) https://www.croplifejapan.org/assets/file/labo/books/FRAC_code_20250603.pdf"
        val refs = parseSourceList(raw)
        assertEquals(2, refs.size)
        assertEquals("JA全農ちば「主な園芸殺菌剤の分類①」(2022年3月)", refs[0].title)
        assertTrue(refs[0].url.startsWith("https://www.zennoh.or.jp/"))
        assertEquals("クロップライフジャパン FRACコード表日本語版(2025年5月)", refs[1].title)
        assertTrue(refs[1].url.startsWith("https://www.croplifejapan.org/"))
        assertEquals(emptyList<SourceRef>(), parseSourceList(""))
        assertEquals(listOf(SourceRef("タイトルだけ", "")), parseSourceList("タイトルだけ"))
    }

    @Test fun uniqueSourcesDedupesByUrl() {
        val t = table.get("TPN")!!
        assertTrue(t.sourceRefs.size >= 2)
        val s = label("TPN", "キャプタン")
        val urls = s.uniqueSources().map { it.url }
        assertEquals(urls.size, urls.toSet().size)
        assertTrue(urls.all { it.startsWith("http") })
        assertFalse(t.text.contains("http"))
    }

    @Test fun parseRejectsBadInput() {
        assertThrows(IllegalArgumentException::class.java) { TraitTable.parse("有効成分,種別\nX,謎\n".reader()) }
        assertThrows(IllegalArgumentException::class.java) { TraitTable.parse("有効成分,種別,予防,治療,浸透移行,タグ,特徴,根拠,出典\nX,殺菌,？,,,,,,\n".reader()) }
        assertThrows(IllegalArgumentException::class.java) { TraitTable.parse("有効成分,種別\n".reader()) }
        val t = TraitTable.parse("有効成分,種別,予防,治療,浸透移行,タグ,特徴,根拠,出典\nＴＰＮ,殺菌,○,×,×,,説明,成分,http://x\n".reader())
        assertNotNull(t.get("TPN")) // 全角・半角のゆれは同じ成分
    }
}
