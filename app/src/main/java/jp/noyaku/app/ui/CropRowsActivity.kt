package jp.noyaku.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import jp.noyaku.app.R
import jp.noyaku.app.core.CropMatch
import jp.noyaku.app.core.CropNameParser
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityListBinding

/** ある作物名（FAMIC の表記そのまま）の登録一覧と、その作物名の判定理由（除外の確認用）。 */
class CropRowsActivity : BaseActivity() {
    private lateinit var b: ActivityListBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityListBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.list)
        val crop = intent.getStringExtra("crop") ?: "こまつな"
        val cropName = intent.getStringExtra("cropName") ?: return finish()
        supportActionBar?.title = cropName
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.VERTICAL))
        bg {
            val report = Repo.report(this, crop)
            val m = report.matchFor(cropName)
            val rows = Repo.rowsForCrop(this, cropName)
            ui {
                val terms = CropNameParser.parse(cropName)
                val ex = terms.items.flatMap { it.exclusions.map { e -> e.text } }
                b.header.text = buildString {
                    append("作物名: ").append(cropName).append("\n")
                    append("「").append(crop).append("」での判定: ").append(m?.kind?.label() ?: "-")
                    if (m != null) {
                        if (m.kind == CropMatch.Kind.MATCH) append("（").append(if (m.depth == 0) "個別登録" else "群登録・${m.node!!.name}").append("）")
                        else if (m.reason.isNotEmpty()) append("\n理由: ").append(m.reason)
                    }
                    if (ex.isNotEmpty()) append("\n除外リスト: ").append(ex.joinToString("、"))
                    if (m?.conditions?.isNotEmpty() == true) append("\n条件: ").append(m.conditions.joinToString("・"))
                    append("\n登録 ").append(rows.size).append(" 行（タップで詳細）")
                }
                b.header.setBackgroundColor(if (m?.kind == CropMatch.Kind.MATCH) 0xFFE8F5E9.toInt() else 0xFFFFEBEE.toInt())
                b.list.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun getItemCount() = rows.size
                    override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(
                        LayoutInflater.from(p.context).inflate(android.R.layout.simple_list_item_2, p, false)) {}
                    override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
                        val r = rows[i]
                        h.itemView.findViewById<TextView>(android.R.id.text1).text = "${r.name}（第${r.regNo}号・${r.use}）"
                        h.itemView.findViewById<TextView>(android.R.id.text2).text = "病害虫名: ${r.pest}"
                        h.itemView.setOnClickListener { DetailDialog.show(this@CropRowsActivity, r.id, m) }
                    }
                }
            }
        }
    }
}
