package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

class TimingTest {
    private fun sum(vararg t: String?) = Timing.summarize(t.toList())

    @Test fun singlePreHarvest() {
        val s = sum("収穫前日まで")
        assertEquals(Timing.Kind.PRE_HARVEST, s.kind)
        assertEquals("収穫前日まで", s.primary)
        assertEquals("", s.range)
        assertEquals(1, s.phiDays)
        assertEquals("収穫7日前まで", sum("収穫7日前まで").primary)
        assertEquals("摘採14日前まで", sum("摘採14日前まで").primary)
    }

    @Test fun sameValueRepeatedHasNoRange() {
        val s = sum("収穫3日前まで", "収穫3日前まで", "収穫3日前まで")
        assertEquals("収穫3日前まで", s.primary)
        assertEquals("", s.range)
    }

    @Test fun longestPhiWinsAndRangeIsNoted() {
        val s = sum("収穫前日まで", "収穫7日前まで", "収穫3日前まで", "収穫14日前まで")
        assertEquals("収穫14日前まで", s.primary)
        assertEquals("登録により異なる: 前日〜14日前", s.range)
        assertEquals(14, s.phiDays)
    }

    @Test fun compoundTextsAreReadForTheirPreHarvestPart() {
        assertEquals("収穫前日まで", sum("発生初期 但し、収穫前日まで").primary)
        assertEquals("収穫45日前まで", sum("移植後15日~収穫45日前まで").primary)
        // 日数の違う記述が 1 つの文字列にあれば一番長い方
        assertEquals("収穫21日前まで", Timing.phi("収穫7日前まで（秋冬作は収穫21日前まで）")!!.text)
    }

    @Test fun stageOnlyTextsFallBackToMostFrequent() {
        val s = sum("定植時", "は種前", "定植時")
        assertEquals(Timing.Kind.STAGE, s.kind)
        assertEquals("定植時", s.primary)
        assertEquals("ほか1通り", s.range)
        assertNull(s.phiDays)
    }

    @Test fun preHarvestBeatsStageTexts() {
        val s = sum("発生初期", "収穫7日前まで")
        assertEquals(Timing.Kind.PRE_HARVEST, s.kind)
        assertEquals("収穫7日前まで", s.primary)
    }

    @Test fun blanksAreIgnored() {
        assertTrue(sum().isEmpty)
        assertTrue(sum("", "-", null, "－").isEmpty)
        assertEquals("収穫前日まで", sum("-", "収穫前日まで", "").primary)
    }

    @Test fun harvestDayItself() {
        assertEquals("収穫当日まで", sum("収穫当日まで").primary)
        assertEquals("収穫前日まで", sum("収穫当日まで", "収穫前日まで").primary)
    }

    @Test fun harvestStartCountsAsPreHarvest() {
        assertEquals("収穫開始14日前まで", sum("収穫開始14日前まで").primary)
        assertEquals("収穫開始14日前まで", sum("生育期 但し、収穫開始14日前まで", "収穫7日前まで").primary)
    }

    @Test fun nonHarvestIntervalsAreStageTexts() {
        // 作付前・は種前の「N日前まで」は収穫前日数ではない
        assertEquals(Timing.Kind.STAGE, sum("は種又は定植21日前まで").kind)
        assertEquals(Timing.Kind.STAGE, sum("収穫後").kind)
    }
}
