package jp.noyaku.app.core

import org.junit.Test
import java.io.File

/** 作物ごとの主な病気・害虫（登録農薬数の多い順）を docs/ に書き出す。 */
class PestReportDumpTest {
    @Test
    fun dumpPestLists() {
        val h = TestData.hierarchy
        val sb = StringBuilder()
        sb.appendLine("# 作物ごとの主な病気・害虫（FAMIC 2026年12月1日掲載データ）")
        sb.appendLine()
        sb.appendLine("「病気・害虫から探す」画面と同じ集計。作物の階層（個別・群登録）を展開し、除外を適用し、同じ農薬・同じ病害虫で個別登録がある群登録は数えない。")
        sb.appendLine("数 = その病害虫に登録のある農薬（商品名）の数。病害虫名は末尾のカッコ書きを外してまとめている（原文は画面に表示）。各作物の上位15件。")
        val others = java.util.TreeMap<String, Int>()
        for ((cat, crops) in h.categories) {
            sb.appendLine()
            sb.appendLine("## $cat")
            for (c in crops) {
                val rows = TestData.search(c.name)
                val products = Grouping.byProduct(rows).size
                sb.appendLine()
                sb.appendLine("### ${c.name}（農薬 $products 剤・適用 ${rows.count { it.shadowedBy < 0 }} 行）")
                for (k in listOf(PestClass.Kind.DISEASE, PestClass.Kind.PEST)) {
                    val st = Grouping.pestStats(rows, k)
                    sb.appendLine("- ${k.label}（${st.size}種）: " + st.take(15).joinToString("、") { "${it.name} ${it.products}" })
                }
                for (r in rows) if (r.shadowedBy < 0 && PestClass.classify(r.pest, r.use) == PestClass.Kind.OTHER && r.pest.isNotBlank())
                    others.merge(TextNorm.display(r.pest) + "\t" + r.use, 1, Int::plus)
            }
        }
        File(TestData.root, "docs/pest_report.md").writeText(sb.toString())
        File(TestData.root, "docs/pest_other_names.tsv").writeText("# 病気にも害虫にも入れなかった病害虫名（検索作物の範囲）\t用途\t行数\n" +
            others.entries.joinToString("\n") { "${it.key}\t${it.value}" } + "\n")
    }
}
