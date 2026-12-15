@file:Suppress("unused")

package dev.rushi.apkdownloadhelper

import com.google.gson.Gson

// Constants and singletons upstream keeps in MainActivity.kt.
internal const val TAG = "ApkDownloadHelper"
internal val DOWNLOAD_FILE_KIND_ORDER = listOf("apk", "apkm", "apks", "xapk")
internal val DOWNLOAD_FILE_KIND_SET = DOWNLOAD_FILE_KIND_ORDER.toSet()
internal val SPLIT_ARCHIVE_FILE_KINDS = setOf("apkm", "apks", "xapk")
internal val DOWNLOAD_FILE_KIND_REGEX = Regex("""apkm|apks|xapk|apk""", RegexOption.IGNORE_CASE)
internal val gson = Gson()

// Upstream keeps these in DownloadService.kt, together with the Android service.
internal data class PendingDownloadResult(
    val uri: String,
    val fileName: String,
    val packageName: String,
    val versionName: String?,
    val sourceName: String,
    val requestPackage: String,
    val callerPackage: String,
    val formFactor: String? = null,
    val formFactorMismatch: Boolean = false
)

internal object DownloadJobManager {
    @Volatile
    var currentEpoch: Long = 0L
}
