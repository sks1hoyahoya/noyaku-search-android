package jp.noyaku.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityListBinding

/** ある農薬（商品名）の、作物を問わない全登録行。 */
class AllRowsActivity : BaseActivity() {
    override val offersDetailSearch get() = intent.getBooleanExtra("fromGuide", false)
    override fun detailSearchCrop(): String? = intent.getStringExtra("crop")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityListBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.list)
        val name = intent.getStringExtra("name") ?: return finish()
        val crop = intent.getStringExtra("crop")
        supportActionBar?.title = getString(jp.noyaku.app.R.string.show_all_title)
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.VERTICAL))
        bg {
            val rows = Repo.rowsForProductName(this, name)
            ui {
                b.header.text = "「$name」の登録 ${rows.size} 行（作物を限定しない全登録）。" +
                    (if (crop.isNullOrBlank()) "" else "いま選んでいる作物は「$crop」。") +
                    "\n行をタップすると全項目を表示します。"
                b.list.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun getItemCount() = rows.size
                    override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(
                        LayoutInflater.from(p.context).inflate(android.R.layout.simple_list_item_2, p, false)
                    ) {}
                    override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
                        val r = rows[i]
                        val highlight = crop != null && r.crop.contains(crop)
                        h.itemView.findViewById<TextView>(android.R.id.text1).text = "${r.crop} ／ ${r.pest.ifBlank { "（病害虫名なし）" }}"
                        val u = Repo.Usage(r.dilution, r.timing, r.times, r.method).line().ifBlank { r.use }
                        h.itemView.findViewById<TextView>(android.R.id.text2).text = "第${r.regNo}号・${r.use}" + if (u.isBlank()) "" else "\n$u"
                        if (highlight) h.itemView.setBackgroundColor(0x142E7D32)
                        h.itemView.setOnClickListener { DetailDialog.show(this@AllRowsActivity, r.id, null) }
                    }
                }
            }
        }
    }
}
