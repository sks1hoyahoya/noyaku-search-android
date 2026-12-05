#!/usr/bin/env python3
"""有効成分ごとの「どんな薬か」表 app/src/main/assets/ingredient_traits.csv を作る。

入力:
  data-src/traits/sources.csv                 出典(ID→名称・URL)
  data-src/traits/group_traits.csv            系統(FRAC/IRACコード)単位の特徴
  data-src/traits/ingredient_traits_manual.csv 成分単位の上書き
  app/src/main/assets/noyaku.db / rac_codes.csv  成分一覧と RAC コード
出力:
  app/src/main/assets/ingredient_traits.csv  (列: 有効成分,種別,予防,治療,浸透移行,タグ,特徴,根拠,出典)
  docs/traits.md                              カバー率レポート

ルール: 成分単位の記載があればそれ(根拠=成分)。無ければ RAC コードで系統の行を引く(根拠=系統)。
どちらも無い成分は出力しない(アプリでは「—」)。推測では埋めない。
"""
import csv, collections, sqlite3, sys, io, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'data-src/traits')
ASSETS = os.path.join(ROOT, 'app/src/main/assets')


def read_csv(path):
    with open(path, encoding='utf-8') as f:
        lines = [l for l in f if not l.startswith('#') and l.strip()]
    return list(csv.DictReader(io.StringIO(''.join(lines))))


sources = {r['出典ID']: r for r in read_csv(f'{SRC}/sources.csv')}
groups = {(r['種別'], r['コード']): r for r in read_csv(f'{SRC}/group_traits.csv')}
manual = {r['有効成分']: r for r in read_csv(f'{SRC}/ingredient_traits_manual.csv')}
rac = {r['有効成分']: r['RACコード'] for r in read_csv(f'{ASSETS}/rac_codes.csv')}


def src_text(ids):
    out = []
    for i in ids.split(';'):
        s = sources[i.strip()]
        out.append(f"{s['出典名']} {s['URL']}")
    return ' / '.join(out)


def codes_for(code, mark):
    """'UN(I*), M3(F*)' → {'I':'UN','F':'M3'}; 単独コードは {'*': code}"""
    d = {}
    for tok in [t.strip() for t in code.split(',') if t.strip()]:
        if tok.endswith('(I*)'): d['I'] = tok[:-4]
        elif tok.endswith('(F*)'): d['F'] = tok[:-4]
        elif tok.endswith('(H*)'): d['H'] = tok[:-4]
        else: d['*'] = tok
    return d


db = sqlite3.connect(f'{ASSETS}/noyaku.db')
# 野菜の対象作物に登録のある製品(カバー率の分母)
hier = [l for l in open(f'{ASSETS}/crop_hierarchy.csv', encoding='utf-8') if not l.startswith('#') and l.strip()]
hrows = list(csv.DictReader(hier))
sel = [r['作物名'] for r in hrows if r.get('選択可') == '1']
par = {r['作物名']: [p for p in r['親'].split(';') if p] for r in hrows}
names = set(sel)
def anc(n):
    for p in par.get(n, []):
        if p not in names:
            names.add(p); anc(p)
for s in sel: anc(s)
veg = set(r[0] for r in db.execute(
    "select distinct reg_no from app where crop in (%s)" % ','.join('?' * len(names)), list(names)))

use_all = collections.defaultdict(collections.Counter)
use_veg = collections.defaultdict(collections.Counter)
prod_ings = {}
prod_use = {}
for reg, name, use, ing in db.execute("select reg_no,name,use,ingredients from product"):
    ings = [x.strip() for x in ing.split('、') if x.strip()]
    prod_ings[reg] = ings; prod_use[reg] = use
    for i in ings:
        use_all[i][use] += 1
        if reg in veg: use_veg[i][use] += 1

KIND_OF_USE = {'殺菌剤': '殺菌', '殺虫剤': '殺虫', '殺虫殺菌剤': None}
rows = []
basis_cnt = collections.Counter()
ing_kind = {}
for ing, cnt in use_all.items():
    cand = []
    f = cnt['殺菌剤'] + cnt['殺虫殺菌剤']; i_ = cnt['殺虫剤'] + cnt['殺虫殺菌剤']
    if f: cand.append(('殺菌', cnt['殺菌剤'] * 2 + cnt['殺虫殺菌剤']))
    if i_: cand.append(('殺虫', cnt['殺虫剤'] * 2 + cnt['殺虫殺菌剤']))
    cand.sort(key=lambda x: -x[1])
    chosen = None
    for kind, _ in cand:
        m = manual.get(ing)
        if m and m['種別'] == kind:
            chosen = (kind, m, '成分'); break
        cs = codes_for(rac.get(ing, ''), kind)
        mk = 'F' if kind == '殺菌' else 'I'
        code = cs.get(mk) or cs.get('*')
        if code and (kind, code) in groups:
            chosen = (kind, groups[(kind, code)], f'系統({"FRAC" if kind == "殺菌" else "IRAC"} {code})'); break
    if not chosen: continue
    kind, r, basis = chosen
    ing_kind[ing] = kind
    rows.append([ing, kind, r['予防'], r['治療'], r['浸透移行'], r['タグ'], r['特徴'], basis, src_text(r['出典ID'])])
rows.sort(key=lambda r: (r[1], r[0]))
with open(f'{ASSETS}/ingredient_traits.csv', 'w', encoding='utf-8', newline='') as f:
    f.write('# 有効成分ごとの「どんな薬か」(参考)。data-src/traits と tools/build_traits.py から生成。\n')
    f.write('# 評価記号: ◎=優れる ○=認められる △=弱い ×=認められない 空欄=出典に記載なし。根拠=成分(成分単位の出典) / 系統(同じFRAC・IRACコードの系統の特徴)\n')
    w = csv.writer(f, lineterminator='\n')
    w.writerow(['有効成分', '種別', '予防', '治療', '浸透移行', 'タグ', '特徴', '根拠', '出典'])
    w.writerows(rows)

# ---- カバー率 ----
def label(r):
    p = r[2] in ('◎', '○'); c = r[3] in ('◎', '○')
    return '予/治' if p and c else '予' if p else '治' if c else None
by = {r[0]: r for r in rows}
rep = []
def pct(a, b): return f'{a}/{b} ({100*a/b:.0f}%)' if b else '0/0'
# 製品単位
fung_prod = [r for r in veg if prod_use[r] in ('殺菌剤', '殺虫殺菌剤')]
ins_prod = [r for r in veg if prod_use[r] in ('殺虫剤', '殺虫殺菌剤')]
pure_f = [r for r in veg if prod_use[r] == '殺菌剤']
pure_i = [r for r in veg if prod_use[r] == '殺虫剤']
def prod_label(reg):
    labs = [label(by[i]) for i in prod_ings[reg] if i in by and by[i][1] == '殺菌']
    labs = [l for l in labs if l]
    return labs
lab_f = [r for r in fung_prod if prod_label(r)]
def prod_has_ins(reg):
    return any(i in by and by[i][1] == '殺虫' for i in prod_ings[reg])
lab_i = [r for r in ins_prod if prod_has_ins(r)]
dist = collections.Counter()
for r in lab_f:
    ls = set(prod_label(r)); p = any('予' in l for l in ls); c = any('治' in l for l in ls)
    dist['予/治' if p and c else '予' if p else '治'] += 1
veg_ing_f = {i for r in fung_prod for i in prod_ings[r] if use_all[i]['殺菌剤'] + use_all[i]['殺虫殺菌剤'] and ing_kind.get(i, '殺菌') == '殺菌' and (i in by and by[i][1] == '殺菌' or use_veg[i]['殺菌剤'] > 0)}
veg_ing_f = {i for i in veg_ing_f if use_veg[i]['殺菌剤'] > 0}
veg_ing_i = {i for i in use_veg if use_veg[i]['殺虫剤'] > 0}
lab_ing_f = {i for i in veg_ing_f if i in by and by[i][1] == '殺菌' and label(by[i])}
txt_ing_f = {i for i in veg_ing_f if i in by and by[i][1] == '殺菌'}
cov_i = {i for i in veg_ing_i if i in by and by[i][1] == '殺虫'}
basis_f = collections.Counter(by[i][7].split('(')[0] for i in txt_ing_f)
basis_i = collections.Counter(by[i][7].split('(')[0] for i in cov_i)
unl_f = sorted(veg_ing_f - txt_ing_f)
unl_i = sorted(veg_ing_i - cov_i)
lines = [
    '# 「予/治」「どんな薬か」データのカバー率', '',
    f'tools/build_traits.py が自動生成(行数 {len(rows)})。分母は野菜44種のいずれか(上位分類含む)に登録のある製品。', '',
    '| 指標 | 件数 |', '|---|---|',
    f'| 殺菌成分(野菜向け殺菌剤に含まれる) で 予/治 が付いた | {pct(len(lab_ing_f), len(veg_ing_f))} |',
    f'| 同じく 特徴の説明が付いた(予/治 不明を含む) | {pct(len(txt_ing_f), len(veg_ing_f))} |',
    f'| 殺菌成分の根拠の内訳 | 成分単位 {basis_f.get("成分",0)} / 系統単位 {basis_f.get("系統",0)} |',
    f'| 殺菌剤・殺虫殺菌剤の製品(野菜向け)で 予/治 が付いた | {pct(len(lab_f), len(fung_prod))} (予/治 {dist["予/治"]}, 予 {dist["予"]}, 治 {dist["治"]}) |',
    f'| 殺虫成分(野菜向け殺虫剤に含まれる) で説明が付いた | {pct(len(cov_i), len(veg_ing_i))} (成分単位 {basis_i.get("成分",0)} / 系統単位 {basis_i.get("系統",0)}) |',
    f'| 殺虫剤・殺虫殺菌剤の製品(野菜向け)で説明が付いた | {pct(len(lab_i), len(ins_prod))} |', '',
    '## 付かなかった殺菌成分(出典に記載なし → アプリでは「—」)', ', '.join(unl_f) or 'なし', '',
    '## 付かなかった殺虫成分', ', '.join(unl_i) or 'なし', '',
    '## 出典', *[f'- {s["出典ID"]}: {s["出典名"]} {s["URL"]}' for s in sources.values()], '',
]
open(f'{ROOT}/docs/traits.md', 'w', encoding='utf-8').write('\n'.join(lines))
print('\n'.join(lines[:14]))
