@file:Suppress("unused", "UNUSED_PARAMETER")

package dev.rushi.apkdownloadhelper.storage

internal var adGuardDnsEnabled = true

internal enum class LogLevel(val badge: String) {
    Info("I"),
    Warning("W"),
    Error("E")
}

/** Upstream keeps a UI log list; the CLI forwards to a sink instead. */
internal object AppLog {
    @Volatile
    var sink: (LogLevel, String) -> Unit = { _, _ -> }

    fun record(level: LogLevel, message: String) = sink(level, message)
}
