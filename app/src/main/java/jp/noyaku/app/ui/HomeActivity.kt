package jp.noyaku.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityHomeBinding

/** 最初の画面: 野菜から探す / 詳しく探す。データ更新はここから二次的に開く。 */
class HomeActivity : BaseActivity() {
    private lateinit var b: ActivityHomeBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.scroll, back = false, dataDateSubtitle = false)
        b.vegButton.setOnClickListener { startActivity(Intent(this, GuideActivity::class.java)) }
        b.detailButton.setOnClickListener { startActivity(Intent(this, MainActivity::class.java)) }
        b.dataButton.setOnClickListener { startActivity(Intent(this, DataActivity::class.java)) }
        b.aboutButton.setOnClickListener { startActivity(Intent(this, AboutActivity::class.java)) }
        showDataDate()
        DevTools.onHomeCreated(this)
    }

    override fun onRestart() {
        super.onRestart()
        // データ更新・初期データに戻したあと、日付を作り直す
        showDataDate()
    }

    /** タイトル直下に「FAMICデータ：2026年12月1日時点」（掲載日が不明なときは取込日）。 */
    private fun showDataDate() {
        bg {
            val label = try {
                Repo.ensureDb(this)
                DataDate.labelOf(Repo.meta(this))
            } catch (_: Exception) { "" }
            ui {
                if (label.isEmpty()) {
                    b.dataDate.visibility = View.GONE
                } else {
                    b.dataDate.text = label
                    b.dataDate.visibility = View.VISIBLE
                }
            }
        }
    }
}
