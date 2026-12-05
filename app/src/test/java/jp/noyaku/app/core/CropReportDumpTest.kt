package jp.noyaku.app.core

import org.junit.Test
import java.io.File

/** 検索画面に出す全作物の階層判定レポートを docs/ に書き出す（実データで確認するため）。 */
class CropReportDumpTest {
    @Test
    fun dumpKomatsunaReport() {
        val r = CropReport.build(TestData.hierarchy, "こまつな", TestData.cropNames)
        val out = File(TestData.root, "docs/crop_report_こまつな.txt")
        out.parentFile.mkdirs()
        out.writeText(r.toText())
    }

    @Test
    fun dumpAllCropReports() {
        val h = TestData.hierarchy
        val dir = File(TestData.root, "docs/crop_reports").apply { mkdirs() }
        val sum = StringBuilder()
        sum.appendLine("# 作物ごとの階層判定まとめ（FAMIC 2026年12月1日掲載データ）")
        sum.appendLine()
        sum.appendLine("tools/build_hierarchy.py が作る作物階層表（農林水産省の作物分類＋旧来の群）で、DB の全作物名 ${TestData.cropNames.size} 件を判定した結果。")
        sum.appendLine("該当=検索結果に含める適用表の行数、除外=群登録だが除外リストに当たるため含めない行数、要確認=自動判定しない作物名の数（行数）。各作物の内訳は crop_reports/<作物>.txt。")
        sum.appendLine()
        sum.appendLine("| 画面の分類 | 作物 | 階層（距離） | 該当 行 | うち個別 行 | 除外 行（名） | 要確認 名（行） |")
        sum.appendLine("|---|---|---|---:|---:|---:|---:|")
        for ((cat, crops) in h.categories) for (c in crops) {
            val r = CropReport.build(h, c.name, TestData.cropNames)
            File(dir, "${c.name}.txt").writeText(r.toText())
            val chain = r.levels.joinToString(" / ") { "${it.first.name}(${it.second})" }
            val total = r.matched.sumOf { r.rows(it) }
            val ind = r.levels.firstOrNull()?.let { r.rowsAt(it.first) } ?: 0
            val ex = r.excluded.sumOf { r.rows(it) }
            sum.appendLine("| $cat | ${c.name} | $chain | $total | $ind | $ex（${r.excluded.size}） | ${r.review.size}（${r.review.sumOf { r.rows(it) }}） |")
        }
        File(TestData.root, "docs/crop_report_summary.md").writeText(sum.toString())
    }
}
