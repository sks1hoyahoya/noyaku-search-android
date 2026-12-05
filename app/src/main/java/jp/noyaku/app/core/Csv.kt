package jp.noyaku.app.core

import java.io.Reader

/** RFC4180 風の簡易 CSV リーダー（ダブルクォート・改行入りフィールド対応）。 */
object Csv {
    fun parse(reader: Reader, onRow: (List<String>) -> Unit) {
        val r = reader.buffered()
        val row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var any = false
        while (true) {
            val c = r.read()
            if (c < 0) break
            val ch = c.toChar()
            any = true
            if (inQuotes) {
                if (ch == '"') {
                    r.mark(1)
                    val n = r.read()
                    if (n == '"'.code) field.append('"') else { inQuotes = false; if (n >= 0) r.reset() }
                } else field.append(ch)
            } else when (ch) {
                '"' -> inQuotes = true
                ',' -> { row.add(field.toString()); field.setLength(0) }
                '\r' -> {}
                '\n' -> { row.add(field.toString()); field.setLength(0); onRow(ArrayList(row)); row.clear(); any = false }
                else -> field.append(ch)
            }
        }
        if (any || field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString()); onRow(ArrayList(row))
        }
    }

    fun parseAll(reader: Reader): List<List<String>> {
        val out = ArrayList<List<String>>()
        parse(reader) { out.add(it) }
        return out
    }

    /** '#' で始まる行と空行を除いた行。 */
    fun parseConfig(reader: Reader): List<List<String>> =
        parseAll(reader).filter { row -> row.isNotEmpty() && !(row.size == 1 && row[0].isBlank()) && !row[0].trimStart().startsWith("#") }
}
