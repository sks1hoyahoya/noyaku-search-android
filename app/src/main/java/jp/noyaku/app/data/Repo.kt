package jp.noyaku.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import jp.noyaku.app.core.*
import jp.noyaku.app.core.Popularity
import jp.noyaku.app.core.ProductRank
import java.io.File

/** 農薬 DB・作物階層表・RAC 表をまとめて管理する（アプリ内データのみ。通信はしない）。 */
object Repo {
    const val DB_NAME = "noyaku.db"
    const val HIERARCHY = "crop_hierarchy.csv"
    const val RAC = "rac_codes.csv"
    const val TRAITS = "ingredient_traits.csv"

    private var db: SQLiteDatabase? = null
    private var hierarchyCache: CropHierarchy? = null
    private var racCache: RacTable? = null
    private var traitsCache: TraitTable? = null
    private val reportCache = HashMap<String, CropReport>()
    private var ranksCache: Map<Int, ProductRank>? = null

    fun dbFile(ctx: Context) = File(ctx.filesDir, "db/$DB_NAME")
    fun configFile(ctx: Context, name: String) = File(ctx.filesDir, "config/$name")

    /** 同梱 DB のスキーマ版（tools/build_data.py の SCHEMA_VERSION と同じ）。v3 = 成分別の総使用回数を持つ。 */
    const val BUNDLED_SCHEMA = 3
    private var schemaChecked = false

    private fun metaOf(f: File): Map<String, String> = try {
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            val m = HashMap<String, String>()
            d.rawQuery("SELECT key,value FROM meta", null).use { c -> while (c.moveToNext()) m[c.getString(0)] = c.getString(1) }
            m
        }
    } catch (e: Exception) { emptyMap() }

    /** 初回: 同梱 DB を展開。端末に残っている古い同梱版（取り込みでない）は新しい版に入れ替える。 */
    @Synchronized
    fun ensureDb(ctx: Context) {
        val f = dbFile(ctx)
        if (f.exists()) {
            if (schemaChecked) return
            schemaChecked = true
            val m = metaOf(f)
            val old = (m["schema_version"]?.toIntOrNull() ?: 0) < BUNDLED_SCHEMA
            if (!(old && m["imported_by"] == "bundled")) return
            db?.close(); db = null
            f.delete()
        }
        f.parentFile!!.mkdirs()
        val tmp = File(f.parentFile, "$DB_NAME.tmp")
        ctx.assets.open(DB_NAME).use { inp -> tmp.outputStream().use { inp.copyTo(it, 1 shl 16) } }
        if (!tmp.renameTo(f)) error("DB の展開に失敗しました")
    }

    @Synchronized
    fun db(ctx: Context): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }
        ensureDb(ctx)
        val d = SQLiteDatabase.openDatabase(dbFile(ctx).path, null, SQLiteDatabase.OPEN_READONLY)
        db = d
        return d
    }

    @Synchronized
    fun closeDb() {
        db?.close(); db = null
        reportCache.clear(); ranksCache = null; allRowsKey = null
    }

    @Synchronized
    fun hierarchy(ctx: Context): CropHierarchy {
        hierarchyCache?.let { return it }
        val f = configFile(ctx, HIERARCHY)
        val h = (if (f.exists()) f.reader(Charsets.UTF_8) else ctx.assets.open(HIERARCHY).reader(Charsets.UTF_8)).use { CropHierarchy.parse(it) }
        hierarchyCache = h
        return h
    }

    @Synchronized
    fun rac(ctx: Context): RacTable {
        racCache?.let { return it }
        val f = configFile(ctx, RAC)
        val r = (if (f.exists()) f.reader(Charsets.UTF_8) else ctx.assets.open(RAC).reader(Charsets.UTF_8)).use { RacTable.parse(it) }
        racCache = r
        return r
    }

    @Synchronized
    fun traits(ctx: Context): TraitTable {
        traitsCache?.let { return it }
        val f = configFile(ctx, TRAITS)
        val r = (if (f.exists()) f.reader(Charsets.UTF_8) else ctx.assets.open(TRAITS).reader(Charsets.UTF_8)).use { TraitTable.parse(it) }
        traitsCache = r
        return r
    }

    fun isCustom(ctx: Context, name: String) = configFile(ctx, name).exists()

    /** 設定ファイル（作物階層・RAC）を差し替える。内容は呼び出し側で検証済みのこと。 */
    @Synchronized
    fun saveConfig(ctx: Context, name: String, bytes: ByteArray) {
        val f = configFile(ctx, name)
        f.parentFile!!.mkdirs()
        val tmp = File(f.parentFile, "$name.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) error("保存に失敗しました")
        invalidate()
    }

    @Synchronized
    fun resetConfig(ctx: Context, name: String) {
        configFile(ctx, name).delete(); invalidate()
    }

    @Synchronized
    fun invalidate() {
        hierarchyCache = null; racCache = null; traitsCache = null; reportCache.clear(); allRowsKey = null; ranksCache = null
    }

    /** 新しい DB ファイルに差し替える（取り込み成功後のみ呼ぶ）。古い DB は差し替えが終わるまで残す。 */
    @Synchronized
    fun replaceDb(ctx: Context, newFile: File) {
        closeDb()
        val cur = dbFile(ctx)
        val bak = File(cur.parentFile, "$DB_NAME.bak")
        bak.delete()
        if (cur.exists() && !cur.renameTo(bak)) error("古いデータを退避できませんでした")
        if (!newFile.renameTo(cur)) {
            bak.renameTo(cur)
            error("新しいデータに切り替えられませんでした（元のデータのままです）")
        }
        bak.delete()
        File(cur.path + "-journal").delete()
    }

    /** 同梱データに戻す。 */
    @Synchronized
    fun resetDb(ctx: Context) {
        closeDb()
        dbFile(ctx).delete()
        ensureDb(ctx)
    }

    fun meta(ctx: Context): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        db(ctx).rawQuery("SELECT key,value FROM meta", null).use { c -> while (c.moveToNext()) m[c.getString(0)] = c.getString(1) }
        return m
    }

    fun cropRowCounts(ctx: Context): Map<String, Int> {
        val m = HashMap<String, Int>()
        db(ctx).rawQuery("SELECT name,row_count FROM crop_name", null).use { c -> while (c.moveToNext()) m[c.getString(0)] = c.getInt(1) }
        return m
    }

    @Synchronized
    fun report(ctx: Context, crop: String): CropReport =
        reportCache.getOrPut(crop) { CropReport.build(hierarchy(ctx), crop, cropRowCounts(ctx)) }


    @Synchronized
    fun ranks(ctx: Context): Map<Int, ProductRank> {
        ranksCache?.let { return it }
        ensureStats(ctx)
        val m = ProductStats.load(db(ctx))
        ranksCache = m
        return m
    }

    /** 旧データ（product_stat が無い）を開いたとき、書き込み可能な状態で一度だけ集計する。 */
    @Synchronized
    private fun ensureStats(ctx: Context) {
        if (ProductStats.ready(db(ctx))) return
        closeDb()
        val writable = android.database.sqlite.SQLiteDatabase.openDatabase(dbFile(ctx).path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
        try { ProductStats.fill(writable) } finally { writable.close() }
    }

    fun rankOf(ctx: Context, g: jp.noyaku.app.core.ProductGroup): ProductRank {
        val m = ranks(ctx)
        return Popularity.combine(g.name, "", g.regNos.map { m[it] ?: ProductRank.NONE })
    }

    data class ProductAppRow(
        val id: Long, val regNo: Int, val name: String, val use: String,
        val crop: String, val pest: String, val dilution: String, val timing: String, val times: String, val method: String,
    )

    /** 商品名が同じ農薬の、全作物の適用表行。 */
    fun rowsForProductName(ctx: Context, name: String): List<ProductAppRow> {
        val out = ArrayList<ProductAppRow>()
        db(ctx).rawQuery(
            "SELECT id,reg_no,name,use,crop,IFNULL(pest,''),IFNULL(dilution,''),IFNULL(timing,''),IFNULL(times,''),IFNULL(method,'') FROM app WHERE name=? ORDER BY crop, pest, id",
            arrayOf(name)
        ).use { c ->
            while (c.moveToNext()) out.add(ProductAppRow(c.getLong(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), c.getString(6), c.getString(7), c.getString(8), c.getString(9)))
        }
        return out
    }

    data class Filter(
        val use: String = "",       // "" = すべて
        val keyword: String = "",   // 農薬名・有効成分
        val pest: String = "",
    )

    val USE_MAIN = listOf("殺虫剤", "殺菌剤", "殺虫殺菌剤", "除草剤")

    /** 作物名の集合に当たる適用表の行を返す。 */
    fun search(ctx: Context, report: CropReport, cropNames: Collection<String>, f: Filter): List<AppRow> {
        if (cropNames.isEmpty()) return emptyList()
        val args = ArrayList<String>()
        val sb = StringBuilder("SELECT a.id,a.reg_no,a.name,a.use,a.crop,a.pest,IFNULL(p.ingredients,'') FROM app a LEFT JOIN product p ON p.reg_no=a.reg_no WHERE a.crop IN (")
        cropNames.forEachIndexed { i, n -> if (i > 0) sb.append(','); sb.append('?'); args.add(n) }
        sb.append(')')
        when {
            f.use.isEmpty() -> {}
            f.use == "その他" -> { sb.append(" AND a.use NOT IN (").append(USE_MAIN.joinToString(",") { "?" }).append(')'); args.addAll(USE_MAIN) }
            else -> { sb.append(" AND a.use=?"); args.add(f.use) }
        }
        val kw = TextNorm.display(f.keyword)
        if (kw.isNotEmpty()) { sb.append(" AND (a.name LIKE ? OR p.ingredients LIKE ? OR a.kind LIKE ?)"); repeat(3) { args.add("%$kw%") } }
        val pest = TextNorm.display(f.pest)
        if (pest.isNotEmpty()) { sb.append(" AND a.pest LIKE ?"); args.add("%$pest%") }
        sb.append(" ORDER BY a.name, a.reg_no, a.pest, a.id")
        val out = ArrayList<AppRow>()
        db(ctx).rawQuery(sb.toString(), args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val crop = c.getString(4)
                val m = report.matchFor(crop) ?: continue
                out.add(AppRow(c.getLong(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(6), crop, c.getString(5), m))
            }
        }
        return Dedup.mark(out)
    }

    private var allRowsKey: String? = null
    private var allRowsCache: List<AppRow> = emptyList()

    /** 作物の全登録行（絞り込みなし）。直近の 1 作物分をキャッシュ。 */
    @Synchronized
    fun allRows(ctx: Context, crop: String): List<AppRow> {
        if (allRowsKey == crop) return allRowsCache
        val report = report(ctx, crop)
        val rows = search(ctx, report, report.matchedNames, Filter())
        allRowsKey = crop; allRowsCache = rows
        return rows
    }

    data class Usage(val dilution: String, val timing: String, val times: String, val method: String) {
        fun line(): String {
            fun ok(s: String) = s.isNotEmpty() && s != "-" && s != "－"
            return listOfNotNull(
                dilution.takeIf(::ok)?.let { "希釈倍数・使用量: $it" },
                timing.takeIf(::ok)?.let { "使用時期: $it" },
                times.takeIf(::ok)?.let { "使用回数: $it" },
                method.takeIf(::ok)?.let { "使用方法: $it" },
            ).joinToString("\n")
        }
    }

    fun usageOf(ctx: Context, ids: Collection<Long>): Map<Long, Usage> {
        val m = HashMap<Long, Usage>()
        for (chunk in ids.distinct().chunked(500)) {
            db(ctx).rawQuery("SELECT id,IFNULL(dilution,''),IFNULL(timing,''),IFNULL(times,''),IFNULL(method,'') FROM app WHERE id IN (${chunk.joinToString(",")})", null).use { c ->
                while (c.moveToNext()) m[c.getLong(0)] = Usage(c.getString(1), c.getString(2), c.getString(3), c.getString(4))
            }
        }
        return m
    }

    /** 一覧表示用の使用方法の要約（希釈倍数・使用時期・回数）。id → 文字列 */
    fun usageSummary(ctx: Context, ids: Collection<Long>): Map<Long, String> =
        usageOf(ctx, ids).mapValues { it.value.line().replace("\n", "・") }

    data class Ingredient(val name: String, val concentration: String, val totalName: String = "")

    private val columnCache = HashMap<String, Boolean>()

    /** 取り込み済みの古い DB には無い列があるので、使う前に調べる。 */
    @Synchronized
    fun hasColumn(ctx: Context, table: String, col: String): Boolean = columnCache.getOrPut("${dbFile(ctx).lastModified()}:$table.$col") {
        db(ctx).rawQuery("PRAGMA table_info($table)", null).use { c ->
            var found = false
            while (c.moveToNext()) if (c.getString(1) == col) found = true
            found
        }
    }

    /** 適用表の使用時期（一覧の要約用）。id → 使用時期の文字列。 */
    fun timingsOf(ctx: Context, ids: Collection<Long>): Map<Long, String> {
        val m = HashMap<Long, String>()
        for (chunk in ids.distinct().chunked(500)) {
            db(ctx).rawQuery("SELECT id,IFNULL(timing,'') FROM app WHERE id IN (${chunk.joinToString(",")})", null).use { c ->
                while (c.moveToNext()) m[c.getLong(0)] = c.getString(1)
            }
        }
        return m
    }

    /** 複数行ぶん。古い DB では空の Map。 */
    fun totalsMapOf(ctx: Context, ids: Collection<Long>): Map<Long, List<String>> {
        if (!hasColumn(ctx, "app", "totals")) return emptyMap()
        val m = HashMap<Long, List<String>>()
        for (chunk in ids.distinct().chunked(500)) {
            db(ctx).rawQuery("SELECT id,IFNULL(totals,'') FROM app WHERE id IN (${chunk.joinToString(",")})", null).use { c ->
                while (c.moveToNext()) m[c.getLong(0)] = jp.noyaku.app.core.TotalUse.split(c.getString(1))
            }
        }
        return m
    }

    /** 適用表 1 行の成分別の総使用回数（①〜⑤の位置のまま）。古い DB では空。 */
    fun totalsOf(ctx: Context, id: Long): List<String> {
        if (!hasColumn(ctx, "app", "totals")) return emptyList()
        db(ctx).rawQuery("SELECT IFNULL(totals,'') FROM app WHERE id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) return jp.noyaku.app.core.TotalUse.split(c.getString(0))
        }
        return emptyList()
    }

    fun ingredients(ctx: Context, regNos: Collection<Int>): Map<Int, List<Ingredient>> {
        val m = HashMap<Int, MutableList<Ingredient>>()
        if (regNos.isEmpty()) return m
        for (chunk in regNos.distinct().chunked(500)) {
            val tn = if (hasColumn(ctx, "ingredient", "total_name")) "IFNULL(total_name,'')" else "''"
            val q = "SELECT reg_no,name,concentration,$tn FROM ingredient WHERE reg_no IN (${chunk.joinToString(",")}) ORDER BY reg_no,ord"
            db(ctx).rawQuery(q, null).use { c -> while (c.moveToNext()) m.getOrPut(c.getInt(0)) { ArrayList() }.add(Ingredient(c.getString(1), c.getString(2), c.getString(3))) }
        }
        return m
    }

    /** 詳細表示用: 適用表 1 行の全項目（見出し → 値）。 */
    fun detail(ctx: Context, id: Long): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        db(ctx).rawQuery(
            "SELECT a.reg_no,a.name,a.kind,a.use,IFNULL(p.company,a.company_short),IFNULL(p.formulation,''),a.crop,a.place,a.pest,a.purpose,a.dilution,a.volume,a.timing,a.times,a.method,a.fumi_time,a.fumi_temp,a.soil,a.zone,a.target_pesticide,a.total_times,IFNULL(p.reg_date,''),a.crop_raw " +
                "FROM app a LEFT JOIN product p ON p.reg_no=a.reg_no WHERE a.id=?", arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) return out
            val labels = listOf("登録番号", "農薬名（商品名）", "農薬の種類", "用途", "登録を有する者", "剤型", "作物名", "適用場所", "病害虫・雑草名", "使用目的",
                "希釈倍数・使用量", "散布液量", "使用時期", "本剤の使用回数", "使用方法", "くん蒸時間", "くん蒸温度", "適用土壌", "適用地帯", "適用農薬名",
                "有効成分を含む農薬の総使用回数", "登録年月日", "作物名（FAMIC原文）")
            for (i in labels.indices) {
                val v = c.getString(i) ?: ""
                if (v.isNotBlank() && v != "-" && v != "－") out.add(labels[i] to v)
            }
        }
        return out
    }

    data class CropRow(val id: Long, val regNo: Int, val name: String, val pest: String, val use: String)

    fun rowsForCrop(ctx: Context, crop: String): List<CropRow> {
        val out = ArrayList<CropRow>()
        db(ctx).rawQuery("SELECT id,reg_no,name,pest,use FROM app WHERE crop=? ORDER BY name,reg_no,id", arrayOf(crop)).use { c ->
            while (c.moveToNext()) out.add(CropRow(c.getLong(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4)))
        }
        return out
    }
}
