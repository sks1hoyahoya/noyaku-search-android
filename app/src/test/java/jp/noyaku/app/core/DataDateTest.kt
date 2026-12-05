package jp.noyaku.app.core

import org.junit.Assert.*
import org.junit.Test

class DataDateTest {
    @Test fun officialZipNameIsPostedDate() {
        assertEquals("2026-12-01", DataDate.fromName("R0812010.zip"))
        assertEquals("2026-12-01", DataDate.fromName("R0812011.zip"))
        assertEquals("2026-12-01", DataDate.fromName("R0812012.csv"))
        assertEquals("2025-04-15", DataDate.fromName("R0704150.zip"))
        assertEquals("2024-01-01", DataDate.fromName("R0601011.ZIP"))
    }

    @Test fun nameCanBeAPathOrHaveExtraText() {
        assertEquals("2026-12-01", DataDate.fromName("/storage/R0812010.zip"))
        assertEquals("2026-12-01", DataDate.fromName("R0812010 (1).zip"))
        assertEquals("2026-12-01", DataDate.fromName("r0812010.zip"))
    }

    @Test fun unknownNamesAreEmpty() {
        assertEquals("", DataDate.fromName("noyaku.csv"))
        assertEquals("", DataDate.fromName("登録基本部.csv"))
        assertEquals("", DataDate.fromName("R0813320.zip")) // 13月
        assertEquals("2026-12-01", DataDate.fromNames(listOf("foo.csv", "R0812010.zip")))
        assertEquals("", DataDate.fromNames(listOf("foo.csv", "bar.zip")))
    }

    @Test fun formatJaDropsLeadingZeros() {
        assertEquals("2026年12月1日", DataDate.formatJa("2026-12-01"))
        assertEquals("2026年12月1日", DataDate.formatJa("2026-12-01 04:19"))
        assertEquals("2026年1月9日", DataDate.formatJa("2026-01-09"))
        assertEquals("", DataDate.formatJa(""))
        assertEquals("", DataDate.formatJa(null))
        assertEquals("", DataDate.formatJa("不明"))
    }

    @Test fun labelPrefersPostedDate() {
        assertEquals("FAMICデータ：2026年12月1日時点", DataDate.label("2026-12-01", "2026-12-05 10:00"))
        assertEquals("取込日：2026年12月5日時点", DataDate.label("", "2026-12-05 10:00"))
        assertEquals("取込日：2026年12月5日時点", DataDate.label(null, "2026-12-05 10:00"))
        assertEquals("", DataDate.label("", ""))
        assertEquals("FAMICデータ：2026年12月1日時点", DataDate.labelOf(mapOf("data_date" to "2026-12-01", "imported_at" to "2026-12-03 04:19")))
    }

    @Test fun shortLabelFitsToolbar() {
        assertEquals("2026年12月1日時点", DataDate.shortLabel("2026-12-01", "2026-12-05 10:00"))
        assertEquals("取込日：2026年12月5日時点", DataDate.shortLabel("", "2026-12-05 10:00"))
        assertEquals("2026年12月1日時点", DataDate.shortLabelOf(mapOf("data_date" to "2026-12-01")))
    }
}
