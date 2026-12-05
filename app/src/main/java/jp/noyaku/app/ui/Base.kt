package jp.noyaku.app.ui

import android.content.res.ColorStateList
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.MaterialToolbar
import jp.noyaku.app.R
import jp.noyaku.app.core.CropMatch
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.data.Repo
import java.util.concurrent.Executors

/** 共通: edge-to-edge（システムバー・キーボードに重ならないよう余白を付ける）とバックグラウンド処理。 */
abstract class BaseActivity : AppCompatActivity() {

    private var showHomeAction = false

    /** 「野菜から探す」の画面では true: ツールバーに「詳しく探す」を出す。 */
    protected open val offersDetailSearch: Boolean = false
    /** 「詳しく探す」へ引き継ぐ作物名（選んでいなければ null）。 */
    protected open fun detailSearchCrop(): String? = null

    protected fun openDetailSearch(crop: String?) = startDetailSearch(this, crop)

    protected fun goHome() {
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (offersDetailSearch) {
            val s = menu.add(0, MENU_DETAIL, 0, R.string.detail_search)
            s.setIcon(R.drawable.ic_search)
            s.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS or MenuItem.SHOW_AS_ACTION_WITH_TEXT)
        }
        if (showHomeAction) {
            val item = menu.add(0, MENU_HOME, 0, R.string.back_to_top)
            item.setIcon(R.drawable.ic_home)
            item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS or MenuItem.SHOW_AS_ACTION_WITH_TEXT)
        }
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == MENU_HOME) { goHome(); return true }
        if (item.itemId == MENU_DETAIL) { openDetailSearch(detailSearchCrop()); return true }
        return super.onOptionsItemSelected(item)
    }

    protected fun setupEdgeToEdge(toolbar: MaterialToolbar, root: View, bottomPadded: View? = null, back: Boolean = true, dataDateSubtitle: Boolean = true) {
        showHomeAction = back

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setSupportActionBar(toolbar)
        if (back) {
            supportActionBar?.setDisplayHomeAsUpEnabled(true)
            toolbar.setNavigationOnClickListener { finish() }
        }
        if (dataDateSubtitle) applyDataDate(toolbar)
        val tTop = toolbar.paddingTop
        val bottomView = bottomPadded ?: root
        val bBottom = bottomView.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            toolbar.updatePadding(top = tTop + bars.top)
            root.updatePadding(left = bars.left, right = bars.right)
            bottomView.updatePadding(bottom = bBottom + maxOf(bars.bottom, ime.bottom))
            insets
        }
    }

    /** ツールバーに「FAMICデータ：2026年12月1日時点」（または取込日）を出す。 */
    protected fun applyDataDate(toolbar: MaterialToolbar) {
        bg {
            val label = try {
                Repo.ensureDb(this)
                DataDate.shortLabelOf(Repo.meta(this))
            } catch (_: Exception) { "" }
            ui { if (label.isNotEmpty()) toolbar.subtitle = label }
        }
    }

    protected fun bg(work: () -> Unit) = EXEC.execute(work)
    protected fun ui(work: () -> Unit) { MAIN.post { if (!isFinishing && !isDestroyed) work() } }

    companion object {
        const val MENU_HOME = 0x4e01
        const val MENU_DETAIL = 0x4e02

        /** 「詳しく探す」(MainActivity) を開く。作物が分かっていれば引き継ぐ。 */
        fun startDetailSearch(a: android.app.Activity, crop: String?) {
            val i = Intent(a, MainActivity::class.java)
            if (!crop.isNullOrBlank()) i.putExtra("crop", crop)
            a.startActivity(i)
        }
        val EXEC = Executors.newSingleThreadExecutor()
        val MAIN = Handler(Looper.getMainLooper())
    }
}

object Badges {
    fun levelColor(v: View, depth: Int): Int = ContextCompat.getColor(v.context, when (depth) {
        0 -> R.color.lv0; 1 -> R.color.lv1; 2 -> R.color.lv2; else -> R.color.lv3
    })

    fun bind(tv: TextView, m: CropMatch) {
        val (text, color) = when (m.kind) {
            CropMatch.Kind.MATCH -> (if (m.depth == 0) "個別" else "群${m.depth}") to levelColor(tv, m.depth)
            CropMatch.Kind.EXCLUDED -> "除外" to ContextCompat.getColor(tv.context, R.color.excluded)
            CropMatch.Kind.REVIEW -> "要確認" to ContextCompat.getColor(tv.context, R.color.review)
            else -> "対象外" to ContextCompat.getColor(tv.context, R.color.muted)
        }
        tv.text = text
        ViewCompat.setBackgroundTintList(tv, ColorStateList.valueOf(color))
    }
}
