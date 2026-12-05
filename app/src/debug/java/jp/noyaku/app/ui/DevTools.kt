package jp.noyaku.app.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import jp.noyaku.app.core.AppRow

/** デバッグビルド専用: adb からスクリーンショット／取り込み試験のために画面を直接開く。リリース版には入らない。 */
object DevTools {
    fun onHomeCreated(a: HomeActivity) {
        val i = a.intent
        when (i.getStringExtra("debug_open")) {
            "guide" -> a.startActivity(Intent(a, GuideActivity::class.java).putExtras(i))
            "data" -> a.startActivity(Intent(a, DataActivity::class.java).putExtras(i))
            "about" -> a.startActivity(Intent(a, AboutActivity::class.java))
            "allrows" -> a.startActivity(Intent(a, AllRowsActivity::class.java).putExtra("name", i.getStringExtra("name") ?: "モスピラン顆粒水溶剤").putExtra("crop", i.getStringExtra("crop") ?: "こまつな"))
            "sources" -> a.startActivity(Intent(a, SourcesActivity::class.java)
                .putExtra(SourcesActivity.EXTRA_NAME, i.getStringExtra("name") ?: "日曹フェニックス顆粒水和剤")
                .putExtra(SourcesActivity.EXTRA_USE, i.getStringExtra("use") ?: "殺虫剤")
                .putStringArrayListExtra(SourcesActivity.EXTRA_INGS, arrayListOf(i.getStringExtra("ingredient") ?: "フルベンジアミド")))
            "main", "search", "product", "detail", "hierarchy", "rows" ->
                a.startActivity(Intent(a, MainActivity::class.java).putExtras(i))
        }
    }

    fun onMainCreated(a: MainActivity, rows: () -> List<AppRow>) {
        val i = a.intent
        when (i.getStringExtra("debug_open")) {
            "hierarchy" -> a.startActivity(Intent(a, HierarchyActivity::class.java).putExtra("crop", "こまつな").putExtra("scrollTo", i.getStringExtra("scrollTo")))
            "rows" -> a.startActivity(Intent(a, CropRowsActivity::class.java).putExtra("crop", "こまつな").putExtra("cropName", i.getStringExtra("cropName")))
            "data" -> a.startActivity(Intent(a, DataActivity::class.java).putExtra("debug_import", i.getBooleanExtra("debug_import", false)))
            "about" -> a.startActivity(Intent(a, AboutActivity::class.java))
            "detail" -> BaseActivity.MAIN.postDelayed({
                val r = rows().firstOrNull { it.match.depth == i.getIntExtra("depth", 0) }
                if (r != null) DetailDialog.show(a, r.id, r.match)
            }, 8000)
            "product" -> BaseActivity.MAIN.postDelayed({
                val want = i.getStringExtra("name")
                val list = jp.noyaku.app.core.Grouping.byProduct(rows())
                val g = if (want != null) list.firstOrNull { it.name == want } else list.firstOrNull { it.pests.size >= i.getIntExtra("minPests", 3) }
                if (g != null) ProductDialog.show(a, g, i.getStringExtra("crop") ?: "こまつな")
            }, 20000)
            "guide" -> a.startActivity(Intent(a, GuideActivity::class.java).putExtras(i))
        }
    }

    fun onMainResults(a: MainActivity, rows: List<AppRow>, crop: String?) {
        val i = a.intent
        when (i.getStringExtra("debug_open")) {
            "product" -> {
                val want = i.getStringExtra("name")
                val list = jp.noyaku.app.core.Grouping.byProduct(rows)
                val g = if (want != null) list.firstOrNull { it.name == want } else list.firstOrNull { it.pests.size >= i.getIntExtra("minPests", 3) }
                if (g != null) ProductDialog.show(a, g, crop ?: "こまつな")
            }
            "allrows" -> a.startActivity(Intent(a, AllRowsActivity::class.java).putExtra("name", i.getStringExtra("name") ?: "モスピラン顆粒水溶剤").putExtra("crop", crop ?: "こまつな"))
        }
    }

    fun onHierarchyRendered(a: HierarchyActivity, content: ViewGroup, scroll: ScrollView) {
        val key = a.intent.getStringExtra("scrollTo") ?: return
        content.post {
            for (k in 0 until content.childCount) {
                val v = content.getChildAt(k)
                if (v is TextView && v.text.contains(key)) { scroll.scrollTo(0, v.top); break }
            }
        }
    }

    /** debug_open=guide のとき、extras（category / crop / kind / pest）の段まで進める */
    fun onGuideCreated(a: GuideActivity) {
        val i = a.intent
        if (i.getStringExtra("debug_open") != "guide") return
        a.jump(i.getStringExtra("category"), i.getStringExtra("crop"), i.getStringExtra("kind"), i.getStringExtra("pest"))
    }

    fun onDataCreated(a: DataActivity, run: (List<Uri>, String) -> Unit) {
        if (!a.intent.getBooleanExtra("debug_import", false)) return
        val files = a.getExternalFilesDir(null)?.listFiles { f -> f.name.endsWith(".zip") }?.sortedBy { it.name }.orEmpty()
        run(files.map { Uri.fromFile(it) }, "取り込み中…（デバッグ）")
    }
}
