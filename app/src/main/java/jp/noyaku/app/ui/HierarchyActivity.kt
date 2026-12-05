package jp.noyaku.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import jp.noyaku.app.R
import jp.noyaku.app.core.CropMatch
import jp.noyaku.app.core.CropReport
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityScrollBinding

/** 階層の確認: 展開した階層・階層ごとの件数・該当/除外/要確認の作物名一覧（タップでその作物名の登録一覧）。 */
class HierarchyActivity : BaseActivity() {
    private lateinit var b: ActivityScrollBinding
    private var report: CropReport? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityScrollBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.scroll)
        val crop = intent.getStringExtra("crop") ?: "こまつな"
        supportActionBar?.title = "階層の確認: $crop"
        bg {
            val r = Repo.report(this, crop)
            ui { report = r; render(r) }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: CharSequence, size: Float = 14f, color: Int = 0xFF212121.toInt(), bold: Boolean = false, top: Int = 0): TextView =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(top), 0, dp(2))
            b.content.addView(this)
        }

    private fun cropLine(m: CropMatch, r: CropReport, mark: String, color: Int) {
        val extra = buildString {
            if (m.conditions.isNotEmpty()) append("　条件: ").append(m.conditions.joinToString("・"))
            if (m.viaList) append("　［列挙］")
            if (m.kind != CropMatch.Kind.MATCH) append("\n　　理由: ").append(m.reason)
        }
        val tv = text("$mark ${m.cropName}（${r.rows(m)}行）$extra", 13f, color)
        tv.setPadding(dp(14), dp(4), 0, dp(4))
        tv.setBackgroundResource(android.R.drawable.list_selector_background)
        tv.setOnClickListener {
            startActivity(Intent(this, CropRowsActivity::class.java).putExtra("crop", r.target.name).putExtra("cropName", m.cropName))
        }
    }

    private fun render(r: CropReport) {
        val c = ContextCompat.getColor(this, R.color.excluded)
        val rv = ContextCompat.getColor(this, R.color.review)
        val muted = ContextCompat.getColor(this, R.color.muted)
        text("「${r.target.name}」を選ぶと、次の作物名で登録された農薬を検索結果に含めます。作物名をタップすると、その作物名の登録一覧（除外したものも）を見られます。", 13f, muted)
        // 展開された階層
        text("展開した階層", 16f, bold = true, top = 10)
        for ((n, d) in r.levels) {
            val parents = if (n.parents.isEmpty()) "" else "（上位: ${n.parents.joinToString("・")}）"
            text("${"　".repeat(d)}${if (d == 0) "◎" else "└"} ${n.name}　該当 ${r.rowsAt(n)} 行 / 除外 ${r.excludedRowsAt(n)} 行$parents", 14f,
                Badges.levelColor(b.content, d))
        }
        text("合計: 該当 ${r.matched.sumOf { r.rows(it) }} 行（作物名 ${r.matched.size} 種）、除外 ${r.excluded.sumOf { r.rows(it) }} 行（${r.excluded.size} 種）、要確認 ${r.review.sumOf { r.rows(it) }} 行（${r.review.size} 種）", 13f, top = 4)
        for ((n, d) in r.levels) {
            text("階層$d　${n.name}${if (d == 0) "（個別登録）" else "（群登録）"}", 15f, Badges.levelColor(b.content, d), bold = true, top = 14)
            if (n.note.isNotEmpty()) text(n.note, 12f, muted)
            val ms = r.matchedAt(n)
            val es = r.excludedAt(n)
            if (ms.isEmpty() && es.isEmpty()) text("　（現在のデータにこの作物名の登録はありません）", 13f, muted)
            for (m in ms) cropLine(m, r, "○", Badges.levelColor(b.content, d))
            for (m in es) cropLine(m, r, "×", c)
        }
        text("要確認（自動判定しない）", 15f, rv, bold = true, top = 16)
        text("作物名が汎用的・説明的（「〜が加害する農作物等」「畑作物」など）で、${r.target.name}に使えるかを機械的に決められないもの。検索結果には含めていません。ラベルで確認してください。", 12f, muted)
        if (r.review.isEmpty()) text("　なし", 13f, muted)
        for (m in r.review) cropLine(m, r, "？", rv)
        val unk = r.matched.flatMap { it.unknownExclusions }.distinct().sorted()
        text("該当した群の除外リストにあった作物名（${unk.size}種）", 15f, bold = true, top = 16)
        text("階層表に無い＝「${r.target.name}」を含まないと判断した名前です。もし${r.target.name}を含む群があれば、作物階層CSVに追加してください。", 12f, muted)
        text(unk.joinToString("、"), 13f)
        b.content.addView(View(this).apply { minimumHeight = dp(24) })
        DevTools.onHierarchyRendered(this, b.content, b.scroll)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "テキストでコピー")
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1) {
            val r = report ?: return true
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("階層の確認", r.toText()))
            Toast.makeText(this, "コピーしました", Toast.LENGTH_SHORT).show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
