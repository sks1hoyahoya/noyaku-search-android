package jp.noyaku.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import jp.noyaku.app.core.Csv
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.core.TextNorm
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipInputStream

/**
 * FAMIC「農薬登録情報ダウンロード（CSVファイル）」の ZIP / CSV を端末内で取り込み、新しい DB を作る。
 * 取り込みが最後まで成功したときだけ Repo.replaceDb() で差し替える（失敗時は元の DB のまま）。
 * スキーマ・正規化は tools/build_data.py と同じ。
 */
class FamicImporter(private val ctx: Context, private val progress: (String) -> Unit) {

    class ImportException(msg: String) : Exception(msg)

    data class Result(val products: Int, val apps: Int, val dataDate: String, val files: List<String>)

    private val HDR_BASIC = "登録番号,農薬の種類,農薬の名称"
    private val HDR_APP = "登録番号,用途,農薬の種類"

    private class Product(val kind: String, val name: String, val company: String, val use: String, val form: String, val date: String) {
        val ings = ArrayList<Triple<String, String, String>>()   // 有効成分, 総使用回数における有効成分, 濃度
    }

    fun run(uris: List<Uri>): Result {
        val dir = Repo.dbFile(ctx).parentFile!!.apply { mkdirs() }
        val tmp = File(dir, "import.tmp.db")
        tmp.delete(); File(tmp.path + "-journal").delete()
        val db = SQLiteDatabase.openOrCreateDatabase(tmp, null)
        try {
            val schema = ctx.assets.open("schema.sql").reader(Charsets.UTF_8).readText()
            for (stmt in schema.split(';')) if (stmt.isNotBlank()) db.execSQL(stmt)
            val products = LinkedHashMap<Int, Product>()
            val files = ArrayList<String>()
            var dataDate = ""
            var appRows = 0
            var basicFiles = 0
            var appFiles = 0
            val ins = db.compileStatement(
                "INSERT INTO app (reg_no,use,kind,name,company_short,crop,crop_raw,place,pest,purpose,dilution,volume,timing,times,method,fumi_time,fumi_temp,soil,zone,target_pesticide,mix,total_times,totals) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            db.beginTransaction()
            try {
                for (uri in uris) {
                    val display = displayName(uri)
                    if (dataDate.isEmpty()) dataDate = DataDate.fromName(display)
                    progress("読み込み中: $display")
                    for ((entryName, entryTime, bytes) in csvEntries(uri, display)) {
                        if (dataDate.isEmpty()) dataDate = DataDate.fromName(entryName)
                        val text = decode(bytes, entryName)
                        var header: String? = null
                        var kind = 0
                        var n = 0
                        Csv.parse(text.reader()) { row ->
                            if (header == null) {
                                val h = row.joinToString(",").removePrefix("\uFEFF")
                                header = h
                                kind = when {
                                    h.startsWith(HDR_BASIC) -> 1
                                    h.startsWith(HDR_APP) -> 2
                                    else -> throw ImportException("「$entryName」は FAMIC 農薬登録情報の CSV ではないようです。\n1行目: ${h.take(40)}…")
                                }
                                if (kind == 1 && row.size < 11) throw ImportException("登録基本部の列数が想定（11列）と違います: ${row.size}列")
                                if (kind == 2 && row.size < 25) throw ImportException("登録適用部の列数が想定（25列）と違います: ${row.size}列")
                                return@parse
                            }
                            if (row.size == 1 && row[0].isBlank()) return@parse
                            val r = row.map { TextNorm.display(it) }
                            val reg = r[0].toIntOrNull() ?: throw ImportException("「$entryName」${n + 2}行目の登録番号が数字ではありません: ${r[0]}")
                            fun g(i: Int) = r.getOrElse(i) { "" }
                            if (kind == 1) {
                                val p = products.getOrPut(reg) { Product(g(1), g(2), g(3), g(8), g(9), g(10)) }
                                p.ings.add(Triple(g(4), g(5), g(6)))
                            } else {
                                ins.clearBindings()
                                ins.bindLong(1, reg.toLong())
                                val vals = listOf(g(1), g(2), g(3), g(4), g(5), row.getOrElse(5) { "" }, g(6), g(7), g(8), g(9), g(10), g(11), g(12), g(13), g(14), g(15), g(16), g(17), g(18), g(19),
                                    (20..24).map { g(it) }.filter { it.isNotEmpty() }.joinToString(" / "),
                                    (20..24).map { g(it) }.dropLastWhile { it.isEmpty() }.joinToString("\u001f"))
                                vals.forEachIndexed { i, v -> ins.bindString(i + 2, v) }
                                ins.executeInsert()
                                appRows++
                                if (appRows % 5000 == 0) progress("適用表 ${appRows} 行…")
                            }
                            n++
                        }
                        if (kind == 1) basicFiles++ else if (kind == 2) appFiles++
                        files.add("$display/$entryName ($entryTime, ${n}行)")
                    }
                }
                if (basicFiles == 0) throw ImportException("登録基本部（基本情報）の CSV が含まれていません。\nFAMIC のページの3ファイル（登録基本部・登録適用部一・登録適用部二）をまとめて選んでください。")
                if (appFiles == 0) throw ImportException("登録適用部（適用表）の CSV が含まれていません。")
                val pi = db.compileStatement("INSERT INTO product VALUES (?,?,?,?,?,?,?,?)")
                val ii = db.compileStatement("INSERT INTO ingredient VALUES (?,?,?,?,?)")
                for ((reg, p) in products) {
                    pi.clearBindings()
                    pi.bindLong(1, reg.toLong())
                    listOf(p.name, p.kind, p.company, p.use, p.form, p.date, p.ings.joinToString("、") { it.first }).forEachIndexed { i, v -> pi.bindString(i + 2, v) }
                    pi.executeInsert()
                    p.ings.forEachIndexed { k, t ->
                        ii.clearBindings(); ii.bindLong(1, reg.toLong()); ii.bindLong(2, k.toLong()); ii.bindString(3, t.first); ii.bindString(4, t.third); ii.bindString(5, t.second); ii.executeInsert()
                    }
                }
                // 適用部の欠け（適用部一・二の片方だけ）を検出
                val withApps = db.compileStatement("SELECT COUNT(DISTINCT reg_no) FROM app").simpleQueryForLong()
                val missing = db.compileStatement("SELECT COUNT(*) FROM product WHERE reg_no NOT IN (SELECT reg_no FROM app)").simpleQueryForLong()
                if (products.isNotEmpty() && missing > products.size * 0.05) {
                    throw ImportException("適用表が見つからない農薬が ${missing} 件あります（適用表あり ${withApps} 件）。\n登録適用部一・二の両方を選んでください。")
                }
                db.execSQL("INSERT INTO crop_name (name,row_count) SELECT crop, COUNT(*) FROM app GROUP BY crop")
                ProductStats.fill(db)
                val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.JAPAN).format(Date())
                val meta = linkedMapOf(
                    "schema_version" to "3",
                    "source_url" to "https://www.acis.famic.go.jp/ddata/index2.htm",
                    "source_label" to "FAMIC 農薬登録情報ダウンロード（CSVファイル）（端末で取り込み）",
                    "data_date" to dataDate,
                    "files" to files.joinToString("; "),
                    "imported_at" to now,
                    "imported_by" to "device",
                    "product_count" to products.size.toString(),
                    "app_count" to appRows.toString(),
                )
                for ((k, v) in meta) db.execSQL("INSERT INTO meta VALUES (?,?)", arrayOf(k, v))
                db.setTransactionSuccessful()
                progress("仕上げ中…")
                db.endTransaction()
                db.close()
                Repo.replaceDb(ctx, tmp)
                return Result(products.size, appRows, dataDate, files)
            } finally {
                if (db.isOpen && db.inTransaction()) db.endTransaction()
            }
        } catch (e: Throwable) {
            if (db.isOpen) db.close()
            tmp.delete(); File(tmp.path + "-journal").delete()
            throw e
        }
    }

    private fun displayName(uri: Uri): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { return it }
            }
        }
        return uri.lastPathSegment ?: "file"
    }

    private fun csvEntries(uri: Uri, display: String): List<Triple<String, String, ByteArray>> {
        val out = ArrayList<Triple<String, String, ByteArray>>()
        ctx.contentResolver.openInputStream(uri).use { raw ->
            if (raw == null) throw ImportException("「$display」を開けませんでした")
            val inp = BufferedInputStream(raw)
            inp.mark(4)
            val b0 = inp.read(); val b1 = inp.read()
            inp.reset()
            if (b0 == 'P'.code && b1 == 'K'.code) {
                ZipInputStream(inp).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (!e.isDirectory && e.name.lowercase(Locale.ROOT).endsWith(".csv")) {
                            val t = if (e.time > 0) SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.JAPAN).format(Date(e.time)) else "-"
                            out.add(Triple(e.name.substringAfterLast('/'), t, z.readBytes()))
                        }
                    }
                }
                if (out.isEmpty()) throw ImportException("「$display」の中に CSV がありません")
            } else {
                out.add(Triple(display, "-", inp.readBytes()))
            }
        }
        return out
    }

    private fun decode(bytes: ByteArray, name: String): String {
        val sjis = listOf("windows-31j", "MS932", "Shift_JIS").firstNotNullOfOrNull { runCatching { Charset.forName(it) }.getOrNull() }
        for (cs in listOfNotNull(sjis, Charsets.UTF_8)) {
            try {
                return cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: Exception) {}
        }
        throw ImportException("「$name」の文字コードを判別できません（Shift_JIS か UTF-8 の CSV を選んでください）")
    }

    companion object {
        /** R0812010.zip → 2026-12-01（令和08年12月01日掲載）。実装は DataDate。 */
        fun dateFromName(name: String): String = DataDate.fromName(name)

    }
}
