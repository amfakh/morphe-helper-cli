@file:Suppress("unused", "PackageDirectoryMismatch")

package android.net

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** Subset of android.net.Uri backed by java.net.URI. */
class Uri private constructor(private val raw: String) {
    private val uri: URI? = runCatching { URI(raw) }.getOrNull()

    val scheme: String? get() = uri?.scheme
    val host: String? get() = uri?.host
    val path: String? get() = uri?.path
    val lastPathSegment: String? get() = path?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null }
    val pathSegments: List<String> get() = path.orEmpty().split('/').filter { it.isNotEmpty() }
    val query: String? get() = uri?.query
    val queryParameterNames: Set<String>
        get() = uri?.rawQuery.orEmpty().split('&').mapNotNull { it.substringBefore('=').ifEmpty { null } }.toSet()

    fun getQueryParameter(name: String): String? =
        uri?.rawQuery.orEmpty().split('&')
            .firstOrNull { it.substringBefore('=') == name }
            ?.let { URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }

    fun buildUpon(): Builder = Builder(raw)

    override fun toString(): String = raw

    class Builder(private var base: String) {
        private val params = mutableListOf<Pair<String, String>>()
        fun appendQueryParameter(key: String, value: String): Builder { params += key to value; return this }
        fun build(): Uri {
            val sep = if ('?' in base) "&" else "?"
            val q = params.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
            return Uri(if (params.isEmpty()) base else base + sep + q)
        }
    }

    companion object {
        fun parse(value: String): Uri = Uri(value)
        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")
    }
}
