#!/usr/bin/env python3
"""作物階層マッピング表 (app/src/main/assets/crop_hierarchy.csv) を生成する。

生成済みの crop_hierarchy.csv はリポジトリに同梱している。下の元データ（作物名表）はリポジトリに含めていないので、
作り直すときだけ手元に置く（無ければ同梱の crop_hierarchy.csv をそのまま使う）。

元データ:
  data-src/maff/jppn_appli.html … 日本植物防疫協会「農薬登録における適用作物名について（2024年4月1日 最終改正）」
      https://web1.jppn.ne.jp/docs_cgi/touroku/search/appli/appli.html
      （農林水産省通知「農薬の適用病害虫の範囲及び使用方法に係る適用農作物等の名称について」
        平成31年3月29日付け30消安第6281号 の表1・表2。作物分類は農林水産省「作物分類」
        https://www.maff.go.jp/j/nouyaku/n_sasshin/group/sakumotu_bunrui.html と同じ）
  data-src/maff/jppn_table1.tsv … 上の表1を TSV にしたもの（大作物群・中作物群・小作物群・作物名・別名・備考）

規則:
  * 表1の「野菜類」の行をすべて取り込む。作物の親 = 小作物群（無ければ中作物群、それも無ければ野菜類）。
    小作物群の親 = 中作物群、中作物群の親 = 野菜類。
  * 別名欄（「作物名に含まれる別名、地方名、品種名等」）は、その作物名に含まれる名前として別名にする
    （カッコ付き・他の作物名と衝突するものは使わない）。
  * 旧来の登録に残る「科」単位などの群（あぶらな科野菜、うり科野菜、なす科野菜、豆類、とうがらし類 …）は
    LEGACY に手で定義する（根拠をメモ欄に書く）。含むかどうか確かでない作物は親にしない
    （→ その群名の登録は検索結果に出ず、作物名に検索作物名が現れる場合は「要確認」になる）。
  * SELECT は検索画面に出す作物と、画面上の分類（果菜類/葉茎菜類/根菜類/豆類）。
"""
import csv, io, os, re, sys, unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'data-src/maff/jppn_table1.tsv')
OUT = os.path.join(ROOT, 'app/src/main/assets/crop_hierarchy.csv')

def norm(s):
    s = unicodedata.normalize('NFKC', s or '').replace('※', '').strip()
    return re.sub(r'\s+', '', s)

def key(s):
    s = norm(s)
    return ''.join(chr(ord(c) - 0x60) if 'ァ' <= c <= 'ヶ' else c for c in s)

# 画面の分類（UI 上の分け方。FAMIC の作物群ではない。いちご・すいか・メロンは画面では果菜類に置く）
SELECT = [
    ('果菜類', ['トマト', 'ミニトマト', 'なす', 'ピーマン', 'ししとう', 'きゅうり', 'かぼちゃ', 'ズッキーニ', 'すいか', 'メロン', 'いちご', 'オクラ',
            'にがうり', 'とうがらし']),
    ('葉茎菜類', ['こまつな', 'キャベツ', 'はくさい', 'ブロッコリー', 'ほうれんそう', 'レタス', 'しゅんぎく', 'チンゲンサイ', 'ねぎ', 'たまねぎ', 'にら', 'アスパラガス',
              # v0.5.3 で追加
              '非結球あぶらな科葉菜類', 'みずな', 'なばな類', 'ルッコラ', 'ケール', 'タアサイ', '非結球はくさい',
              '非結球レタス', 'カリフラワー', 'メキャベツ', 'セルリー', 'パセリ', 'みつば', 'しそ', 'モロヘイヤ', 'ふき', 'うど', 'わけぎ', 'あさつき']),
    ('根菜類', ['だいこん', 'かぶ', 'にんじん', 'ごぼう', 'ばれいしょ', 'かんしょ', 'さといも', 'やまのいも', 'しょうが', 'にんにく',
            'はつかだいこん', 'らっきょう', 'こんにゃく', 'れんこん']),
    ('豆類', ['えだまめ', 'さやいんげん', 'さやえんどう', '実えんどう', '未成熟そらまめ', 'だいず', 'あずき', 'いんげんまめ', 'らっかせい', 'そらまめ']),
]

# 旧来の群・補助の群: 名前 -> (親, 別名, メモ)
LEGACY = {
    'あぶらな科野菜': (['野菜類'], ['アブラナ科野菜', 'あぶらな科野菜類'], '旧来の「科」単位の群（あぶらな科の野菜）'),
    'うり科野菜': (['野菜類'], ['うり科野菜類'], '旧来の「科」単位の群（うり科の野菜＝うり類）'),
    'なす科野菜': (['野菜類'], [], '旧来の「科」単位の群。なす科果菜類を含む（ばれいしょは含むか確かでないので親にしない）'),
    '豆類': (['野菜類'], [], '豆類(種実)と豆類(未成熟)をまとめた群'),
    'うり類(漬物用)': (['うり類'], [], '漬物用のうり類（漬物用メロン・しろうり等。生食用のメロン・すいか・きゅうりは含まない）'),
    'とうがらし類': (['なす科果菜類'], [], '旧来の群。ピーマンは含まない（ピーマンは別に登録され、現行は「ピーマン及びとうがらし類」）'),
    '水田作物': ([], [], '別の群'),
    '飼料作物': ([], [], '別の群'),
}
# 旧来の群に入れる作物（親の追加）: 作物/群 -> 追加する親
EXTRA_PARENTS = {
    '非結球あぶらな科葉菜類': ['あぶらな科野菜'],
    '結球あぶらな科葉菜類': ['あぶらな科野菜'],
    'あぶらな科野菜(花蕾及び茎)': ['あぶらな科野菜'],
    'だいこん': ['あぶらな科野菜'],
    'はつかだいこん': ['あぶらな科野菜'],
    'かぶ': ['あぶらな科野菜'],
    'うり類': ['うり科野菜'],
    'なす科果菜類': ['なす科野菜'],
    '豆類(種実)': ['豆類'],
    '豆類(未成熟)': ['豆類'],
    'ししとう': ['とうがらし類'],
    'とうがらし': ['とうがらし類'],
    '甘長とうがらし': ['とうがらし類'],
}
EXTRA_ALIASES = {'こまつな': ['小松菜'], '非結球あぶらな科葉菜類': ['非結球アブラナ科葉菜類']}

def main():
    # 元の作物名表（data-src/maff/）はリポジトリに含めていない。無ければ、同梱済みの crop_hierarchy.csv をそのまま使う。
    if not os.path.exists(SRC):
        if os.path.exists(OUT):
            print('hierarchy: 元の作物名表（data-src/maff/）が無いため、同梱済みの crop_hierarchy.csv をそのまま使います')
            return
        sys.exit('hierarchy: 元の作物名表（data-src/maff/）も crop_hierarchy.csv もありません')
    rows = list(csv.reader(open(SRC, encoding='utf-8'), delimiter='\t'))
    nodes = {}   # name -> dict(parents=[], aliases=[], note)
    order = []
    def add(name, parents, note, aliases=(), front=False):
        name = norm(name)
        if name not in nodes:
            nodes[name] = dict(parents=[], aliases=[], note=note); order.append(name)
        n = nodes[name]
        for p in parents:
            p = norm(p)
            if p and p != name and p not in n['parents']:
                if front: n['parents'].insert(0, p)
                else: n['parents'].append(p)
        for a in aliases:
            if a not in n['aliases']: n['aliases'].append(a)
    add('野菜類', [], '大作物群（最上位）')
    for r in rows[1:]:
        if len(r) < 4 or norm(r[0]) != '野菜類': continue
        mid, small, crop = norm(r[1]), norm(r[2]), norm(r[3])
        if not crop or '。' in crop or len(crop) > 20: continue  # 「作物群内の作物間での交配種は…」の注記行
        mid = '' if mid in ('－', '-', '') else mid
        small = '' if small in ('－', '-', '') else small
        if mid: add(mid, ['野菜類'], '中作物群（農林水産省 作物分類）')
        if small: add(small, [mid or '野菜類'], '小作物群（農林水産省 作物分類）')
        al = []
        for a in re.split('[、,]', r[4] if len(r) > 4 else ''):
            a = norm(a)
            if a and '(' not in a and ')' not in a and a != crop: al.append(a)
        add(crop, [small or mid or '野菜類'], '作物（農林水産省 作物分類: ' + ' > '.join(x for x in ['野菜類', mid, small] if x) + '）', al)
    for name, (parents, aliases, note) in LEGACY.items():
        add(name, parents, note, aliases)
    for name, ps in EXTRA_PARENTS.items():
        assert norm(name) in nodes, name
        add(name, ps, '', front=True)
    for name, al in EXTRA_ALIASES.items(): add(name, [], '', al)
    # 葉菜類 は既存（仕様書の階層）でも使う名前。表1の中作物群として既に入っている
    assert '葉菜類' in nodes and '非結球あぶらな科葉菜類' in nodes
    # 別名の衝突を除く（他の作物名・他の別名と同じキーになるもの）
    owner = {}
    for n in order: owner.setdefault(key(n), n)
    for n in order:
        keep = []
        for a in nodes[n]['aliases']:
            k = key(a)
            if k in owner and owner[k] != n: continue
            owner[k] = n; keep.append(a)
        nodes[n]['aliases'] = keep
    sel = {}
    for cat, names in SELECT:
        for c in names:
            assert c in nodes, c
            sel[c] = cat
    out = io.StringIO()
    out.write('# 作物階層マッピング表（農薬検索アプリ） tools/build_hierarchy.py で生成\n')
    out.write('# 出典: 農林水産省「農薬の適用病害虫の範囲及び使用方法に係る適用農作物等の名称について」(30消安第6281号) 表1（日本植物防疫協会 掲載版 2024年4月1日最終改正）\n')
    out.write('#       https://web1.jppn.ne.jp/docs_cgi/touroku/search/appli/appli.html ／ https://www.maff.go.jp/j/nouyaku/n_sasshin/group/sakumotu_bunrui.html\n')
    out.write('# 列: 作物名,親(;区切り・複数可),別名(;区切り),選択可(1=検索画面の作物リストに出す),メモ,画面の分類\n')
    out.write('# ・作物名・別名は全角/半角カッコ、半角カナ、空白、ひらがな/カタカナの違いを吸収して照合します。\n')
    out.write('# ・「親」をたどった先の群名で登録された農薬も、その作物の検索結果に含めます（群名の除外リストに当たる場合は除外）。\n')
    w = csv.writer(out, lineterminator='\n')
    w.writerow(['作物名', '親', '別名', '選択可', 'メモ', '画面の分類'])
    first = [c for _, names in SELECT for c in names]
    for n in first + [x for x in order if x not in sel]:
        d = nodes[n]
        w.writerow([n, ';'.join(d['parents']), ';'.join(d['aliases']), '1' if n in sel else '0', d['note'], sel.get(n, '')])
    open(OUT, 'w', encoding='utf-8').write(out.getvalue())
    print(OUT, len(order), 'nodes,', len(sel), 'selectable')

main()
