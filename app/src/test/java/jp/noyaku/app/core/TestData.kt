package jp.noyaku.app.core

import java.io.File

object TestData {
    val root: File = File(System.getProperty("noyaku.root") ?: "..").absoluteFile
    val hierarchy: CropHierarchy by lazy {
        File(root, "app/src/main/assets/crop_hierarchy.csv").reader(Charsets.UTF_8).use { CropHierarchy.parse(it) }
    }
    /** FAMIC 適用表の作物名（重複なし、正規化済み）と行数。tools/build_data.py が出力 */
    val cropNames: Map<String, Int> by lazy {
        javaClass.classLoader!!.getResourceAsStream("crop_names.tsv")!!.reader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() }.associate { val (a, b) = it.split('\t'); a to b.toInt() }
    }

    data class Raw(val id: Long, val crop: String, val regNo: Int, val name: String, val use: String, val pest: String)

    /** 適用表の行（id, 作物名, 登録番号, 農薬名, 用途, 病害虫名）。tools/build_data.py が出力 */
    val appRows: List<Raw> by lazy {
        javaClass.classLoader!!.getResourceAsStream("app_rows.tsv")!!.reader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() }.map { val p = it.split('\t'); Raw(p[0].toLong(), p[1], p[2].toInt(), p[3], p[4], p.getOrElse(5) { "" }) }
    }
    private val byCrop: Map<String, List<Raw>> by lazy { appRows.groupBy { it.crop } }
    private val reports = HashMap<String, CropReport>()

    fun report(crop: String): CropReport = reports.getOrPut(crop) { CropReport.build(hierarchy, crop, cropNames) }

    /** アプリの Repo.search と同じ手順（該当作物名の行 → 個別優先の印付け）。並びは農薬名順。 */
    fun search(crop: String): List<AppRow> {
        val r = report(crop)
        val out = ArrayList<AppRow>()
        for (n in r.matchedNames) for (x in byCrop[n].orEmpty()) out.add(AppRow(x.id, x.regNo, x.name, x.use, "", x.crop, x.pest, r.matchFor(n)!!))
        out.sortWith(compareBy<AppRow> { it.name }.thenBy { it.regNo }.thenBy { it.pest }.thenBy { it.id })
        return Dedup.mark(out)
    }
}
