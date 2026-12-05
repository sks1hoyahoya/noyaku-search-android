package jp.noyaku.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import jp.noyaku.app.R
import jp.noyaku.app.core.ProductTraits
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityScrollBinding

/** 製品の「どんな薬か」の出典一覧。通信しないので URL は選択してコピーできるテキストだけ。 */
class SourcesActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityScrollBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.scroll)
        supportActionBar?.title = getString(R.string.sources_title)
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val use = intent.getStringExtra(EXTRA_USE).orEmpty()
        val ings = intent.getStringArrayListExtra(EXTRA_INGS).orEmpty()
        if (name.isEmpty()) { finish(); return }
        bg {
            val summary = Repo.traits(this).summarize(ings, use)
            ui { render(b.content, name, ings, summary) }
        }
    }

    private fun render(box: LinearLayout, name: String, ings: List<String>, s: ProductTraits) {
        fun tv(text: CharSequence, size: Float, color: Int, padBottom: Int = 8, selectable: Boolean = false, bold: Boolean = false) =
            TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(color)
                setPadding(8, 4, 8, padBottom)
                setTextIsSelectable(selectable)
                if (bold) setTypeface(typeface, Typeface.BOLD)
            }
        val muted = ContextCompat.getColor(this, R.color.muted)
        val body = 0xFF212121.toInt()
        box.addView(tv(
            "「$name」の「どんな薬か」の出典です。URL は長押しで選択してコピーできます。このアプリは通信しないので、ブラウザは開きません。",
            13f, muted, 16
        ))
        if (s.traits.isEmpty()) {
            box.addView(tv("この製品の成分については、出典に記載がありませんでした。", 14f, body))
            return
        }
        for (t in s.traits) {
            box.addView(tv("${t.name}（${t.kind}・根拠: ${t.basis}）", 15f, body, 4, bold = true))
            val refs = t.sourceRefs
            if (refs.isEmpty()) {
                box.addView(tv("出典の記載なし", 14f, muted, 16))
                continue
            }
            for (r in refs) {
                if (r.title.isNotEmpty()) box.addView(tv(r.title, 14f, body, 2, selectable = true))
                if (r.url.isNotEmpty()) box.addView(tv(r.url, 13f, muted, 12, selectable = true))
            }
            box.addView(android.view.View(this).apply {
                setBackgroundColor(0xFFE0E0E0.toInt())
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { bottomMargin = 16; topMargin = 4 }
            })
        }
        if (ings.isEmpty()) return
    }

    companion object {
        const val EXTRA_NAME = "name"
        const val EXTRA_USE = "use"
        const val EXTRA_INGS = "ingredients"

        fun open(a: Activity, name: String, ingredients: List<String>, use: String) {
            a.startActivity(Intent(a, SourcesActivity::class.java)
                .putExtra(EXTRA_NAME, name)
                .putExtra(EXTRA_USE, use)
                .putStringArrayListExtra(EXTRA_INGS, ArrayList(ingredients)))
        }
    }
}
