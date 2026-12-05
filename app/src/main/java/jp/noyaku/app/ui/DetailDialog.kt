package jp.noyaku.app.ui

import android.app.Activity
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import jp.noyaku.app.R
import jp.noyaku.app.core.CropMatch
import jp.noyaku.app.data.Repo
import java.util.concurrent.Executors

/** 適用表 1 行の詳細（全項目＋階層判定＋RAC）。 */
object DetailDialog {
    private val exec = Executors.newSingleThreadExecutor()

    fun show(a: Activity, id: Long, match: CropMatch?) {
        exec.execute {
            val rows = Repo.detail(a, id)
            val reg = rows.firstOrNull { it.first == "登録番号" }?.second?.toIntOrNull()
            val ings = if (reg != null) Repo.ingredients(a, listOf(reg))[reg].orEmpty() else emptyList()
            val rac = Repo.rac(a)
            val use = rows.firstOrNull { it.first == "用途" }?.second.orEmpty()
            val name = rows.firstOrNull { it.first == "農薬名（商品名）" }?.second.orEmpty()
            val totals = Repo.totalsOf(a, id)
            val totalLines = totalUseLines(ings, totals)
            val summary = Repo.traits(a).summarize(ings.map { it.name }, use)
            BaseActivity.MAIN.post {
                if (a.isFinishing) return@post
                val sb = SpannableStringBuilder()
                fun line(label: String, value: String, color: Int? = null) {
                    val s = sb.length
                    sb.append(label).append("\n")
                    sb.setSpan(StyleSpan(Typeface.BOLD), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    val v = sb.length
                    sb.append(value).append("\n\n")
                    if (color != null) sb.setSpan(ForegroundColorSpan(color), v, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (match != null) {
                    val txt = when (match.kind) {
                        CropMatch.Kind.MATCH -> (if (match.depth == 0) "個別登録" else "群登録: ${match.node!!.name}（階層${match.depth}）") +
                            (if (match.conditions.isNotEmpty()) "\n条件: " + match.conditions.joinToString("・") else "") +
                            (if (match.unknownExclusions.isNotEmpty()) "\n除外リスト: " + match.unknownExclusions.joinToString("、") + "（いずれも検索作物を含まない）" else "")
                        else -> "${match.kind.label()}: ${match.reason}"
                    }
                    line("階層の判定", txt, ContextCompat.getColor(a, if (match.kind == CropMatch.Kind.MATCH) R.color.primary_dark else R.color.excluded))
                }
                for ((k, v) in rows) {
                    if (k == "使用時期") {
                        val st = sb.length
                        sb.append(k).append("\n")
                        sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.emphTiming(v)
                        sb.append("\n\n")
                        continue
                    }
                    if (k == "有効成分を含む農薬の総使用回数" && totalLines != null) {
                        line("成分別の総使用回数", totalLines.joinToString("\n"))
                        continue
                    }
                    line(k, v)
                    if (k == "農薬の種類" && ings.isNotEmpty()) {
                        line("有効成分（濃度）〔RACコード〕", ings.joinToString("\n") { "${it.name}（${it.concentration}）〔${rac.label(it.name)}〕" })
                    }
                }
                val d = sb.length
                sb.append(a.getString(R.string.disclaimer))
                sb.setSpan(ForegroundColorSpan(ContextCompat.getColor(a, R.color.disclaimer_fg)), d, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val tv = TextView(a).apply { text = sb; setTextIsSelectable(true); textSize = 14f; setPadding(56, 24, 56, 24) }
                val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
                traitBlock(a, summary, ings.map { it.name }, use, name)?.let { t ->
                    t.setPadding(40, 16, 40, 8)
                    box.addView(t)
                }
                box.addView(tv)
                AlertDialog.Builder(a)
                    .setTitle(name.ifEmpty { "詳細" })
                    .setView(ScrollView(a).apply { addView(box) })
                    .setPositiveButton("閉じる", null)
                    .show()
            }
        }
    }
}

fun CropMatch.Kind.label() = when (this) {
    CropMatch.Kind.MATCH -> "該当"
    CropMatch.Kind.EXCLUDED -> "除外"
    CropMatch.Kind.REVIEW -> "要確認（自動判定しない）"
    CropMatch.Kind.OTHER -> "対象外（別の作物/群）"
    CropMatch.Kind.UNKNOWN -> "対象外"
}
