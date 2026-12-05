package jp.noyaku.app.core

import java.text.Normalizer

/** 文字列の正規化（FAMIC データの半角カナ・全角英数・カッコの違いを吸収）。 */
object TextNorm {
    /** 表示・保存用: NFKC（半角カナ→全角、全角カッコ・英数→半角、「､」→「、」）＋前後の空白除去。 */
    fun display(s: String?): String {
        if (s == null) return ""
        return Normalizer.normalize(s, Normalizer.Form.NFKC)
            .replace('\r', ' ').replace('\n', ' ').trim()
    }

    /**
     * 照合用キー: display() に加えて空白をすべて除去し、カタカナをひらがなに寄せ、
     * 区切り記号のゆれ（，・,）をそろえる。「コマツナ」「こまつな」「ｺﾏﾂﾅ」が同じキーになる。
     */
    fun key(s: String?): String {
        val d = display(s)
        val sb = StringBuilder(d.length)
        for (ch in d) {
            when {
                ch.isWhitespace() -> {}
                ch == ',' || ch == '，' || ch == '､' -> sb.append('、')
                ch in '\u30A1'..'\u30F6' -> sb.append(ch - 0x60)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
