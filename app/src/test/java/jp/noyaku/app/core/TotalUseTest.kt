package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

class TotalUseTest {
    @Test fun splitKeepsPositions() {
        assertEquals(listOf("2回以内", "", "3回以内"), TotalUse.split("2回以内\u001f\u001f3回以内"))
        assertEquals(emptyList<String>(), TotalUse.split(""))
        assertEquals(emptyList<String>(), TotalUse.split(null))
    }

    @Test fun mixedProductGetsOneEntryPerIngredient() {
        val e = TotalUse.entries(listOf("クロチアニジン", "フィプロニル", "ジノテフラン"), listOf("2回以内", "1回以内", "3回以内"))
        assertEquals(listOf("クロチアニジン" to "2回以内", "フィプロニル" to "1回以内", "ジノテフラン" to "3回以内"), e.map { it.label to it.value })
    }

    @Test fun duplicateTotalNamesAreCollapsed() {
        // 総使用回数の成分名が重複（同じ成分群）しても ①〜⑤ は重複を除いた順
        val e = TotalUse.entries(listOf("A", "A", "B"), listOf("2回以内", "3回以内"))
        assertEquals(listOf("A" to "2回以内", "B" to "3回以内"), e.map { it.label to it.value })
    }

    @Test fun blankNamesWithOneTotalGiveBareValue() {
        val e = TotalUse.entries(listOf("", ""), listOf("1回"))
        assertEquals(1, e.size)
        assertEquals("", e[0].label)
        assertEquals("1回", e[0].value)
    }

    @Test fun unmatchedCountFallsBackToCircledNumbers() {
        val e = TotalUse.entries(listOf("A"), listOf("2回以内", "3回以内"))
        assertEquals(listOf("有効成分①", "有効成分②"), e.map { it.label })
    }

    @Test fun emptyTotalsGiveNothing() {
        assertTrue(TotalUse.entries(listOf("A"), emptyList()).isEmpty())
        assertTrue(TotalUse.entries(listOf("A", "B"), listOf("", "")).isEmpty())
    }

    @Test fun emptySlotsAreSkippedButNamesStayAligned() {
        val e = TotalUse.entries(listOf("A", "B"), listOf("", "3回以内"))
        assertEquals(listOf("B" to "3回以内"), e.map { it.label to it.value })
    }
}
