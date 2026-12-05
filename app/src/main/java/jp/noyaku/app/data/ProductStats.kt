package jp.noyaku.app.data

import android.database.sqlite.SQLiteDatabase
import jp.noyaku.app.core.HomeGarden
import jp.noyaku.app.core.ProductRank

/** product_stat 表の作成・集計（ビルド時の tools/build_data.py と同じ規則）。 */
object ProductStats {
    const val CREATE = "CREATE TABLE IF NOT EXISTS product_stat (reg_no INTEGER PRIMARY KEY, crop_count INTEGER NOT NULL, pest_count INTEGER NOT NULL, app_count INTEGER NOT NULL, home_garden INTEGER NOT NULL, note TEXT)"

    fun fill(db: SQLiteDatabase) {
        db.execSQL(CREATE)
        db.execSQL("DELETE FROM product_stat")
        db.execSQL(
            """INSERT INTO product_stat (reg_no, crop_count, pest_count, app_count, home_garden, note)
                SELECT p.reg_no,
                    (SELECT COUNT(DISTINCT crop) FROM app WHERE reg_no=p.reg_no),
                    (SELECT COUNT(DISTINCT pest) FROM app WHERE reg_no=p.reg_no AND IFNULL(pest,'')!=''),
                    (SELECT COUNT(*) FROM app WHERE reg_no=p.reg_no),
                    0, ''
                FROM product p"""
        )
        db.rawQuery("SELECT p.reg_no, p.name, IFNULL(p.formulation,'') FROM product p", null).use { c ->
            while (c.moveToNext()) {
                val reasons = HomeGarden.reasons(c.getString(1), c.getString(2))
                if (reasons.isNotEmpty()) {
                    db.execSQL(
                        "UPDATE product_stat SET home_garden=1, note=? WHERE reg_no=?",
                        arrayOf(reasons.joinToString("、"), c.getLong(0).toString())
                    )
                }
            }
        }
    }

    fun load(db: SQLiteDatabase): Map<Int, ProductRank> {
        val m = HashMap<Int, ProductRank>()
        try {
            db.rawQuery("SELECT reg_no,crop_count,pest_count,app_count,home_garden,IFNULL(note,'') FROM product_stat", null).use { c ->
                while (c.moveToNext()) {
                    val note = c.getString(5)
                    m[c.getInt(0)] = ProductRank(
                        cropCount = c.getInt(1),
                        pestCount = c.getInt(2),
                        appCount = c.getInt(3),
                        homeGarden = c.getInt(4) != 0,
                        reasons = if (note.isBlank()) emptyList() else note.split("、"),
                    )
                }
            }
        } catch (_: Exception) { /* 旧 DB で表が無い */ }
        return m
    }

    fun ready(db: SQLiteDatabase): Boolean = try {
        db.rawQuery("SELECT COUNT(*) FROM product_stat", null).use { it.moveToFirst() && it.getInt(0) > 0 }
    } catch (_: Exception) { false }
}
