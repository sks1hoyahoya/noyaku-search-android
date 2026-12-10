#!/usr/bin/env python3
"""FAMIC 農薬登録情報（CSV版）から、アプリ同梱用の SQLite DB（assets/noyaku.db）を作る。
RAC 表（assets/rac_codes.csv）は同梱済み。元の Excel が data-src/rac/ にあるときだけ作り直す。

DB のスキーマ・正規化はアプリ内の「データ更新」（FamicImporter.kt）と同じにしている。
使い方: python3 tools/build_data.py
"""
import csv, io, os, re, sqlite3, sys, unicodedata, zipfile, datetime

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FAMIC_DIR = os.path.join(ROOT, 'data-src', 'famic')
RAC_DIR = os.path.join(ROOT, 'data-src', 'rac')
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets')
TESTRES = os.path.join(ROOT, 'app', 'src', 'test', 'resources')
SOURCE_URL = 'https://www.acis.famic.go.jp/ddata/index2.htm'
SCHEMA_VERSION = '3'

def norm(s):
    if s is None:
        return ''
    s = unicodedata.normalize('NFKC', s)
    s = s.replace('\r', ' ').replace('\n', ' ').strip()
    return s

HDR_BASIC = '登録番号,農薬の種類,農薬の名称'
HDR_APP = '登録番号,用途,農薬の種類'

def read_inputs():
    basic, apps, files = [], [], []
    for fn in sorted(os.listdir(FAMIC_DIR)):
        if not fn.lower().endswith('.zip'):
            continue
        z = zipfile.ZipFile(os.path.join(FAMIC_DIR, fn))
        for info in z.infolist():
            if not info.filename.lower().endswith('.csv'):
                continue
            text = z.read(info).decode('cp932')
            rows = list(csv.reader(io.StringIO(text)))
            head = ','.join(rows[0])
            files.append((fn, info.filename, info.date_time, len(rows) - 1))
            if head.startswith(HDR_BASIC):
                basic += rows[1:]
            elif head.startswith(HDR_APP):
                apps += rows[1:]
            else:
                sys.exit('unknown csv header: ' + head[:60])
    return basic, apps, files

def data_date(files):
    # R0812010.zip = 令和08年12月01日 掲載、末尾 0/1/2 はファイル番号
    for fn, _, _, _ in files:
        m = re.match(r'R(\d\d)(\d\d)(\d\d)\d', fn)
        if m:
            y = 2018 + int(m.group(1))
            return '%04d-%02d-%02d' % (y, int(m.group(2)), int(m.group(3)))
    return ''


def is_home_garden(name, formulation=''):
    """アプリの HomeGarden.kt と同じ規則。"""
    n, f = norm(name), norm(formulation)
    reasons = []
    if n.startswith('GF'):
        reasons.append('GFシリーズ')
    spray_name = ('スプレー' in n) or ('エアゾール' in n) or ('エアゾル' in n)
    spray_form = (f == 'エアゾル')
    if 'ベニカ' in n and (spray_name or spray_form):
        reasons.append('ベニカのスプレー')
    elif 'スプレー' in n:
        reasons.append('商品名に「スプレー」')
    elif spray_name or spray_form:
        reasons.append('エアゾル')
    if 'ポリオキシン' not in n:
        if ('液剤AL' in n) or ('AL除草' in n) or re.search(r'(^|[^A-Za-z0-9])AL(I{1,3})?$', n):
            reasons.append('AL（希釈不要）剤')
    return reasons

def fill_product_stat(c):
    c.execute("""INSERT INTO product_stat (reg_no, crop_count, pest_count, app_count, home_garden, note)
        SELECT p.reg_no,
            (SELECT COUNT(DISTINCT crop) FROM app WHERE reg_no=p.reg_no),
            (SELECT COUNT(DISTINCT pest) FROM app WHERE reg_no=p.reg_no AND IFNULL(pest,'')!=''),
            (SELECT COUNT(*) FROM app WHERE reg_no=p.reg_no),
            0, ''
        FROM product p""")
    rows = list(c.execute('SELECT p.reg_no, p.name, p.formulation FROM product p'))
    for reg, name, form in rows:
        rs = is_home_garden(name, form)
        if rs:
            c.execute('UPDATE product_stat SET home_garden=1, note=? WHERE reg_no=?', ('、'.join(rs), reg))

def build():
    basic, apps, files = read_inputs()
    if not basic or not apps:
        # FAMIC の原データ（data-src/famic/*.zip）が無いときは、既存の DB やテスト用ファイルを空にしない
        sys.exit('FAMIC の ZIP（data-src/famic/）が見つからないため、DB は作りません。'
                 'data-src/famic/README.md の手順で FAMIC から入手してください。')
    os.makedirs(ASSETS, exist_ok=True)
    dbp = os.path.join(ASSETS, 'noyaku.db')
    if os.path.exists(dbp):
        os.remove(dbp)
    db = sqlite3.connect(dbp)
    c = db.cursor()
    c.executescript(open(os.path.join(ASSETS, 'schema.sql'), encoding='utf-8').read())
    # product / ingredient
    prods = {}
    for r in basic:
        r = [norm(x) for x in r]
        reg = int(r[0])
        p = prods.setdefault(reg, dict(kind=r[1], name=r[2], company=r[3], use=r[8], form=r[9], date=r[10], ings=[]))
        p['ings'].append((r[4], r[5], r[6]))
    for reg, p in prods.items():
        ings = [i[0] for i in p['ings']]
        c.execute('INSERT INTO product VALUES (?,?,?,?,?,?,?,?)',
                  (reg, p['name'], p['kind'], p['company'], p['use'], p['form'], p['date'], '、'.join(ings)))
        for k, (n, tn, conc) in enumerate(p['ings']):
            c.execute('INSERT INTO ingredient VALUES (?,?,?,?,?)', (reg, k, n, conc, tn))
    for r in apps:
        raw_crop = r[5]
        r = [norm(x) for x in r]
        totals = ' / '.join(x for x in r[20:25] if x)
        # 成分別の総使用回数（①〜⑤の位置を保つ。末尾の空は落とす）。区切りは U+001F
        pos = list(r[20:25])
        while pos and not pos[-1]:
            pos.pop()
        totals_pos = '\x1f'.join(pos)
        c.execute('INSERT INTO app (reg_no,use,kind,name,company_short,crop,crop_raw,place,pest,purpose,dilution,volume,timing,times,method,fumi_time,fumi_temp,soil,zone,target_pesticide,mix,total_times,totals) '
                  'VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)',
                  (int(r[0]), r[1], r[2], r[3], r[4], r[5], raw_crop, r[6], r[7], r[8], r[9], r[10], r[11], r[12], r[13], r[14], r[15], r[16], r[17], r[18], r[19], totals, totals_pos))
    c.execute('INSERT INTO crop_name (name,row_count) SELECT crop, COUNT(*) FROM app GROUP BY crop')
    fill_product_stat(c)
    meta = {
        'schema_version': SCHEMA_VERSION,
        'source_url': SOURCE_URL,
        'source_label': 'FAMIC 農薬登録情報ダウンロード（CSVファイル） 2026年11月失効反映分',
        'data_date': data_date(files),
        'files': '; '.join('%s/%s (%04d-%02d-%02d %02d:%02d, %d行)' % ((f, e) + tuple(d[:5]) + (n,)) for f, e, d, n in files),
        'imported_at': datetime.datetime.now().strftime('%Y-%m-%d %H:%M'),
        'imported_by': 'bundled',
        'product_count': str(len(prods)),
        'app_count': str(len(apps)),
    }
    c.executemany('INSERT INTO meta VALUES (?,?)', list(meta.items()))
    db.commit()
    c.execute('VACUUM') if False else None
    db.close()
    db = sqlite3.connect(dbp); db.execute('VACUUM'); db.close()
    # test resource: distinct crop names
    os.makedirs(TESTRES, exist_ok=True)
    db = sqlite3.connect(dbp)
    with open(os.path.join(TESTRES, 'crop_names.tsv'), 'w', encoding='utf-8') as f:
        for name, n in db.execute('SELECT name,row_count FROM crop_name ORDER BY name'):
            f.write('%s\t%d\n' % (name, n))
    # test resource: application rows (crop, reg_no, name, use, pest) for pest-list tests
    with open(os.path.join(TESTRES, 'app_rows.tsv'), 'w', encoding='utf-8') as f:
        for r in db.execute('SELECT id,crop,reg_no,name,use,pest FROM app ORDER BY id'):
            f.write('\t'.join(str(x).replace('\t', ' ') for x in r) + '\n')
    db.close()
    print('products', len(prods), 'apps', len(apps), 'date', meta['data_date'])
    print(meta['files'])

def rac_code(v):
    v = norm(str(v)) if v is not None else ''
    v = v.replace('「', '').replace('」', '')
    return v

def build_rac():
    """RAC 表（assets/rac_codes.csv）を作り直す。
    元の Excel（data-src/rac/）はリポジトリに含めていない。無ければ、同梱済みの rac_codes.csv をそのまま使う。"""
    rac1 = os.path.join(RAC_DIR, 'mechanism_rac.xlsx')
    rac2 = os.path.join(RAC_DIR, 'code_domestic_hrac_2026_Final.xlsx')
    rac_csv = os.path.join(ASSETS, 'rac_codes.csv')
    if not (os.path.exists(rac1) and os.path.exists(rac2)):
        if os.path.exists(rac_csv):
            print('rac: 元の Excel（data-src/rac/）が無いため、同梱済みの rac_codes.csv をそのまま使います')
            return
        sys.exit('rac: 元の Excel（data-src/rac/）も rac_codes.csv もありません')
    import openpyxl
    out = {}
    wb = openpyxl.load_workbook(os.path.join(RAC_DIR, 'mechanism_rac.xlsx'), read_only=True, data_only=True)
    ws = wb.worksheets[1]
    for r in list(ws.iter_rows(values_only=True))[3:]:
        if not r[3]:
            continue
        for k in range(5):
            a, code = r[6 + 2 * k], r[7 + 2 * k]
            if a:
                out.setdefault(norm(str(a)), (rac_code(code), 'クロップライフジャパン RACコード検索表(2025年6月版)'))
    wb = openpyxl.load_workbook(os.path.join(RAC_DIR, 'code_domestic_hrac_2026_Final.xlsx'), read_only=True, data_only=True)
    ws = wb.worksheets[0]
    for r in list(ws.iter_rows(values_only=True))[7:]:
        if r[4] and r[6] is not None:
            name = norm(str(r[4]))
            code = rac_code(r[6])
            if code == '未分類':
                code = '-'
            if name not in out:
                out[name] = (code, 'クロップライフジャパン 除草剤(HRAC)2026年2月版')
    with open(os.path.join(ASSETS, 'rac_codes.csv'), 'w', encoding='utf-8', newline='') as f:
        w = csv.writer(f)
        f.write('# RACコード表（有効成分名 → RACコード）。出典: クロップライフジャパン https://www.croplifejapan.org/activity/mechanism.html\n')
        f.write('# 「-」= CLI対策委員会で未認定、「-(生)」= 生物剤・天敵剤、「-(植)」= 植物成長調整剤（いずれも RAC 分類の対象外）\n')
        w.writerow(['有効成分', 'RACコード', '出典'])
        for k in sorted(out):
            w.writerow([k, out[k][0], out[k][1]])
    print('rac', len(out))

if __name__ == '__main__':
    build()
    build_rac()
