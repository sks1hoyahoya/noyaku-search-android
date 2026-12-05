package jp.noyaku.app.ui

import android.app.Activity
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import jp.noyaku.app.core.ProductGroup
import jp.noyaku.app.core.RacFilter
import jp.noyaku.app.core.RacTable
import jp.noyaku.app.core.TraitTable
import jp.noyaku.app.data.Repo

/**
 * 結果一覧の RAC 絞り込み（野菜から探す・詳しく探す共通）。
 * 選択は並び替え・「非表示の行も表示」の切り替えでは残り、新しい検索結果（条件・作物・病害虫の変更）で解除する。
 */
class RacFilterController(private val a: Activity, private val button: MaterialButton, private val onChange: () -> Unit) {
    var selected: Set<String> = emptySet()
        private set
    var exclude = false
        private set

    private var options: List<RacFilter.Option> = emptyList()
    private var total = 0
    var shown = 0
        private set

    init { button.setOnClickListener { showDialog() } }

    /** 新しい結果一覧にするとき（作物・病害虫・検索条件が変わったとき）。 */
    fun reset() { selected = emptySet(); exclude = false }

    val active get() = selected.isNotEmpty()

    /** 一覧に出る農薬が持つ RAC コードのキー集合。 */
    private fun keysOf(g: ProductGroup, ings: Map<Int, List<Repo.Ingredient>>, rac: RacTable, traits: TraitTable): Set<String> {
        val list = g.regNos.firstNotNullOfOrNull { ings[it] }.orEmpty()
        return RacFilter.keys(list.map { it.name }, g.use, rac) { n -> traits.get(n)?.kind }
    }

    /** 並べ替え済みの一覧を絞り込んで返す。選択肢はこの一覧（絞り込む前）から作る。 */
    fun filter(groups: List<ProductGroup>, ings: Map<Int, List<Repo.Ingredient>>, rac: RacTable, traits: TraitTable): List<ProductGroup> {
        val keySets = groups.map { keysOf(it, ings, rac, traits) }
        options = RacFilter.options(keySets)
        // 結果が変わって無くなったコードの選択は外す
        val valid = options.map { it.key }.toSet()
        if (selected.any { it !in valid }) selected = selected.filter { it in valid }.toSet()
        total = groups.size
        val out = RacFilter.apply(groups, keySets, selected, exclude)
        shown = out.size
        updateButton()
        return out
    }

    private fun updateButton() {
        button.isEnabled = options.isNotEmpty() || active
        button.text = if (!active) "RAC絞り込み" else "RAC: " + RacFilter.describe(selected, exclude)
    }

    /** 絞り込み中の説明（件数つき）。絞っていなければ空。 */
    fun summary(): String = if (!active) "" else "RAC 絞り込み中（${RacFilter.describe(selected, exclude)}）: ${total} 剤中 ${shown} 剤"

    private fun showDialog() {
        if (options.isEmpty()) return
        val dp = a.resources.displayMetrics.density
        val sel = selected.toMutableSet()
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), 0) }
        box.addView(TextView(a).apply {
            text = "一覧に出ている農薬の RAC コード（殺菌=FRAC・殺虫=IRAC・除草=HRAC）。複数選べます。混合剤は成分のどれかが当たれば対象です。"
            textSize = 12f; setTextColor(0xFF616161.toInt()); setPadding(0, 0, 0, (6 * dp).toInt())
        })
        val rg = RadioGroup(a).apply { orientation = RadioGroup.HORIZONTAL }
        val rIn = RadioButton(a).apply { text = "選んだコードのみ"; id = 1001; textSize = 14f }
        val rEx = RadioButton(a).apply { text = "選んだコードを除く"; id = 1002; textSize = 14f }
        rg.addView(rIn); rg.addView(rEx)
        rg.check(if (exclude) 1002 else 1001)
        box.addView(rg)
        val lv = ListView(a).apply {
            choiceMode = AbsListView.CHOICE_MODE_MULTIPLE
            adapter = ArrayAdapter(a, android.R.layout.simple_list_item_multiple_choice, options.map { "${it.label}（${it.count}剤）" })
            options.forEachIndexed { i, o -> setItemChecked(i, o.key in sel) }
            setOnItemClickListener { _, _, i, _ -> if (isItemChecked(i)) sel.add(options[i].key) else sel.remove(options[i].key) }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (a.resources.displayMetrics.heightPixels * 0.5).toInt())
        }
        box.addView(lv)
        AlertDialog.Builder(a)
            .setTitle("RACコードで絞り込み")
            .setView(box)
            .setPositiveButton("適用") { _, _ ->
                selected = sel.toSet(); exclude = rg.checkedRadioButtonId == 1002
                onChange()
            }
            .setNeutralButton("解除") { _, _ -> reset(); onChange() }
            .setNegativeButton("キャンセル", null)
            .show()
    }
}
