package jp.noyaku.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import jp.noyaku.app.R
import jp.noyaku.app.core.AppRow
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.core.CropReport
import jp.noyaku.app.core.Grouping
import jp.noyaku.app.core.Popularity
import jp.noyaku.app.core.ProductSort
import jp.noyaku.app.core.RacTable
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityMainBinding

class MainActivity : BaseActivity() {
    private lateinit var b: ActivityMainBinding
    private val adapter = ProductAdapter()
    private var crops: List<String> = emptyList()
    private val uses = listOf("すべて", "殺虫剤", "殺菌剤", "殺虫殺菌剤", "除草剤", "その他")
    private var lastRows: List<AppRow> = emptyList()
    private var baseSummary = ""
    private lateinit var racFilter: RacFilterController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.results, back = true)
        b.results.layoutManager = LinearLayoutManager(this)
        b.results.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.VERTICAL))
        b.results.adapter = adapter
        racFilter = RacFilterController(this, b.racButton) { applyFilter() }
        b.useSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, uses)
        val sorts = listOf(getString(R.string.sort_popular), getString(R.string.sort_name))
        b.sortSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, sorts)
        b.searchButton.setOnClickListener { search() }
        b.showShadowed.setOnCheckedChangeListener { _, _ -> applyFilter() }
        b.sortSpinner.onItemSelectedListener = simpleSelected { applyFilter() }
        val ime = TextView.OnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH) { search(); true } else false }
        b.keyword.setOnEditorActionListener(ime)
        b.pest.setOnEditorActionListener(ime)
        b.summary.setOnClickListener { openHierarchy() }
        adapter.onClick = { g -> currentCrop()?.let { ProductDialog.show(this, g, it) } }
        b.useSpinner.onItemSelectedListener = simpleSelected { if (crops.isNotEmpty()) search() }
        b.cropSpinner.onItemSelectedListener = simpleSelected { if (crops.isNotEmpty()) search() }
        loadCrops()
        DevTools.onMainCreated(this) { lastRows }
    }

    override fun onRestart() {
        super.onRestart()
        loadCrops() // データ更新・階層表の取り込み後に作り直す
    }

    private fun simpleSelected(f: () -> Unit) = object : AdapterView.OnItemSelectedListener {
        var first = true
        override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { if (first) { first = false; return }; f() }
        override fun onNothingSelected(p: AdapterView<*>?) {}
    }

    private fun loadCrops() {
        b.progress.visibility = View.VISIBLE
        b.summary.text = "データを準備しています…"
        bg {
            try {
                Repo.ensureDb(this)
                val list = Repo.hierarchy(this).selectableCrops.map { it.name }
                ui {
                    val prev = b.cropSpinner.selectedItem as? String
                    crops = list
                    b.cropSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, list)
                    val want = intent.getStringExtra("crop") ?: prev
                    want?.let { p -> list.indexOf(p).takeIf { it >= 0 }?.let { b.cropSpinner.setSelection(it) } }
                    search()
                }
            } catch (e: Exception) {
                ui { b.progress.visibility = View.GONE; b.summary.text = "データを読み込めません: ${e.message}" }
            }
        }
    }

    private fun currentCrop(): String? = b.cropSpinner.selectedItem as? String

    private fun search() {
        val crop = currentCrop() ?: return
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(b.root.windowToken, 0)
        val f = Repo.Filter(
            use = (b.useSpinner.selectedItem as String).let { if (it == "すべて") "" else it },
            keyword = b.keyword.text?.toString() ?: "",
            pest = b.pest.text?.toString() ?: "",
        )
        b.progress.visibility = View.VISIBLE
        b.empty.visibility = View.GONE
        bg {
            try {
                val report = Repo.report(this, crop)
                val rows = Repo.search(this, report, report.matchedNames, f)
                val ings = Repo.ingredients(this, rows.map { it.regNo })
                val timings = Repo.timingsOf(this, rows.map { it.id })
                val rac = Repo.rac(this)
                val traits = Repo.traits(this)
                Repo.ranks(this)
                ui {
                    adapter.rac = rac
                    adapter.traits = traits
                    adapter.ings = ings
                    adapter.timings = timings
                    lastRows = rows
                    racFilter.reset() // 新しい検索結果では RAC の絞り込みを解除
                    baseSummary = summaryText(report, rows)
                    applyFilter()
                    b.progress.visibility = View.GONE
                    DevTools.onMainResults(this, lastRows, crop)
                }
            } catch (e: Exception) {
                ui { b.progress.visibility = View.GONE; b.summary.text = "検索できませんでした: ${e.message}" }
            }
        }
    }

    private fun summaryText(r: CropReport, rows: List<AppRow>): String {
        val shown = rows.filter { it.shadowedBy < 0 }
        val hidden = rows.size - shown.size
        val products = Grouping.byProduct(rows).size
        val per = r.levels.joinToString("　") { (n, d) ->
            val c = shown.count { it.match.node?.name == n.name }
            "${levelLabel(d)} ${n.name}: $c"
        }
        val ex = r.excluded.sumOf { r.rows(it) }
        val order = if (currentSort() == ProductSort.POPULAR) getString(R.string.sort_popular_hint) else "名前順"
        return "該当 ${products} 農薬（適用 ${shown.size} 行。上位群の重複 ${hidden} 行は個別登録を優先して非表示）\n行数の内訳 $per\n除外した群登録 ${ex} 行・要確認 ${r.review.size} 件 ▶ タップで階層の確認\n$order" +
            DataDate.labelOf(Repo.meta(this)).let { if (it.isEmpty()) "" else "\n$it" }
    }

    private fun currentSort(): ProductSort = if (b.sortSpinner.selectedItemPosition <= 0) ProductSort.POPULAR else ProductSort.NAME

    private fun applyFilter() {
        val sort = currentSort()
        val list = Popularity.sort(Grouping.byProduct(lastRows, includeShadowed = b.showShadowed.isChecked), sort) { Repo.rankOf(this, it) }
        val shown = if (adapter.rac != null && adapter.traits != null) racFilter.filter(list, adapter.ings, adapter.rac!!, adapter.traits!!) else list
        adapter.submit(shown)
        b.summary.text = baseSummary + racFilter.summary().let { if (it.isEmpty()) "" else "\n$it" }
        b.empty.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openHierarchy() {
        val crop = currentCrop() ?: return
        startActivity(Intent(this, HierarchyActivity::class.java).putExtra("crop", crop))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean { menuInflater.inflate(R.menu.main, menu); return super.onCreateOptionsMenu(menu) }
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_hierarchy -> openHierarchy()
            R.id.menu_guide -> startActivity(Intent(this, GuideActivity::class.java))
            R.id.menu_data -> startActivity(Intent(this, DataActivity::class.java))
            R.id.menu_about -> startActivity(Intent(this, AboutActivity::class.java))
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }
}
