@file:Suppress("unused", "PackageDirectoryMismatch")

package android.os

object Build {
    val SUPPORTED_ABIS: Array<String> = arrayOf("arm64-v8a", "armeabi-v7a")
    const val MODEL: String = "morphe-helper-cli"

    object VERSION {
        var SDK_INT: Int = 34
        var RELEASE: String = "14"
    }

    object VERSION_CODES {
        const val P = 28
        const val TIRAMISU = 33
    }
}
