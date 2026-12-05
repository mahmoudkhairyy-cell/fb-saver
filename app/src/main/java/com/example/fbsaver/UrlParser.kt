package com.example.fbsaver

import java.net.URI
import java.net.URLDecoder

/** Pure Kotlin so it can be unit tested on a laptop. */
object UrlParser {

    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    private val wrapperHosts = setOf("l.facebook.com", "lm.facebook.com", "l.messenger.com")

    private val mobileHosts = setOf(
        "m.facebook.com", "mobile.facebook.com", "mbasic.facebook.com", "touch.facebook.com",
        "web.facebook.com", "free.facebook.com", "facebook.com", "fb.com", "www.fb.com",
        "business.facebook.com", "d.facebook.com", "p.facebook.com", "iphone.facebook.com"
    )

    private val trackingParams = setOf(
        "fbclid", "mibextid", "rdid", "share_url", "__cft__[0]", "__tn__", "sfnsn",
        "_rdr", "ref", "refsrc", "app", "_ft_", "extid"
    )

    /** First http(s) link found in shared text, or null. */
    fun extractUrl(shared: String?): String? {
        if (shared.isNullOrBlank()) return null
        val m = urlRegex.find(shared) ?: return null
        return m.value.trimEnd('.', ',', ')', ']', '!', '?', ';', ':', '،', '؟')
    }

    /** Takes whatever the Facebook share sheet sends and returns a clean link yt-dlp can use. */
    fun normalize(shared: String?): String? {
        var url = extractUrl(shared) ?: return null
        repeat(4) {
            val unwrapped = unwrap(url)
            if (unwrapped == null) return@repeat
            url = unwrapped
        }
        return cleanFacebook(url)
    }

    private fun hostOf(url: String): String? =
        try { URI(url).host?.lowercase() } catch (e: Exception) { null }

    /** l.facebook.com/l.php?u=... and facebook.com/flx/warn/?u=... */
    private fun unwrap(url: String): String? {
        val uri = try { URI(url) } catch (e: Exception) { return null }
        val host = uri.host?.lowercase() ?: return null
        val path = uri.rawPath ?: ""
        val isWrapper = host in wrapperHosts ||
            (host.endsWith("facebook.com") && (path.startsWith("/l.php") || path.startsWith("/flx/warn")))
        if (!isWrapper) return null
        val target = queryParams(uri.rawQuery)["u"] ?: return null
        return if (target.startsWith("http", ignoreCase = true)) target else null
    }

    private fun queryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in rawQuery.split('&')) {
            if (part.isEmpty()) continue
            val idx = part.indexOf('=')
            val k = if (idx >= 0) part.substring(0, idx) else part
            val v = if (idx >= 0) part.substring(idx + 1) else ""
            try {
                out[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
            } catch (e: Exception) { /* skip bad pair */ }
        }
        return out
    }

    private fun cleanFacebook(url: String): String {
        val uri = try { URI(url) } catch (e: Exception) { return url }
        val host = uri.host?.lowercase() ?: return url
        val isFb = host == "fb.watch" || host in mobileHosts || host == "www.facebook.com"
        if (!isFb) return url

        val newHost = if (host == "fb.watch") host else "www.facebook.com"
        val keptQuery = (uri.rawQuery ?: "")
            .split('&')
            .filter { it.isNotEmpty() }
            .filter { pair ->
                val key = try { URLDecoder.decode(pair.substringBefore('='), "UTF-8") } catch (e: Exception) { pair }
                key !in trackingParams
            }
            .joinToString("&")
        val sb = StringBuilder("https://").append(newHost).append(uri.rawPath ?: "")
        if (keptQuery.isNotEmpty()) sb.append('?').append(keptQuery)
        return sb.toString()
    }

    fun looksLikeFacebook(url: String): Boolean {
        val h = hostOf(url) ?: return false
        return h == "fb.watch" || h.endsWith("facebook.com") || h == "fb.com" || h.endsWith(".fb.com")
    }
}
