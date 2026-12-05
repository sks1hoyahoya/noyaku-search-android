package jp.noyaku.app.ui

import android.os.Bundle
import android.widget.TextView
import androidx.core.content.ContextCompat
import jp.noyaku.app.BuildConfig
import jp.noyaku.app.R
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityScrollBinding

class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityScrollBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.scroll)
        supportActionBar?.title = "このアプリについて"
        fun add(t: String, size: Float = 14f, color: Int = 0xFF212121.toInt(), bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); setPadding(0, 12, 0, 12); setTextIsSelectable(true)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            b.content.addView(this)
        }
        add("農薬検索 ${BuildConfig.VERSION_NAME}", 18f, bold = true)
        add(getString(R.string.disclaimer), 15f, ContextCompat.getColor(this, R.color.disclaimer_fg), bold = true).setBackgroundColor(ContextCompat.getColor(this, R.color.disclaimer_bg))
        add(getString(R.string.famic_attribution_title), 16f, bold = true)
        add(getString(R.string.famic_attribution), 14f)
        val info = add("")
        bg {
            val m = try { Repo.meta(this) } catch (e: Exception) { emptyMap() }
            ui {
                info.text = buildString {
                    append("■ 農薬登録データの出典\n")
                    append("独立行政法人 農林水産消費安全技術センター（FAMIC）\n「農薬登録情報ダウンロード（CSVファイル）」\n")
                    append(m["source_url"] ?: "https://www.acis.famic.go.jp/ddata/index2.htm").append("\n")
                    append(DataDate.labelOf(m).ifEmpty { "データの日付: 不明" }).append("\n")
                    append(m["source_label"] ?: "").append("\n")
                    append("取り込み: ").append(m["imported_at"] ?: "").append("\n")
                    append("農薬 ").append(m["product_count"] ?: "?").append(" 件・適用表 ").append(m["app_count"] ?: "?").append(" 行\n\n")
                    append("FAMIC のデータは登録内容の一覧であり、最新の登録変更・失効がすぐに反映されるとは限りません。最新の状態は FAMIC「農薬登録情報提供システム」や製品ラベルで確認してください。\n\n")
                    append("■ RACコードの出典\n")
                    append("クロップライフジャパン（旧 農薬工業会）「RACコード検索表（2025年6月版）」および「除草剤（HRAC）2026年2月版」\nhttps://www.croplifejapan.org/activity/mechanism.html\n")
                    append("有効成分名で対応付けています。表に無い成分（新しい成分・フェロモン剤・展着剤など）は「—」、RAC 分類の対象外の成分は「対象外」と表示します。\n\n")
                    append("■ 作物の階層（作物群）の扱い\n")
                    append("こまつなを選ぶと「こまつな」「非結球あぶらな科葉菜類」「あぶらな科野菜」「葉菜類」「野菜類」で登録された農薬を含めます。ただし作物名に「（こまつなを除く）」などの除外があるもの、除外リストにこまつなを含む群（非結球あぶらな科葉菜類など）があるものは除きます。")
                    append("同じ農薬・同じ病害虫に個別登録と群登録の両方がある場合は、個別登録を優先して表示します。「〜が加害する農作物等」のような汎用的な作物名は自動判定せず「要確認」に分けています（メニュー「階層の確認」）。\n\n")
                    append("■ 通信・権限\n")
                    append("このアプリはインターネットに接続しません（インターネット権限なし）。データの更新は、別途ダウンロードしたファイルを端末のファイル選択画面から取り込む方式です。")
                }
            }
        }
    }
}
