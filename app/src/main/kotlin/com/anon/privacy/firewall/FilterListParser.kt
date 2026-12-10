package com.anon.privacy.firewall

import java.util.Locale

/** Domains extracted from one filter list. */
data class ParsedFilterList(
    val domains: Set<String>,
    val exceptions: Set<String>,
)

/**
 * Reduces an Adblock-style filter list (EasyList / EasyPrivacy) to the domain
 * rules that a DNS firewall can enforce.
 *
 * Supported source shapes:
 *   ||example.com^            -> example.com
 *   ||example.com^$script     -> example.com
 *   |https://example.com/ad   -> example.com
 *   0.0.0.0 example.com       -> example.com  (hosts format)
 *   @@||example.com^          -> whitelist entry
 *
 * Dropped: element-hiding rules (#), regular expressions (/.../), wildcards,
 * path-only rules and anything that is not a valid two-or-more-label hostname.
 * Paths cannot be expressed in DNS, so a path rule blocks the whole host; that
 * is the standard trade-off for DNS-level enforcement.
 */
internal object FilterListParser {

    private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    fun parse(text: String): ParsedFilterList {
        val domains = HashSet<String>(1 shl 14)
        val exceptions = HashSet<String>(1 shl 9)
        for (raw in text.lineSequence()) {
            if (raw.isEmpty() || raw.length > 2048) continue
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("!") || line.startsWith("[") || line.startsWith("#")) continue
            if (line.startsWith("@@")) {
                extractDomain(line.substring(2))?.let { exceptions.add(it) }
            } else {
                extractDomain(line)?.let { domains.add(it) }
            }
        }
        return ParsedFilterList(domains = domains, exceptions = exceptions)
    }

    internal fun extractDomain(raw: String): String? {
        if (raw.length > 2048) return null
        // Element-hiding / CSS rules and hosts-file comments.
        if (raw.contains('#')) return null
        // Regular-expression rules are not expressible in DNS.
        if (raw.startsWith("/")) return null

        var value = raw
        val options = value.indexOf('$')
        if (options >= 0) value = value.substring(0, options)

        val tokens = value.split(' ', '\t').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        value = if (tokens.size >= 2) {
            // Hosts format: "<ip> <domain>"; anything else with spaces is not a rule.
            if (!IPV4.matches(tokens[0])) return null
            tokens[1]
        } else {
            tokens[0]
        }

        value = when {
            value.startsWith("||") -> value.substring(2)
            value.startsWith("|") -> value.substring(1)
            else -> value
        }
        value = when {
            value.startsWith("http://") -> value.substring(7)
            value.startsWith("https://") -> value.substring(8)
            else -> value
        }

        val cut = value.indexOfFirst { c ->
            c == '^' || c == '/' || c == '?' || c == '|' || c == ':' || c == '*' || c == '='
        }
        if (cut >= 0) value = value.substring(0, cut)

        value = value.trim().trimEnd('.').lowercase(Locale.ROOT)
        while (value.startsWith(".")) value = value.substring(1)
        if (value.isEmpty() || value.length > 253) return null
        if (!value.contains('.')) return null

        val labels = value.split('.')
        if (labels.size < 2) return null
        for (label in labels) {
            if (label.isEmpty() || label.length > 63) return null
            for (c in label) {
                val ok = c in 'a'..'z' || c in '0'..'9' || c == '-'
                if (!ok) return null
            }
        }
        // Never block bare IP literals: DNS answers cannot use them.
        if (labels.all { label -> label.all { it in '0'..'9' } }) return null
        return value
    }
}
