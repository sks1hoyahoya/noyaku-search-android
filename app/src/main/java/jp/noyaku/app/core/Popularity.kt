package jp.noyaku.app.core

/**
 * 「よく使われる農薬」の並び順。
 *
 * 商品別の出荷量は公開されていない（農薬要覧の種類別・会社別は有償冊子、
 * 農水省・クロップライフジャパンの公開統計は殺虫剤/殺菌剤などの合計のみ）。
 * そこで FAMIC 適用表から、登録されている作物名の数（登録の広さ）を代理指標にする。
 * 同点は病害虫数・適用行数・名前。
 *
 * 家庭菜園向けと見分けられる商品はブーストしない（リストの末尾へ）。
 */
object HomeGarden {
    /** 判定理由（空なら対象外）。複数理由があり得る。 */
    fun reasons(name: String, formulation: String = ""): List<String> {
        val n = TextNorm.display(name)
        val f = TextNorm.display(formulation)
        val out = ArrayList<String>()
        if (n.startsWith("GF")) out.add("GFシリーズ")
        val sprayName = n.contains("スプレー") || n.contains("エアゾール") || n.contains("エアゾル")
        val sprayForm = f == "エアゾル"
        if (n.contains("ベニカ") && (sprayName || sprayForm)) out.add("ベニカのスプレー")
        else if (n.contains("スプレー")) out.add("商品名に「スプレー」")
        else if (sprayName || sprayForm) out.add("エアゾル")
        if (!n.contains("ポリオキシン")) {
            if (n.contains("液剤AL") || n.contains("AL除草") || Regex("(^|[^A-Za-z0-9])AL(I{1,3})?$").containsMatchIn(n)) {
                out.add("AL（希釈不要）剤")
            }
        }
        return out
    }

    fun isHome(name: String, formulation: String = "") = reasons(name, formulation).isNotEmpty()
}

data class ProductRank(
    val cropCount: Int = 0,
    val pestCount: Int = 0,
    val appCount: Int = 0,
    val homeGarden: Boolean = false,
    val reasons: List<String> = emptyList(),
) {
    companion object { val NONE = ProductRank() }
}

enum class ProductSort { POPULAR, NAME }

object Popularity {
    fun sort(groups: List<ProductGroup>, sort: ProductSort, rankOf: (ProductGroup) -> ProductRank): List<ProductGroup> {
        return when (sort) {
            ProductSort.NAME -> groups.sortedBy { TextNorm.key(it.name) }
            ProductSort.POPULAR -> groups.sortedWith(
                compareBy<ProductGroup> { rankOf(it).homeGarden }
                    .thenByDescending { rankOf(it).cropCount }
                    .thenByDescending { rankOf(it).pestCount }
                    .thenByDescending { rankOf(it).appCount }
                    .thenBy { TextNorm.key(it.name) }
            )
        }
    }

    fun combine(name: String, formulation: String = "", parts: List<ProductRank>): ProductRank {
        if (parts.isEmpty()) {
            val r = HomeGarden.reasons(name, formulation)
            return ProductRank(homeGarden = r.isNotEmpty(), reasons = r)
        }
        val r = (parts.flatMap { it.reasons } + HomeGarden.reasons(name, formulation)).distinct()
        return ProductRank(
            cropCount = parts.maxOf { it.cropCount },
            pestCount = parts.maxOf { it.pestCount },
            appCount = parts.maxOf { it.appCount },
            homeGarden = r.isNotEmpty() || parts.any { it.homeGarden },
            reasons = r,
        )
    }
}
