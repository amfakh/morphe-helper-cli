package dev.fakh.morphehelpercli

import dev.fakh.morphehelpercli.core.ApkFetcher
import dev.fakh.morphehelpercli.core.ApkQuery
import dev.fakh.morphehelpercli.core.SOURCE_NAMES
import dev.fakh.morphehelpercli.core.VerificationException
import dev.fakh.morphehelpercli.core.enableDebugLogging
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess

private const val USAGE = """usage: morphe-helper-cli <package> [-s morphelink|apkmirror|apkpure|apkcube|uptodown|aptoide|any] [-v VERSION] [-c VERSION_CODE]
               [-a ABI] [-o DIR] [-j CONNECTIONS] [--url-only] [--browser] [--allow-mismatch] [--policy requested|latest|ask] [--json]
               [--form-factor mobile|tv|wearable|automotive] [--file-type apk|apks|apkm|xapk] [--no-split]
               [--codes N,N] [--device-code N] [--compatible NAME,NAME] [--hint-url URL]...

defaults come from ~/.config/morphe-helper-cli/config.json when it exists, e.g.
  {"sources": ["apkpure", "uptodown"], "abi": "arm64-v8a", "connections": 8, "output": "~/Downloads", "policy": "requested"}
flags override the file; "sources" is the order tried by -s any, and a source left out is never used."""

/** Parses the flags; returns the package name and a flag map. */
private fun parseArgs(args: Array<String>): Pair<String, Map<String, String>> {
    val flags = mutableMapOf<String, String>()
    var pkg: String? = null
    var i = 0
    while (i < args.size) {
        when (val a = args[i]) {
            "--url-only", "--browser", "--allow-mismatch", "--json", "--no-split" -> flags[a.removePrefix("--")] = "1"
            "--hint-url" -> flags["--hint-url"] = listOfNotNull(flags["--hint-url"], args.getOrNull(++i) ?: fail("missing value for $a")).joinToString("\n")
            "-s", "-v", "-c", "-a", "-o", "-j", "--policy", "--form-factor", "--file-type", "--codes", "--device-code", "--compatible" ->
                flags[a] = args.getOrNull(++i) ?: fail("missing value for $a")
            else -> if (a.startsWith("-")) fail("unknown option $a") else pkg = a
        }
        i++
    }
    return (pkg ?: fail("missing package name")) to flags
}

private fun fail(message: String): Nothing {
    System.err.println("morphe-helper-cli: $message\n$USAGE")
    exitProcess(2)
}

/** Encodes [value] (null, string, number, boolean, list, or map) as JSON. */
private fun toJson(value: Any?): String = when (value) {
    null -> "null"
    is String -> buildString {
        append('"')
        for (c in value) when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c < ' ' -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }
    is Map<*, *> -> value.entries.joinToString(",", "{", "}") { toJson(it.key.toString()) + ":" + toJson(it.value) }
    is List<*> -> value.joinToString(",", "[", "]") { toJson(it) }
    else -> value.toString()
}

/** Prints the one JSON object a `--json` run writes to stdout. */
private fun printJson(vararg fields: Pair<String, Any?>) = println(toJson(mapOf(*fields)))

/** Asks [question] on stderr and returns the answer line, empty at end of input. */
private fun ask(question: String): String {
    System.err.print(question)
    System.err.flush()
    return readlnOrNull().orEmpty().trim()
}

/** The user's defaults, or an empty object when there is no config file. */
private fun loadConfig(): JsonObject {
    val file = File(System.getProperty("user.home"), ".config/morphe-helper-cli/config.json")
    if (!file.isFile) return JsonObject()
    return runCatching { JsonParser.parseString(file.readText()).asJsonObject }
        .getOrElse { fail("cannot read ${file.path}: ${it.message}") }
}

/** Opens [url] in the default browser. */
private fun openInBrowser(url: String) {
    val os = System.getProperty("os.name").lowercase()
    val command = when {
        "mac" in os -> listOf("open", url)
        "win" in os -> listOf("rundll32", "url.dll,FileProtocolHandler", url)
        else -> listOf("xdg-open", url)
    }
    ProcessBuilder(command).inheritIO().start()
}

fun main(args: Array<String>) {
    val (pkg, flags) = parseArgs(args)
    if (System.getenv("MORPHE_HELPER_DEBUG") != null) enableDebugLogging()
    val config = loadConfig()
    val configSources = config["sources"]?.asJsonArray?.map { it.asString.lowercase() }
    configSources?.firstOrNull { it !in SOURCE_NAMES }?.let { fail("unknown source $it in config.json") }
    val wanted = flags["-s"]?.lowercase() ?: "any"
    if (wanted != "any" && wanted !in SOURCE_NAMES) fail("unknown source $wanted")
    flags["--form-factor"]?.let { if (it.lowercase() !in listOf("mobile", "tv", "wearable", "automotive")) fail("unknown form factor $it") }
    flags["--file-type"]?.let { if (it.lowercase() !in listOf("apk", "apks", "apkm", "xapk")) fail("unknown file type $it") }
    val interactive = System.console() != null && "json" !in flags
    val policy = (flags["--policy"] ?: config["policy"]?.asString)?.lowercase() ?: "requested"
    if (policy !in listOf("requested", "latest", "ask")) fail("unknown policy $policy")
    val latest = policy == "latest" || (policy == "ask" && flags["-v"] != null && interactive &&
        ask("Fetch the requested version ($pkg ${flags["-v"]}) or the latest one? [R/l] ").startsWith("l", ignoreCase = true))
    val query = ApkQuery(
        packageName = pkg,
        versionName = flags["-v"],
        versionCode = flags["-c"]?.toLongOrNull(),
        abi = flags["-a"] ?: config["abi"]?.asString ?: "arm64-v8a",
        sources = if (wanted == "any") configSources ?: SOURCE_NAMES else listOf(wanted),
        formFactor = flags["--form-factor"],
        fileType = flags["--file-type"],
        allowSplit = "no-split" !in flags,
        versionCodes = flags["--codes"]?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.toSet().orEmpty(),
        deviceVersionCode = flags["--device-code"]?.toLongOrNull(),
        compatibleVersionNames = flags["--compatible"]?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)?.toSet().orEmpty(),
        hintUrls = flags["--hint-url"]?.split('\n').orEmpty(),
        latest = latest,
    )
    val fetcher = ApkFetcher()

    if ("browser" in flags) {
        val links = runBlocking { fetcher.webLinks(query) }
        if (links.isEmpty()) {
            System.err.println("no web page for $pkg on the chosen sources")
            exitProcess(1)
        }
        links.forEach { println("${it.source}: ${it.url}") }
        openInBrowser(links.first().url)
        return
    }
    val json = "json" in flags
    runBlocking {
        val (apk, errors, browserLinks) = fetcher.resolve(query, { source, found ->
            "allow-mismatch" in flags || (interactive && ask("$source has $found, but the build differs from the request. Use it anyway? [y/N] ").startsWith("y", ignoreCase = true))
        }) { if (System.getenv("MORPHE_HELPER_DEBUG") != null) System.err.println(it) }
        if (apk == null) {
            System.err.println(errors.joinToString("\n"))
            browserLinks.forEach { System.err.println("open in a browser: ${it.url}") }
            if (json) printJson("ok" to false, "errors" to errors, "browserLinks" to browserLinks.map { mapOf("source" to it.source, "url" to it.url) })
            exitProcess(1)
        }
        val found = arrayOf("source" to apk.source, "versionName" to apk.versionName, "versionCode" to apk.versionCode, "fileKind" to apk.fileKind, "url" to apk.url)
        System.err.println("${apk.source}: ${apk.versionName ?: "?"} (${apk.versionCode ?: "?"}) ${apk.fileKind}")
        if ("url-only" in flags) {
            if (json) printJson("ok" to true, *found) else println(apk.url)
            return@runBlocking
        }
        var last = 0L
        val target = try {
            fetcher.download(apk, File((flags["-o"] ?: config["output"]?.asString ?: ".").replaceFirst(Regex("^~(?=/|$)"), System.getProperty("user.home"))), flags["-j"]?.toIntOrNull() ?: config["connections"]?.asInt ?: 4) { copied, total ->
                if (System.console() != null && copied - last > 512 * 1024) {
                    last = copied
                    System.err.print("\r${copied / 1_048_576} MB / ${total / 1_048_576} MB   ")
                }
            }
        } catch (e: VerificationException) {
            System.err.println("\nrejected ${apk.source}: ${e.message}")
            if (json) printJson("ok" to false, "errors" to listOf("${apk.source}: ${e.message}"), "browserLinks" to emptyList<Any>())
            exitProcess(1)
        } catch (e: Exception) {
            System.err.println("\ndownload from ${apk.source} failed: ${e.message}")
            if (json) printJson("ok" to false, "errors" to listOf("${apk.source}: ${e.message}"), "browserLinks" to emptyList<Any>())
            exitProcess(1)
        }
        System.err.println()
        if (json) printJson("ok" to true, *found, "path" to target.absolutePath, "size" to target.length()) else println(target.absolutePath)
    }
}
