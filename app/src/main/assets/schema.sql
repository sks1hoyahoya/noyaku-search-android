CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE product (reg_no INTEGER PRIMARY KEY, name TEXT, kind TEXT, company TEXT, use TEXT, formulation TEXT, reg_date TEXT, ingredients TEXT);
CREATE TABLE ingredient (reg_no INTEGER, ord INTEGER, name TEXT, concentration TEXT, total_name TEXT);
CREATE TABLE app (id INTEGER PRIMARY KEY AUTOINCREMENT, reg_no INTEGER, use TEXT, kind TEXT, name TEXT, company_short TEXT, crop TEXT, crop_raw TEXT, place TEXT, pest TEXT, purpose TEXT, dilution TEXT, volume TEXT, timing TEXT, times TEXT, method TEXT, fumi_time TEXT, fumi_temp TEXT, soil TEXT, zone TEXT, target_pesticide TEXT, mix TEXT, total_times TEXT, totals TEXT);
CREATE TABLE crop_name (name TEXT PRIMARY KEY, row_count INTEGER);
CREATE INDEX idx_app_crop ON app(crop);
CREATE INDEX idx_app_reg ON app(reg_no);
CREATE INDEX idx_ing_reg ON ingredient(reg_no);
CREATE TABLE product_stat (reg_no INTEGER PRIMARY KEY, crop_count INTEGER NOT NULL, pest_count INTEGER NOT NULL, app_count INTEGER NOT NULL, home_garden INTEGER NOT NULL, note TEXT);
