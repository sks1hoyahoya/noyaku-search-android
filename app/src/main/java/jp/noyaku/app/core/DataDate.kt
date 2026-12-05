package jp.noyaku.app.core

/**
 * FAMIC 農薬登録データの「いつの時点か」を決めて表示する。
 *
 * 公式の ZIP/CSV は `R0812010.zip` のように「R + 令和年 + 月 + 日 + ファイル番号」で、
 * これが FAMIC の掲載日（ページに「○年○月○日掲載」と出る日付）になる。
 * ZIP 内 CSV のタイムスタンプは梱包時刻（掲載日の翌朝など）なので使わない。
 * ファイル名から掲載日が読めない取り込みは、取込日だけを正直に出す。
 */
object DataDate {
    /** R0812010.zip / R0812011.csv → "2026-12-01"。判別できなければ空。 */
    fun fromName(name: String): String {
        val m = Regex("R(\\d\\d)(\\d\\d)(\\d\\d)\\d", RegexOption.IGNORE_CASE).find(name) ?: return ""
        val y = 2018 + m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        val day = m.groupValues[3].toInt()
        if (month !in 1..12 || day !in 1..31) return ""
        return "%04d-%02d-%02d".format(y, month, day)
    }

    fun fromNames(names: Iterable<String>): String {
        for (n in names) fromName(n).takeIf { it.isNotEmpty() }?.let { return it }
        return ""
    }

    /** "2026-12-01" や "2026-12-01 04:19" → "2026年12月1日"。読めなければ空。 */
    fun formatJa(raw: String?): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(raw?.trim().orEmpty()) ?: return ""
        return "${m.groupValues[1].toInt()}年${m.groupValues[2].toInt()}月${m.groupValues[3].toInt()}日"
    }

    /**
     * 画面用の一行。
     * 掲載日が分かれば「FAMICデータ：2026年12月1日時点」。
     * ファイル名から判別できず取り込み日だけなら「取込日：2026年12月5日時点」。
     */
    fun label(dataDate: String?, importedAt: String?): String {
        formatJa(dataDate).takeIf { it.isNotEmpty() }?.let { return "FAMICデータ：${it}時点" }
        formatJa(importedAt).takeIf { it.isNotEmpty() }?.let { return "取込日：${it}時点" }
        return ""
    }

    /**
     * ツールバー向けの短い形。長いタイトル＋アイコンの横でも切れないようにする。
     * 掲載日が分かれば「2026年12月1日時点」。取込日だけのときは「取込日：2026年12月5日時点」。
     */
    fun shortLabel(dataDate: String?, importedAt: String?): String {
        formatJa(dataDate).takeIf { it.isNotEmpty() }?.let { return "${it}時点" }
        formatJa(importedAt).takeIf { it.isNotEmpty() }?.let { return "取込日：${it}時点" }
        return ""
    }

    fun labelOf(meta: Map<String, String>) = label(meta["data_date"], meta["imported_at"])
    fun shortLabelOf(meta: Map<String, String>) = shortLabel(meta["data_date"], meta["imported_at"])
}
