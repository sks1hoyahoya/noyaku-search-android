package jp.noyaku.app.core

import java.io.Reader

/** 作物階層マッピング表の 1 行。 */
data class CropNode(
    val name: String,
    val parents: List<String>,
    val aliases: List<String>,
    val selectable: Boolean,
    val note: String,
    /** 画面の分類（果菜類/葉茎菜類/根菜類/豆類）。空なら分類なし */
    val category: String = "",
)

/**
 * 作物階層（作物 → 所属する作物群）。親は複数持てる（DAG）。
 * 名前の照合は TextNorm.key() で行い、別名も同じ扱いにする。
 */
class CropHierarchy(nodes: List<CropNode>) {
    val nodes: List<CropNode> = nodes
    private val byKey = HashMap<String, CropNode>()

    init {
        for (n in nodes) {
            register(n.name, n)
            n.aliases.forEach { register(it, n) }
        }
        for (n in nodes) for (p in n.parents) {
            require(byKey.containsKey(TextNorm.key(p))) { "作物階層: 「${n.name}」の親「$p」が表にありません" }
        }
        // 循環チェック
        for (n in nodes) require(n.name !in ancestors(n.name).map { it.first.name }) { "作物階層: 「${n.name}」が循環しています" }
    }

    private fun register(name: String, n: CropNode) {
        val k = TextNorm.key(name)
        if (k.isEmpty()) return
        val prev = byKey[k]
        require(prev == null || prev === n) { "作物階層: 名前「$name」が重複しています" }
        byKey[k] = n
    }

    fun resolve(name: String): CropNode? = byKey[TextNorm.key(name)]

    val selectableCrops: List<CropNode> get() = nodes.filter { it.selectable }

    /** 画面の分類 → 作物（表の順） */
    val categories: Map<String, List<CropNode>> get() = selectableCrops.filter { it.category.isNotEmpty() }.groupBy { it.category }

    /** 祖先（自分は含まない）を (ノード, 距離) で返す。距離は最短。近い順。 */
    fun ancestors(name: String): List<Pair<CropNode, Int>> {
        val start = resolve(name) ?: return emptyList()
        val dist = LinkedHashMap<String, Pair<CropNode, Int>>()
        var frontier = listOf(start)
        var d = 0
        while (frontier.isNotEmpty() && d < 50) {
            d++
            val next = ArrayList<CropNode>()
            for (n in frontier) for (p in n.parents) {
                val pn = resolve(p) ?: continue
                if (pn.name == start.name) continue
                if (!dist.containsKey(pn.name)) { dist[pn.name] = pn to d; next.add(pn) }
            }
            frontier = next
        }
        return dist.values.sortedBy { it.second }
    }

    private val children: Map<String, List<CropNode>> by lazy {
        val m = HashMap<String, MutableList<CropNode>>()
        for (n in nodes) for (p in n.parents) {
            val pn = resolve(p) ?: continue
            m.getOrPut(pn.name) { ArrayList() }.add(n)
        }
        m
    }

    /** 下位の作物・群（自分は含まない）。 */
    fun descendants(name: String): List<CropNode> {
        val start = resolve(name) ?: return emptyList()
        val seen = LinkedHashMap<String, CropNode>()
        val stack = ArrayDeque(children[start.name].orEmpty())
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            if (n.name == start.name || seen.containsKey(n.name)) continue
            seen[n.name] = n
            stack.addAll(children[n.name].orEmpty())
        }
        return seen.values.toList()
    }

    /** 下位の作物を持つ群か（画面で「群」として選べるようにした作物群）。 */
    fun isGroup(name: String): Boolean = descendants(name).isNotEmpty()

    /** 自分と祖先（自分=距離0）。 */
    fun selfAndAncestors(name: String): List<Pair<CropNode, Int>> {
        val n = resolve(name) ?: return emptyList()
        return listOf(n to 0) + ancestors(name)
    }

    companion object {
        fun parse(reader: Reader): CropHierarchy {
            val rows = Csv.parseConfig(reader)
            val nodes = ArrayList<CropNode>()
            for ((i, row) in rows.withIndex()) {
                val name = TextNorm.display(row.getOrNull(0))
                if (i == 0 && name == "作物名") continue // 見出し行
                if (name.isEmpty()) continue
                fun list(ix: Int) = (row.getOrNull(ix) ?: "").split(';', '；').map { TextNorm.display(it) }.filter { it.isNotEmpty() }
                nodes.add(
                    CropNode(
                        name = name,
                        parents = list(1),
                        aliases = list(2),
                        selectable = TextNorm.display(row.getOrNull(3)) == "1",
                        note = TextNorm.display(row.getOrNull(4)),
                        category = TextNorm.display(row.getOrNull(5)),
                    )
                )
            }
            require(nodes.isNotEmpty()) { "作物階層: 行がありません" }
            return CropHierarchy(nodes)
        }
    }
}
