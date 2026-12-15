@file:Suppress("unused", "UNUSED_PARAMETER", "PackageDirectoryMismatch")

package android.content

import android.content.pm.PackageManager

/** There is no device, so every Context operation that needs one throws. */
open class Context {
    val cacheDir: java.io.File get() = java.io.File(System.getProperty("java.io.tmpdir"))
    /** Reads nothing from archives, so callers fall back to parsing the manifest themselves. */
    val packageManager: PackageManager = PackageManager()
    fun getSystemService(name: String): Any? = null
    fun startActivity(intent: Intent): Unit = throw UnsupportedOperationException("no activities on the JVM")

    companion object {
        const val UI_MODE_SERVICE = "uimode"
        const val MODE_PRIVATE = 0
    }
}

/** Extras-only Intent, enough for HelperRequest.from(intent). */
class Intent(val action: String? = null, data: android.net.Uri? = null) {
    private val extras = mutableMapOf<String, Any?>()
    fun putExtra(name: String, value: Any?): Intent { extras[name] = value; return this }
    fun addFlags(flags: Int): Intent = this
    fun setPackage(name: String?): Intent = this
    fun hasExtra(name: String): Boolean = name in extras
    fun getStringExtra(name: String): String? = extras[name] as? String
    fun getIntExtra(name: String, default: Int): Int = extras[name] as? Int ?: default
    fun getLongExtra(name: String, default: Long): Long = extras[name] as? Long ?: default
    fun getBooleanExtra(name: String, default: Boolean): Boolean = extras[name] as? Boolean ?: default
    @Suppress("UNCHECKED_CAST")
    fun getStringArrayListExtra(name: String): ArrayList<String>? = extras[name] as? ArrayList<String>
    fun getStringArrayExtra(name: String): Array<String>? = extras[name] as? Array<String>
    fun getLongArrayExtra(name: String): LongArray? = extras[name] as? LongArray

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
    }
}
