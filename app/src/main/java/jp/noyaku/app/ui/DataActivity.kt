package jp.noyaku.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import jp.noyaku.app.R
import jp.noyaku.app.core.CropHierarchy
import jp.noyaku.app.core.DataDate
import jp.noyaku.app.core.RacTable
import jp.noyaku.app.core.TraitTable
import jp.noyaku.app.data.FamicImporter
import jp.noyaku.app.data.Repo
import jp.noyaku.app.databinding.ActivityScrollBinding

/** データ更新: FAMIC CSV/ZIP の再取り込み、作物階層 CSV・RAC 表 CSV の取り込み/書き出し、初期データに戻す。 */
class DataActivity : BaseActivity() {
    private lateinit var b: ActivityScrollBinding
    private lateinit var info: TextView
    private lateinit var status: TextView
    private val buttons = ArrayList<View>()

    private val REQ_FAMIC = 1
    private val REQ_HIER = 2
    private val REQ_RAC = 3
    private val REQ_EXPORT_HIER = 4
    private val REQ_TRAITS = 5

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityScrollBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupEdgeToEdge(b.toolbar, b.root, b.scroll)
        supportActionBar?.title = "データ更新"
        info = label("", 13f)
        status = label("", 14f).apply { setTextColor(ContextCompat.getColor(this@DataActivity, R.color.primary_dark)) }

        section("農薬登録データ（FAMIC）")
        label(getString(R.string.famic_attribution_title), 15f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) }
        label(getString(R.string.famic_attribution), 14f)
        label("FAMIC の「農薬登録情報ダウンロード（CSVファイル）」ページ（https://www.acis.famic.go.jp/ddata/index2.htm）から、パソコンやスマホのブラウザで 3 つの ZIP（登録基本部・登録適用部一・登録適用部二）をダウンロードし、下のボタンで 3 つまとめて選んでください。ZIP のままでも、展開した CSV でも取り込めます。\n取り込みが最後まで成功したときだけ新しいデータに切り替わります（失敗したら今のデータのまま）。このアプリ自体は通信しません。", 12f)
        button("FAMIC の CSV / ZIP を取り込む") { pick(REQ_FAMIC, multiple = true) }

        section("作物階層表（CSV）")
        label("どの作物がどの作物群に含まれるか（例: こまつな → 非結球あぶらな科葉菜類 → あぶらな科野菜・葉菜類 → 野菜類）と、表記ゆれ（別名）の表です。書き出して編集し、取り込み直せます。列: 作物名,親(;区切り),別名(;区切り),選択可(1/0),メモ（UTF-8）。", 12f)
        button("作物階層CSVを取り込む") { pick(REQ_HIER) }
        button("作物階層CSVを書き出す") {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv")
                .putExtra(Intent.EXTRA_TITLE, "crop_hierarchy.csv"), REQ_EXPORT_HIER)
        }

        section("RACコード表（CSV）")
        label("有効成分名 → RACコード の表です（同梱: クロップライフジャパン「RACコード検索表」2025年6月版＋除草剤HRAC 2026年2月版から作成）。列: 有効成分,RACコード（UTF-8）。", 12f)
        button("RACコード表CSVを取り込む") { pick(REQ_RAC) }

        section("どんな薬か表（CSV）")
        label("有効成分ごとの「予/治・どんな薬か」（参考）の表です。出典付きで同梱しています。列: 有効成分,種別(殺菌/殺虫),予防,治療,浸透移行,タグ,特徴,根拠,出典（UTF-8）。", 12f)
        button("どんな薬か表CSVを取り込む") { pick(REQ_TRAITS) }

        section("元に戻す")
        button("すべて初期データ（アプリ同梱）に戻す") {
            AlertDialog.Builder(this).setMessage("農薬データ・作物階層表・RACコード表・どんな薬か表をアプリ同梱のものに戻します。よろしいですか？")
                .setPositiveButton("戻す") { _, _ -> work("初期データに戻しています…") { Repo.resetDb(this); Repo.resetConfig(this, Repo.HIERARCHY); Repo.resetConfig(this, Repo.RAC); Repo.resetConfig(this, Repo.TRAITS); "初期データに戻しました" } }
                .setNegativeButton("キャンセル", null).show()
        }
        b.content.addView(View(this).apply { minimumHeight = (24 * resources.displayMetrics.density).toInt() })
        refreshInfo()
        DevTools.onDataCreated(this) { files, label -> runImport(files, label) }
    }

    internal fun runImport(uris: List<Uri>, start: String) = work(start) {
        val r = FamicImporter(this) { p -> ui { status.text = p } }.run(uris)
        Repo.invalidate()
        val dateLine = DataDate.labelOf(Repo.meta(this)).ifEmpty { "取込日：（ファイル名からFAMICの掲載日を判別できませんでした。公式のZIP名（例: R0812010.zip）のまま取り込むと掲載日が表示されます）" }
        "取り込みました\n農薬 ${r.products} 件、適用表 ${r.apps} 行\n$dateLine"
    }

    private fun section(t: String) = label(t, 16f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(0, 36, 0, 6) }
    private fun label(t: String, size: Float) = TextView(this).apply { text = t; textSize = size; setTextColor(0xFF212121.toInt()); b.content.addView(this) }
    private fun button(t: String, f: () -> Unit) = MaterialButton(this).apply {
        text = t; setOnClickListener { f() }
        b.content.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        buttons.add(this)
    }

    private fun refreshInfo() {
        bg {
            val text = try {
                val m = Repo.meta(this)
                val h = Repo.hierarchy(this)
                val rac = Repo.rac(this)
                val traits = Repo.traits(this)
                buildString {
                    append("現在のデータ\n")
                    append("・出典: ").append(m["source_label"]).append("\n　").append(m["source_url"]).append("\n")
                    append("・").append(DataDate.labelOf(m).ifEmpty { "データの日付: 不明" }).append("\n")
                    append("・取り込み: ").append(m["imported_at"]).append(if (m["imported_by"] == "bundled") "（アプリ同梱）" else "（端末で取り込み）").append("\n")
                    append("・農薬 ").append(m["product_count"]).append(" 件、適用表 ").append(m["app_count"]).append(" 行\n")
                    append("・ファイル: ").append(m["files"]?.replace("; ", "\n　")).append("\n")
                    append("・作物階層表: ").append(h.nodes.size).append(" 行").append(if (Repo.isCustom(this@DataActivity, Repo.HIERARCHY)) "（取り込んだもの）" else "（同梱）").append("\n")
                    append("・RACコード表: ").append(rac.size).append(" 成分").append(if (Repo.isCustom(this@DataActivity, Repo.RAC)) "（取り込んだもの）" else "（同梱）").append("\n")
                    append("・どんな薬か表: ").append(traits.size).append(" 成分").append(if (Repo.isCustom(this@DataActivity, Repo.TRAITS)) "（取り込んだもの）" else "（同梱）")
                }
            } catch (e: Exception) { "データを読み込めません: ${e.message}" }
            ui { info.text = text }
        }
    }

    private fun pick(req: Int, multiple: Boolean = false) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        if (multiple) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, req)
    }

    private fun work(start: String, f: () -> String) {
        status.text = start
        buttons.forEach { it.isEnabled = false }
        bg {
            val msg = try { f() } catch (e: FamicImporter.ImportException) { "取り込めませんでした（今のデータのままです）\n${e.message}" }
            catch (e: Exception) { "エラー（今のデータのままです）\n${e.message ?: e.javaClass.simpleName}" }
            ui {
                status.text = msg
                buttons.forEach { it.isEnabled = true }
                refreshInfo()
                AlertDialog.Builder(this).setMessage(msg).setPositiveButton("OK", null).show()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        data.clipData?.let { c -> for (i in 0 until c.itemCount) uris.add(c.getItemAt(i).uri) }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        if (uris.isEmpty()) return
        when (requestCode) {
            REQ_FAMIC -> runImport(uris, "取り込み中…（数十秒かかることがあります）")
            REQ_HIER -> work("作物階層CSVを確認中…") {
                val bytes = contentResolver.openInputStream(uris[0])!!.use { it.readBytes() }
                val h = CropHierarchy.parse(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").reader())
                require(h.selectableCrops.isNotEmpty()) { "選択可=1 の作物がありません" }
                Repo.saveConfig(this, Repo.HIERARCHY, bytes)
                "作物階層表を取り込みました（${h.nodes.size} 行、選べる作物: ${h.selectableCrops.joinToString("・") { it.name }}）"
            }
            REQ_RAC -> work("RACコード表を確認中…") {
                val bytes = contentResolver.openInputStream(uris[0])!!.use { it.readBytes() }
                val t = RacTable.parse(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").reader())
                Repo.saveConfig(this, Repo.RAC, bytes)
                "RACコード表を取り込みました（${t.size} 成分）"
            }
            REQ_TRAITS -> work("どんな薬か表を確認中…") {
                val bytes = contentResolver.openInputStream(uris[0])!!.use { it.readBytes() }
                val t = TraitTable.parse(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").reader())
                Repo.saveConfig(this, Repo.TRAITS, bytes)
                "どんな薬か表を取り込みました（${t.size} 成分）"
            }
            REQ_EXPORT_HIER -> work("書き出し中…") {
                val f = Repo.configFile(this, Repo.HIERARCHY)
                val bytes = if (f.exists()) f.readBytes() else assets.open(Repo.HIERARCHY).use { it.readBytes() }
                contentResolver.openOutputStream(uris[0], "wt")!!.use { it.write(bytes) }
                "作物階層CSVを書き出しました"
            }
        }
    }
}
