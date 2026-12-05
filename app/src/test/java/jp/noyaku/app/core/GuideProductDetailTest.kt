package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

/** 「野菜から探す」で農薬を開いたときの、作物・同じ病気/害虫区分の一覧。 */
class GuideProductDetailTest {

    @Test
    fun graciaTomatoHasumonOrder() {
        val all = TestData.search("トマト")
        assertTrue("ミニトマトはトマトの検索に含めない", all.none { it.crop == "ミニトマト" })

        val list = Grouping.cropKindRowsForProduct(all, "グレーシア乳剤", PestClass.Kind.PEST, "ハスモンヨトウ")
        assertEquals(
            listOf(
                "ハスモンヨトウ",
                "オオタバコガ",
                "コナジラミ類",
                "アザミウマ類",
                "トマトサビダニ",
                "ハモグリバエ類",
                "トマトキバガ",
            ),
            list.map { TextNorm.display(it.pest) },
        )
        assertTrue(list.all { it.crop == "トマト" })
        assertTrue(list.all { it.name == "グレーシア乳剤" })
        assertTrue(list.all { PestClass.classify(it.pest, it.use) == PestClass.Kind.PEST })
        assertEquals(0, Grouping.cropKindRowsForProduct(all, "グレーシア乳剤", PestClass.Kind.DISEASE, "ハスモンヨトウ").size)
    }

    @Test
    fun selectedPestMovedFirstThenFamicOrder() {
        val all = TestData.search("トマト")
        val list = Grouping.cropKindRowsForProduct(all, "グレーシア乳剤", PestClass.Kind.PEST, "トマトキバガ")
        assertEquals(
            listOf(
                "トマトキバガ",
                "ハスモンヨトウ",
                "オオタバコガ",
                "コナジラミ類",
                "アザミウマ類",
                "トマトサビダニ",
                "ハモグリバエ類",
            ),
            list.map { TextNorm.display(it.pest) },
        )
    }
}
