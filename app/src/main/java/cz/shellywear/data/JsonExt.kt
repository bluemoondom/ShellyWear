package cz.shellywear.data

import org.json.JSONObject

/** Bezpečné čtení hodnot – JSON `null` i chybějící klíč vrací Kotlin `null`. */
fun JSONObject.str(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

fun JSONObject.intOrNull(key: String): Int? =
    if (isNull(key)) null else (opt(key) as? Number)?.toInt()

fun JSONObject.longOrNull(key: String): Long? =
    if (isNull(key)) null else (opt(key) as? Number)?.toLong()

fun JSONObject.doubleOrNull(key: String): Double? =
    if (isNull(key)) null else (opt(key) as? Number)?.toDouble()

/** Vrátí čísla instancí komponent, např. pro "switch:0", "switch:1" → [0, 1]. */
fun JSONObject.componentIds(prefix: String): List<Int> {
    val re = Regex("^" + Regex.escape(prefix) + ":(\\d+)$")
    return keys().asSequence()
        .mapNotNull { re.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        .sorted()
        .toList()
}
