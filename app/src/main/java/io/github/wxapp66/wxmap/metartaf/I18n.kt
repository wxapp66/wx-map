// Port of metar-taf-parser src/commons/i18n.ts (MIT, Alexander Harding).
package io.github.wxapp66.wxmap.metartaf

/** A translation table: dotted key path (e.g. "Remark.AO2") → text. See [Locales]. */
typealias Locale = Map<String, String>

/** Looks up a translation; null when missing or empty. */
internal fun tr(path: String, lang: Locale): String? = lang[path]?.takeIf { it.isNotEmpty() }

/**
 * Replaces `{0}`, `{1}`, ... with the arguments. Returns null if the message is null/empty or any
 * argument is null (JavaScript `undefined`).
 */
internal fun format(message: String?, vararg args: Any?): String? {
    if (message.isNullOrEmpty()) return null
    if (args.any { it == null }) return null
    return Regex("\\{\\d+\\}").replace(message) { m ->
        when (val a = args.getOrNull(m.value.substring(1, m.value.length - 1).toInt())) {
            null -> "undefined"
            is Number -> jsNumberToString(a)
            else -> a.toString()
        }
    }
}
