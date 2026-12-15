@file:Suppress("unused", "UNUSED_PARAMETER", "PackageDirectoryMismatch")

// Minimal JVM stand-ins for the android.* classes that upstream's download and
// source code touches. Anything that would need a real device throws.
package android.util

object Log {
    var sink: (String, String, Throwable?) -> Unit = { _, _, _ -> }
    fun d(tag: String, msg: String): Int { sink(tag, msg, null); return 0 }
    fun i(tag: String, msg: String): Int { sink(tag, msg, null); return 0 }
    fun i(tag: String, msg: String, t: Throwable?): Int { sink(tag, msg, t); return 0 }
    fun w(tag: String, msg: String): Int { sink(tag, msg, null); return 0 }
    fun w(tag: String, msg: String, t: Throwable?): Int { sink(tag, msg, t); return 0 }
    fun w(tag: String, t: Throwable?): Int { sink(tag, "", t); return 0 }
    fun e(tag: String, msg: String): Int { sink(tag, msg, null); return 0 }
    fun e(tag: String, msg: String, t: Throwable?): Int { sink(tag, msg, t); return 0 }
}
