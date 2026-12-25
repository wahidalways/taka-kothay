package io.github.wahidalways.takakothay.core

import java.text.Normalizer

/** The shops the app knows, so a new one can arrive with a category (R14). The lists are in resources/shops. */
class Shops(known: String, world: String) {
    private val starts = HashMap<String, String>()
    private val whole = HashMap<String, String>()
    private val words = HashMap<String, String>()

    init {
        read(world) { name, category -> whole[name] = category }
        read(known) { name, category ->
            when (name[0]) {
                '=' -> whole[joined(name.drop(1))] = category
                '~' -> words[joined(name.drop(1))] = category
                else -> starts[joined(name)] = category
            }
        }
    }

    /** The built-in category for a shop as an SMS names it ("SHWAPNO-MIRPUR 10"), or null when it isn't sure. */
    fun categoryOf(shop: String): String? {
        // "PAYPAL *SPOTIFY": the shop comes after the one that took the money
        val names = (shop.split('*').reversed() + shop).map(::parts).filter { it.isNotEmpty() }
        return names.firstNotNullOfOrNull(::named) ?: names.firstNotNullOfOrNull { n -> n.firstNotNullOfOrNull { words[it] } }
    }

    /** The longest name it starts with, so Pathao Food is food and Pathao a ride. */
    private fun named(parts: List<String>): String? = (parts.size downTo 1).firstNotNullOfOrNull { n ->
        val name = parts.take(n).joinToString("")
        starts[name] ?: whole[name]?.takeIf { parts.drop(n).all { it.length <= 2 || it in EXTRA || it.all(Char::isDigit) } }
    }

    companion object {
        /** What card SMS add after a name: a branch number, a country, the kind of company. */
        private val EXTRA = setOf("com", "net", "ltd", "limited", "inc", "plc", "llc", "bangladesh", "dhaka")

        private val MARKS = Regex("""\p{Mn}+""")
        private val BETWEEN = Regex("[^a-z0-9]+")

        private fun parts(name: String): List<String> =
            Normalizer.normalize(name, Normalizer.Form.NFD).replace(MARKS, "").lowercase().replace("&", " and ").replace(Regex("['’]"), "")
                .split(BETWEEN).filter { it.isNotEmpty() && it != "www" }

        private fun joined(name: String): String = parts(name).joinToString("")

        private fun read(list: String, each: (name: String, category: String) -> Unit) {
            var category = ""
            for (line in list.lineSequence().map { it.trim() }) when {
                line.isEmpty() || line[0] == '#' -> Unit
                line[0] == '[' -> category = line.substring(1, line.length - 1)
                else -> each(line, category)
            }
        }

        private fun text(file: String): String =
            (Shops::class.java.classLoader.getResourceAsStream("shops/$file") ?: error("missing shops/$file")).reader(Charsets.UTF_8).use { it.readText() }

        /** The app's own lists, read once, when a shop first needs them. */
        val bundled: Shops by lazy { Shops(text("known.txt"), text("world.txt")) }
    }
}
