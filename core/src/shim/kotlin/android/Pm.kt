@file:Suppress("unused", "UNUSED_PARAMETER", "PackageDirectoryMismatch")

package android.content.pm

class ApplicationInfo { val minSdkVersion: Int = 0 }

class PackageInfo {
    val packageName: String = ""
    val versionName: String? = null
    val versionCode: Int = 0
    val longVersionCode: Long = 0L
    val applicationInfo: ApplicationInfo? = null
}

class PackageManager {
    class PackageInfoFlags private constructor() {
        companion object { fun of(flags: Long): PackageInfoFlags = PackageInfoFlags() }
    }

    class FeatureInfo { val name: String? = null }

    val systemAvailableFeatures: Array<FeatureInfo> = emptyArray()
    fun getPackageInfo(packageName: String, flags: Any): Any = throw UnsupportedOperationException()
    fun getPackageInfo(packageName: String, flags: Int): Any = throw UnsupportedOperationException()
    fun getPackageArchiveInfo(path: String, flags: Int): PackageInfo? = null

    companion object { const val GET_META_DATA = 128 }
}
