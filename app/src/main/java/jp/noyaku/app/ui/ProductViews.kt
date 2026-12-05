package jp.noyaku.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import jp.noyaku.app.R
import jp.noyaku.app.core.ProductGroup
import jp.noyaku.app.core.RacTable
import jp.noyaku.app.core.TraitTable
import jp.noyaku.app.core.IngredientTrait
import jp.noyaku.app.core.TextNorm
import jp.noyaku.app.core.Timing
import jp.noyaku.app.core.TotalUse
import jp.noyaku.app.data.Repo
import java.util.concurrent.Executors

fun levelLabel(depth: Int) = if (depth == 0) "個別" else "群$depth"

/** 検索結果: 1 農薬（商品名）= 1 行。病害虫はまとめて表示し、タップで病害虫ごとの内訳。 */
class ProductAdapter : RecyclerView.Adapter<ProductAdapter.VH>() {
    var items: List<ProductGroup> = emptyList()
    var rac: RacTable? = null
    var traits: TraitTable? = null
    var ings: Map<Int, List<Repo.Ingredient>> = emptyMap()
    /** 適用表の行 id → 使用時期。一覧の「使用時期」の強調表示に使う。 */
    var timings: Map<Long, String> = emptyMap()
    var onClick: (ProductGroup) -> Unit = {}
    /** 病害虫を 1 つに絞った一覧では「病害虫」行に原文の表記だけ出す */
    var pestLabel: String = "病害虫"

    fun submit(list: List<ProductGroup>) { items = list; notifyDataSetChanged() }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.name)
        val use: TextView = v.findViewById(R.id.use)
        val timing: TextView = v.findViewById(R.id.timing)
        val timingNote: TextView = v.findViewById(R.id.timingNote)
        val ingredients: TextView = v.findViewById(R.id.ingredients)
        val trait: TextView = v.findViewById(R.id.trait)
        val badge: TextView = v.findViewById(R.id.badge)
        val levels: TextView = v.findViewById(R.id.levels)
        val pests: TextView = v.findViewById(R.id.pests)
        val note: TextView = v.findViewById(R.id.note)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_product, parent, false))

    override fun getItemCount() = items.size

    /** 登録番号の下に使用時期を目立たせる。規則は core/Timing.kt（収穫前日数が読めれば一番長いもの）。 */
    private fun bindTiming(h: VH, g: ProductGroup) {
        val rows = g.rows.filter { it.shadowedBy < 0 }.ifEmpty { g.rows }
        val sum = Timing.summarize(rows.map { timings[it.id] })
        if (sum.isEmpty) {
            h.timing.visibility = View.GONE; h.timingNote.visibility = View.GONE
            return
        }
        h.timing.visibility = View.VISIBLE
        h.timing.text = sum.primary
        if (sum.kind == Timing.Kind.PRE_HARVEST) {
            h.timing.setBackgroundResource(R.drawable.badge_timing_phi)
            h.timing.setTextColor(0xFFBF360C.toInt())
            h.timing.textSize = 15f
        } else {
            h.timing.setBackgroundResource(R.drawable.badge_timing_stage)
            h.timing.setTextColor(0xFF1B5E20.toInt())
            h.timing.textSize = 13f
        }
        h.timingNote.visibility = if (sum.range.isEmpty()) View.GONE else View.VISIBLE
        h.timingNote.text = sum.range
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        val g = items[pos]
        h.name.text = g.name
        h.use.text = "${g.use}・" + g.regNos.joinToString("・") { "第${it}号" }
        bindTiming(h, g)
        val list = g.regNos.firstNotNullOfOrNull { ings[it] }
        val rt = rac
        h.ingredients.text = "有効成分: " + (list?.joinToString("、") { i -> "${i.name}〔RAC ${rt?.label(i.name) ?: "—"}〕" } ?: g.rows.first().ingredients)
        val tl = traits?.let { t -> list?.let { l -> t.summarize(l.map { it.name }, g.use).listLine() } }
        h.trait.visibility = if (tl == null) View.GONE else View.VISIBLE
        h.trait.text = tl.orEmpty()
        Badges.bind(h.badge, g.bestRow.match)
        h.levels.text = "登録: " + g.levels.joinToString("／") { lv ->
            val raw = lv.cropNames
            val label = if (raw.size == 1 && raw[0] == lv.node) lv.node
            else lv.node + "（" + raw.first() + (if (raw.size > 1) " ほか${raw.size - 1}表記" else "") + "）"
            "${levelLabel(lv.depth)} $label"
        }
        h.pests.text = if (g.pests.isEmpty()) "$pestLabel: —" else "$pestLabel（${g.pests.size}）: " + g.pests.joinToString("、")
        val notes = ArrayList<String>()
        val conds = g.rows.filter { it.shadowedBy < 0 }.flatMap { it.match.conditions }.distinct()
        if (conds.isNotEmpty()) notes.add("条件付きの登録あり: " + conds.joinToString("・"))
        if (g.rows.any { it.shadowedBy < 0 && it.match.viaList }) notes.add("複数作物の列挙の中で該当する登録を含む")
        val shadow = g.rows.count { it.shadowedBy >= 0 }
        if (shadow > 0) notes.add("上位群の重複 $shadow 行を含む（個別登録が優先）")
        notes.add("タップで病害虫ごとの使用方法")
        h.note.visibility = View.VISIBLE
        h.note.text = notes.joinToString("\n")
        h.itemView.setOnClickListener { onClick(g) }
    }
}

/** 農薬名をクリップボードへ。Android 13 以上はシステムの表示があるので Toast は出さない。 */
fun copyProductName(a: Activity, name: String) {
    val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("農薬名", name))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(a, R.string.copied, Toast.LENGTH_SHORT).show()
    }
}

/** ダイアログ見出し: 農薬名＋コピーボタン。長押しでもコピー（このダイアログだけ）。 */
fun productDialogTitle(a: Activity, name: String): View {
    val dp = a.resources.displayMetrics.density
    val row = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding((20 * dp).toInt(), (18 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
    }
    row.addView(TextView(a).apply {
        text = name
        textSize = 20f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(0xFF212121.toInt())
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        setOnLongClickListener { copyProductName(a, name); true }
    })
    row.addView(ImageButton(a).apply {
        setImageResource(R.drawable.ic_copy)
        contentDescription = a.getString(R.string.copy_name)
        val ta = a.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless))
        background = ta.getDrawable(0); ta.recycle()
        val s = (40 * dp).toInt()
        layoutParams = LinearLayout.LayoutParams(s, s)
        setOnClickListener { copyProductName(a, name) }
    })
    return row
}

/** 「どんな薬か」(参考): 予/治・効き方・成分ごとの特徴。出典のタイトルと URL は別画面。 */
internal fun traitBlock(a: Activity, s: jp.noyaku.app.core.ProductTraits, ings: List<String>, use: String, productName: String): View? {
    if (!s.fungicide && !s.insecticide) return null
    val sb = SpannableStringBuilder()
    fun bold(t: String) { val st = sb.length; sb.append(t); sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    bold("どんな薬か（参考）\n")
    if (s.fungicide) {
        bold("予/治: ")
        sb.append(if (s.label == "—") "—（出典に記載なし）" else s.label + (if (s.partial) "（一部の成分は不明）" else ""))
        sb.append("　予=予防　治=治療\n")
        if (s.label != "—") sb.append("浸透移行: ").append(if (s.systemic) "あり" else "弱い／なし").append("\n")
    }
    if (s.insecticide && s.tags.isNotEmpty()) { bold("効き方: "); sb.append(s.tags.joinToString("・")).append("\n") }
    if (s.traits.isEmpty()) sb.append("この製品の成分については、出典に記載がありませんでした。\n")
    for (t in s.traits) {
        sb.append("\n"); bold("${t.name}"); sb.append("（${t.kind}・根拠: ${t.basis}）\n")
        if (t.kind == "殺菌" && t.rated) sb.append("予防 ${t.prevent.ifEmpty { "—" }}　治療 ${t.cure.ifEmpty { "—" }}　浸透移行 ${t.systemic.ifEmpty { "—" }}\n")
        sb.append(t.text).append("\n")
    }
    sb.append("\n※ 公的機関・業界団体の資料の要約です。系統(FRAC/IRACコード)単位の特徴を含み、製品ごとの性能を保証するものではありません。必ずラベルを確認してください。")
    val col = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(0xFFF1F8E9.toInt())
        setPadding(24, 14, 24, 10)
    }
    col.addView(TextView(a).apply {
        text = sb; textSize = 13f; setTextColor(0xFF212121.toInt())
    })
    if (s.traits.any { it.source.isNotBlank() }) {
        col.addView(MaterialButton(a, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = a.getString(R.string.view_sources)
            textSize = 13f
            insetTop = 0; insetBottom = 0
            minimumHeight = 0
            setPadding(24, 8, 24, 8)
            setOnClickListener { SourcesActivity.open(a, productName, ings, use) }
        })
    }
    return col
}

/** 成分別の総使用回数を「成分名: 3回以内」の行にする。取れなければ null（古い DB など）。 */
fun totalUseLines(ings: List<Repo.Ingredient>, totals: List<String>): List<String>? {
    val e = TotalUse.entries(ings.map { it.totalName }, totals)
    if (e.isEmpty()) return null
    return e.map { if (it.label.isEmpty()) it.value else "${it.label}: ${it.value}" }
}

/** 使用時期の値を目立たせる（太字・大きめ・色）。 */
fun SpannableStringBuilder.emphTiming(text: String) {
    val s = length
    append(text)
    setSpan(StyleSpan(Typeface.BOLD), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    setSpan(android.text.style.RelativeSizeSpan(1.15f), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    setSpan(ForegroundColorSpan(if (Timing.phi(text) != null) 0xFFBF360C.toInt() else 0xFF1B5E20.toInt()), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    setSpan(android.text.style.BackgroundColorSpan(if (Timing.phi(text) != null) 0xFFFFF3E0.toInt() else 0xFFE8F5E9.toInt()), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

/** 1 農薬の病害虫ごとの内訳。各行をタップすると適用表 1 行の詳細（DetailDialog）。 */
object ProductDialog {
    private val exec = Executors.newSingleThreadExecutor()

    fun show(a: Activity, g: ProductGroup, crop: String, preserveOrder: Boolean = false, fromGuide: Boolean = false) {
        exec.execute {
            val usage = Repo.usageOf(a, g.rows.map { it.id })
            val totalsMap = Repo.totalsMapOf(a, g.rows.map { it.id })
            val ingList = g.regNos.firstNotNullOfOrNull { Repo.ingredients(a, listOf(it))[it] }.orEmpty()
            val summary = Repo.traits(a).summarize(ingList.map { it.name }, g.use)
            BaseActivity.MAIN.post {
                if (a.isFinishing) return@post
                val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 16, 40, 16) }
                val visible = g.rows.filter { it.shadowedBy < 0 }
                val head = TextView(a).apply {
                    text = "「$crop」に登録のある病害虫（群登録を含み、「〜を除く」は除外済み）。${visible.size} 行。行をタップすると全項目を表示します。"
                    textSize = 13f; setTextColor(ContextCompat.getColor(a, R.color.muted)); setPadding(16, 0, 16, 12)
                }
                box.addView(head)
                traitBlock(a, summary, ingList.map { it.name }, g.use, g.name)?.let { box.addView(it) }
                val sorted = if (preserveOrder) visible else visible.sortedWith(compareBy({ TextNorm.key(it.pest) }, { it.match.depth }, { it.id }))
                for (r in sorted) {
                    val sb = SpannableStringBuilder()
                    fun label(l: String, v: String) {
                        if (v.isBlank() || v == "-" || v == "－") return
                        val s = sb.length
                        sb.append(l)
                        sb.setSpan(StyleSpan(Typeface.BOLD), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.append(v).append("\n")
                    }
                    val s0 = sb.length
                    sb.append(if (r.pest.isBlank()) "（病害虫名なし）" else TextNorm.display(r.pest))
                    sb.setSpan(StyleSpan(Typeface.BOLD), s0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.append("\n")
                    val s1 = sb.length
                    sb.append("〔${levelLabel(r.match.depth)}〕")
                    sb.setSpan(ForegroundColorSpan(Badges.levelColor(box, r.match.depth)), s1, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.append("\n")
                    label("登録作物名: ", r.crop + if (r.match.conditions.isEmpty()) "" else "（条件: " + r.match.conditions.joinToString("・") + "）")
                    val u = usage[r.id]
                    if (u != null) {
                        label("希釈倍数・使用量: ", u.dilution)
                        if (u.timing.isNotBlank() && u.timing != "-" && u.timing != "－") {
                            val st = sb.length
                            sb.append("使用時期: ")
                            sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            sb.emphTiming(u.timing)
                            sb.append("\n")
                        }
                        label("使用回数: ", u.times)
                        totalUseLines(ingList, totalsMap[r.id].orEmpty())?.let { ls ->
                            label("成分別総使用回数: ", if (ls.size == 1) ls[0] else "\n" + ls.joinToString("\n") { "　$it" })
                        }
                        label("使用方法: ", u.method)
                    }
                    val tv = TextView(a).apply {
                        text = sb; textSize = 14f; setTextColor(0xFF212121.toInt()); setPadding(16, 14, 16, 14)
                        val ta = a.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                        background = ta.getDrawable(0); ta.recycle()
                        setOnClickListener { DetailDialog.show(a, r.id, r.match) }
                    }
                    box.addView(tv)
                    box.addView(View(a).apply { setBackgroundColor(0xFFE0E0E0.toInt()); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1) })
                }
                val disc = TextView(a).apply {
                    text = a.getString(R.string.disclaimer); textSize = 12f
                    setTextColor(ContextCompat.getColor(a, R.color.disclaimer_fg)); setPadding(16, 16, 16, 0)
                }
                box.addView(disc)
                AlertDialog.Builder(a)
                    .setCustomTitle(productDialogTitle(a, g.name))
                    .setView(ScrollView(a).apply { addView(box) })
                    .setNeutralButton(R.string.show_all) { _, _ ->
                        a.startActivity(Intent(a, AllRowsActivity::class.java).putExtra("name", g.name).putExtra("crop", crop).putExtra("fromGuide", fromGuide))
                    }
                    .setPositiveButton("閉じる", null)
                    .apply { if (fromGuide) setNegativeButton(R.string.detail_search) { _, _ -> BaseActivity.startDetailSearch(a, crop) } }
                    .show()
            }
        }
    }
}
