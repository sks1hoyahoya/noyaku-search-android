package jp.noyaku.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import jp.noyaku.app.R
import jp.noyaku.app.core.AppRow
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.core.CropNode
import jp.noyaku.app.core.Grouping
import jp.noyaku.app.core.ProductGroup
import jp.noyaku.app.core.Popularity
import jp.noyaku.app.core.ProductSort
import jp.noyaku.app.core.PestClass
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityGuideBinding

/**
 * 「病気・害虫から探す」: 分類（果菜類/葉茎菜類/根菜類/豆類）→ 作物 → 病気/害虫 → 病害虫名 → 農薬一覧。
 * 作物の階層展開・除外・個別登録優先は通常の検索と同じ（Repo.allRows）。
 */
class GuideActivity : BaseActivity() {
    private lateinit var b: ActivityGuideBinding
    private val choices = ChoiceAdapter()
    private val products = ProductAdapter()

    private var category: String? = null
    private var crop: CropNode? = null
    private var kind: PestClass.Kind? = null
    private var pest: String? = null
    private var rows: List<AppRow> = emptyList()
    private var loadSeq = 0
    private lateinit var racFilter: RacFilterController
    private var racScope = ""

    override val offersDetailSearch = true
    override fun detailSearchCrop(): String? = crop?.name

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityGuideBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.list)
        b.toolbar.setNavigationOnClickListener { back() }
        b.detailBtn.setOnClickListener { openDetailSearch(detailSearchCrop()) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.VERTICAL))
        products.onClick = { g ->
            val c = crop
            val k = kind
            val p = pest
            if (c != null && k != null && p != null) {
                val all = Grouping.cropKindRowsForProduct(rows, g.name, k, p)
                ProductDialog.show(this, ProductGroup(g.name, all), c.name, preserveOrder = true, fromGuide = true)
            }
        }
        products.pestLabel = "登録の病害虫名"
        racFilter = RacFilterController(this, b.racButton) { if (pest != null) showProducts(crop!!, kind!!, pest!!, rows) }
        val sorts = listOf(getString(R.string.sort_popular), getString(R.string.sort_name))
        b.sortSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, sorts)
        b.sortSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { if (pest != null) showProducts(crop!!, kind!!, pest!!, rows) }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        render()
        DevTools.onGuideCreated(this)
    }

    /** 1 段戻る（最初の画面なら閉じる）。 */
    private fun back() {
        when {
            pest != null -> pest = null
            kind != null -> kind = null
            crop != null -> { crop = null; rows = emptyList() }
            category != null -> category = null
            else -> { finish(); return }
        }
        render()
    }

    /** 指定の段まで一度に進める（デバッグのスクリーンショット用にも使う）。 */
    internal fun jump(category: String?, crop: String?, kind: String?, pest: String?) {
        this.category = category
        this.crop = crop?.let { Repo.hierarchy(this).resolve(it) }
        this.kind = PestClass.Kind.values().firstOrNull { it.label == kind }
        this.pest = pest
        rows = emptyList()
        render()
    }

    private fun crumb(): String = listOfNotNull(category, crop?.name, kind?.label, pest).joinToString(" ＞ ").ifEmpty { "分類を選んでください" }

    private fun render() {
        b.crumb.text = crumb()
        b.detailBtn.text = if (crop != null) "詳しく探す（${crop!!.name}）" else getString(R.string.detail_search)
        b.empty.visibility = View.GONE
        b.progress.visibility = View.GONE
        val cat = category
        val c = crop
        val k = kind
        val p = pest
        if (p == null) racScope = ""
        when {
            cat == null -> showCategories()
            c == null -> showCrops(cat)
            else -> withRows(c) { all ->
                when {
                    k == null -> showKinds(c, all)
                    p == null -> showPests(c, k, all)
                    else -> showProducts(c, k, p, all)
                }
            }
        }
    }

    private fun withRows(c: CropNode, f: (List<AppRow>) -> Unit) {
        if (rows.isNotEmpty()) { f(rows); return }
        val seq = ++loadSeq
        b.progress.visibility = View.VISIBLE
        b.header.text = "「${c.name}」の登録を集計しています…"
        b.list.adapter = null
        bg {
            try {
                val r = Repo.allRows(this, c.name)
                val ings = Repo.ingredients(this, r.map { it.regNo })
                val timings = Repo.timingsOf(this, r.map { it.id })
                val rac = Repo.rac(this)
                val traits = Repo.traits(this)
                Repo.ranks(this)
                ui {
                    if (seq != loadSeq || crop?.name != c.name) return@ui
                    products.ings = ings; products.rac = rac; products.traits = traits; products.timings = timings
                    rows = r
                    b.progress.visibility = View.GONE
                    f(r)
                }
            } catch (e: Exception) {
                ui { b.progress.visibility = View.GONE; b.header.text = "集計できませんでした: ${e.message}" }
            }
        }
    }

    private fun setChoices(header: String, items: List<ChoiceAdapter.Item>) {
        b.sortBar.visibility = View.GONE
        b.header.text = header
        choices.items = items
        b.list.adapter = choices
        b.empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showCategories() {
        val cats = Repo.hierarchy(this).categories
        setChoices("作物の分類を選んでください。", cats.map { (name, crops) ->
            ChoiceAdapter.Item(name, crops.joinToString("、") { it.name }, "${crops.size}作物") { category = name; render() }
        })
    }

    private fun showCrops(cat: String) {
        val h = Repo.hierarchy(this)
        val crops = h.categories[cat].orEmpty()
        val note = when (cat) {
            "果菜類" -> "\nいちご・すいか・メロンは農薬登録の分類では「果実的野菜」ですが、ここでは果菜類に入れています。"
            "豆類" -> "\n未成熟で収穫するもの（えだまめ等）と種実（だいず等）は農薬登録では別の作物群です。"
            else -> ""
        }
        val hasGroup = crops.any { h.isGroup(it.name) }
        val groupNote = if (hasGroup) "\n「（作物群）」の品目は、その群全体に使える登録（群そのものと上位の群の登録）だけを表示します。こまつな・みずななど個別の作物にだけ登録された農薬は含めません（個別の品目を選んでください）。" else ""
        setChoices("作物を選んでください。下の行は農薬登録上の作物群（この群の登録も含めて探します）。$note$groupNote", crops.map { n ->
            val groups = h.ancestors(n.name).map { it.first.name }
            val sub = groups.joinToString(" ・ ") + if (h.isGroup(n.name)) "\n（作物群）群全体に使える登録だけを表示" else ""
            ChoiceAdapter.Item(n.name, sub, "") { crop = n; rows = emptyList(); render() }
        })
    }

    private fun showKinds(c: CropNode, all: List<AppRow>) {
        val items = listOf(PestClass.Kind.DISEASE, PestClass.Kind.PEST).map { k ->
            val st = Grouping.pestStats(all, k)
            val n = Grouping.byProduct(all.filter { PestClass.classify(it.pest, it.use) == k }).size
            ChoiceAdapter.Item(k.label, "主な${k.label}: " + st.take(4).joinToString("、") { it.name }, "${st.size}種・${n}剤") { kind = k; render() }
        }
        setChoices("「${c.name}」で調べるのは病気ですか、害虫ですか。\n（殺虫殺菌剤は病害虫名ごとに両方に入ります）", items)
    }

    private fun showPests(c: CropNode, k: PestClass.Kind, all: List<AppRow>) {
        val st = Grouping.pestStats(all, k)
        setChoices("「${c.name}」の${k.label}（登録のある農薬の数が多い順）。数字は農薬の数です。", st.map { s ->
            val sub = if (s.variants.size > 1 || s.variants.firstOrNull() != s.name) "表記: " + s.variants.joinToString("、") else ""
            ChoiceAdapter.Item(s.name, sub, "${s.products}剤") { pest = s.name; render() }
        })
    }

    private fun showProducts(c: CropNode, k: PestClass.Kind, p: String, all: List<AppRow>) {
        val pr = Grouping.rowsForPest(all, p, k)
        val sort = if (b.sortSpinner.selectedItemPosition <= 0) ProductSort.POPULAR else ProductSort.NAME
        val sorted = Popularity.sort(Grouping.byProduct(pr), sort) { Repo.rankOf(this, it) }
        // 作物・種別・病害虫が変わったら RAC の絞り込みは解除（並び替えでは残す）
        val scope = "${c.name}|${k.label}|$p"
        if (scope != racScope) { racScope = scope; racFilter.reset() }
        val groups = racFilter.filter(sorted, products.ings, products.rac!!, products.traits!!)
        val lv = groups.groupingBy { it.bestDepth }.eachCount().toSortedMap()
        val order = if (sort == ProductSort.POPULAR) getString(R.string.sort_popular_hint) else "名前順"
        b.sortBar.visibility = View.VISIBLE
        b.header.text = "「${c.name}」の「$p」に登録のある農薬 ${sorted.size} 剤（1農薬1行）。" +
            lv.entries.joinToString("　", prefix = "\n一番具体的な登録: ") { "${levelLabel(it.key)} ${it.value}剤" } +
            "\n群登録の除外（「〜を除く」）は適用済み。タップで使用方法。\n$order" +
            racFilter.summary().let { if (it.isEmpty()) "" else "\n$it" } +
            DataDate.labelOf(Repo.meta(this)).let { if (it.isEmpty()) "" else "\n$it" }
        products.submit(groups)
        b.list.adapter = products
        b.empty.visibility = if (groups.isEmpty()) View.VISIBLE else View.GONE
    }
}

class ChoiceAdapter : RecyclerView.Adapter<ChoiceAdapter.VH>() {
    class Item(val title: String, val sub: String, val count: String, val onClick: () -> Unit)
    var items: List<Item> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.title)
        val sub: TextView = v.findViewById(R.id.sub)
        val count: TextView = v.findViewById(R.id.count)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_choice, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val it = items[pos]
        h.title.text = it.title
        h.sub.text = it.sub
        h.sub.visibility = if (it.sub.isEmpty()) View.GONE else View.VISIBLE
        h.count.text = it.count
        h.itemView.setOnClickListener { _ -> it.onClick() }
    }
}
