@file:Suppress("unused", "PackageDirectoryMismatch")

package android.webkit

/** No WebView exists, so no browser session cookies exist either. */
class CookieManager private constructor() {
    fun getCookie(url: String): String? = null
    fun setCookie(url: String, value: String) {}
    fun flush() {}

    companion object {
        fun getInstance(): CookieManager = CookieManager()
    }
}
