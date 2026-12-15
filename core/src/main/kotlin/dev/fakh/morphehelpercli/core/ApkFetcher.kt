package dev.fakh.morphehelpercli.core

import dev.rushi.apkdownloadhelper.download.ApkDownloader
import dev.rushi.apkdownloadhelper.gson
import dev.rushi.apkdownloadhelper.sources.ApkCubeParser
import dev.rushi.apkdownloadhelper.sources.ApkMirrorApi
import dev.rushi.apkdownloadhelper.sources.ApkMirrorParser
import dev.rushi.apkdownloadhelper.sources.ApkPureApi
import dev.rushi.apkdownloadhelper.sources.ApkPureParser
import dev.rushi.apkdownloadhelper.sources.ApkSourceParser
import dev.rushi.apkdownloadhelper.sources.AptoideApi
import dev.rushi.apkdownloadhelper.sources.AptoideParser
import dev.rushi.apkdownloadhelper.sources.MorpheLinkParser
import dev.rushi.apkdownloadhelper.sources.MorpheResolver
import dev.rushi.apkdownloadhelper.sources.SourceAppNotFoundException
import dev.rushi.apkdownloadhelper.sources.SplitSearchPass
import dev.rushi.apkdownloadhelper.sources.SplitSearchPlan
import dev.rushi.apkdownloadhelper.download.sourceFailureMessage
import dev.rushi.apkdownloadhelper.ui.model.identityKey
import dev.rushi.apkdownloadhelper.ui.model.DownloadCandidate
import dev.rushi.apkdownloadhelper.ui.model.FastModeFindResult
import dev.rushi.apkdownloadhelper.sources.OkHttpSourceTextFetcher
import dev.rushi.apkdownloadhelper.sources.SourceParserContext
import dev.rushi.apkdownloadhelper.sources.SourceTextFetcher
import dev.rushi.apkdownloadhelper.sources.UptodownMobileApi
import dev.rushi.apkdownloadhelper.sources.UptodownParser
import dev.rushi.apkdownloadhelper.ui.model.CandidateDownloadFile
import dev.rushi.apkdownloadhelper.ui.model.CandidateOption
import dev.rushi.apkdownloadhelper.ui.model.DownloadSource
import dev.rushi.apkdownloadhelper.download.versionNameEquals
import dev.rushi.apkdownloadhelper.ui.model.FormFactor
import dev.rushi.apkdownloadhelper.ui.model.HelperRequest
import dev.rushi.apkdownloadhelper.ui.model.formFactorBlindSources
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File

private const val BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

/** Source names accepted by [ApkFetcher.resolve], in the order they are tried. */
val SOURCE_NAMES: List<String> = listOf("morphelink", "apkmirror", "apkpure", "apkcube", "uptodown", "aptoide")

private val SOURCES_BY_NAME = mapOf(
    "morphelink" to DownloadSource.MORPHE_LINK,
    "apkmirror" to DownloadSource.APK_MIRROR,
    "uptodown" to DownloadSource.UPTODOWN,
    "apkpure" to DownloadSource.APK_PURE,
    "apkcube" to DownloadSource.APK_CUBE,
    "aptoide" to DownloadSource.APTOIDE,
)

/** What to look for. [versionName] and [versionCode] both null means the latest release. */
data class ApkQuery(
    val packageName: String,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val abi: String = "arm64-v8a",
    val sources: List<String> = SOURCE_NAMES,
    /** Device the build is for: mobile, tv, wearable or automotive. Null is a phone build. */
    val formFactor: String? = null,
    /** Preferred file format: apk, apks, apkm or xapk. Null accepts whatever [allowSplit] allows. */
    val fileType: String? = null,
    /** Whether split archives (apks, apkm, xapk) may be returned. */
    val allowSplit: Boolean = true,
    /** Other build codes that are acceptable, in addition to [versionCode]. */
    val versionCodes: Set<Long> = emptySet(),
    /** Build code of the requested version for [abi], tried before the other codes. */
    val deviceVersionCode: Long? = null,
    /** Other version names that are acceptable, in addition to [versionName]. */
    val compatibleVersionNames: Set<String> = emptySet(),
    /** Source pages to start from, such as an APKMirror release URL. */
    val hintUrls: List<String> = emptyList(),
    /** Fast Mode policy "Latest": take the newest release, which must be newer than [versionName] when one is given. */
    val latest: Boolean = false,
)

/** A direct download found on one source. */
class ResolvedApk internal constructor(
    val source: String,
    val versionName: String?,
    val versionCode: Long?,
    val fileKind: String,
    val url: String,
    internal val file: CandidateDownloadFile,
    internal val candidate: DownloadCandidate,
    internal val request: HelperRequest,
    /** The version name matches but the build code differs, and the caller accepted that. */
    val buildMismatch: Boolean = false,
)

/** A source's web page for the request, for opening in a browser. */
data class WebLink(val source: String, val url: String)

/** The first source that had the requested build as a direct download, or the reason each source had none. */
data class ResolveResult(
    val apk: ResolvedApk?,
    val errors: List<String>,
    /** Pages of sources that have the exact build behind a captcha only a browser can pass. */
    val browserLinks: List<WebLink> = emptyList(),
)

/**
 * Finds and downloads APKs through the upstream helper's source parsers.
 */
class ApkFetcher {
    private val userAgent = BROWSER_UA
    private val web = httpClient(userAgent)
    private val apkPureClient = httpClient("APKPure/3.19.39 (Aegon)")
    private val parsers: Map<DownloadSource, ApkSourceParser>

    init {
        val redirectClient = httpClient(userAgent, followRedirects = false)
        val ctx = SourceParserContext(
            fetcher = OkHttpSourceTextFetcher(web, hostGapsMillis = mapOf("www.apkmirror.com" to 2_500L))
                .tolerantForAptoide(),
            apkPureApi = retrofit<ApkPureApi>(apkPureClient, "https://tapi.pureapk.com/"),
            aptoideApi = retrofit<AptoideApi>(web, "https://ws75.aptoide.com/api/7/"),
            uptodownApi = UptodownMobileApi(),
            resolveViaMorphe = { request -> MorpheResolver.resolve(request) },
            apkMirrorApi = retrofit<ApkMirrorApi>(web, "https://www.apkmirror.com/"),
            resolveRedirect = { url ->
                redirectClient.newCall(Request.Builder().url(url).head().build()).execute()
                    .use { it.header("Location") }
            },
        )
        val direct = listOf(
            ApkMirrorParser(ctx), UptodownParser(ctx), ApkPureParser(ctx), ApkCubeParser(ctx), AptoideParser(ctx),
        )
        parsers = (direct + MorpheLinkParser(ctx, direct)).associateBy { it.source }
    }

    /**
     * Fast Mode: checks [ApkQuery.sources] in order for the exact requested build (or the newest one
     * when no version is pinned) and returns the first direct download.
     *
     * A source with the right version name but another build code is used only when [onMismatch]
     * (given the source and what it has) returns true.
     * A source with the exact build behind a captcha is skipped and its page is returned in
     * [ResolveResult.browserLinks]. [onLog] receives one line per step.
     */
    suspend fun resolve(
        query: ApkQuery,
        onMismatch: suspend (source: String, found: String) -> Boolean = { _, _ -> false },
        onLog: (String) -> Unit = {},
    ): ResolveResult {
        val request = helperRequest(query)
        val option = optionFor(query)
        val errors = mutableListOf<String>()
        val browserLinks = mutableListOf<WebLink>()
        // For a TV, watch or car build, sources that can ask for it go first; the rest keep their order behind.
        val blind = request.formFactorBlindSources()
        val ordered = query.sources.sortedBy { SOURCES_BY_NAME[it] in blind }
        // A split request (xapk, apks, apkm) asks every source for a split archive before a plain APK.
        val passes = SplitSearchPlan.passes(request)
        for ((passIndex, pass) in passes.withIndex()) {
            errors.clear()
            if (passIndex > 0) onLog("No split archive in the open sources; retrying for a plain APK.")
            for (name in ordered) {
                val source = SOURCES_BY_NAME[name] ?: error("unknown source $name")
                val parser = parsers[source] ?: continue
                if (SplitSearchPlan.deferSource(source, pass)) {
                    onLog("Fast Mode: ${source.label} deferred until split sources are checked.")
                    continue
                }
                onLog("Fast Mode: checking ${source.label} for ${request.requestedVersionLabel}...")
                var mismatch = false
                val candidate = when (val found = findCandidate(request, source, parser, option, pass)) {
                    is FastModeFindResult.Exact -> found.candidate
                    is FastModeFindResult.VersionMismatch -> {
                        if (!onMismatch(source.label, found.candidate.versionDisplay)) {
                            errors += "${source.label}: has ${found.candidate.versionDisplay}, but the build differs from the request"
                            continue
                        }
                        mismatch = true
                        found.candidate
                    }
                    FastModeFindResult.Deferred -> {
                        onLog("Fast Mode: ${source.label} plain APK deferred until split sources are checked.")
                        continue
                    }
                    FastModeFindResult.None -> {
                        errors += "${source.label}: no exact match"
                        continue
                    }
                    is FastModeFindResult.Failed -> {
                        errors += "${source.label}: ${found.message}"
                        continue
                    }
                }
                if (!candidate.directDownload) {
                    onLog("Fast Mode: ${source.label} has ${candidate.versionDisplay} behind a captcha.")
                    errors += "${source.label}: has ${candidate.versionDisplay} behind a captcha (use --browser)"
                    WebLink(source.label, candidate.captchaUrl ?: candidate.url).let { if (it !in browserLinks) browserLinks += it }
                    continue
                }
                val file = candidate.files.first()
                return ResolveResult(
                    ResolvedApk(source.label, candidate.versionName, candidate.versionCode, candidate.fileKind, file.url, file, candidate, request, mismatch),
                    errors,
                    browserLinks,
                )
            }
        }
        return ResolveResult(null, errors, browserLinks)
    }

    /** The app's `fastModeFindCandidate` minus its UI and negative cache. */
    private suspend fun findCandidate(
        request: HelperRequest,
        source: DownloadSource,
        parser: ApkSourceParser,
        option: CandidateOption,
        pass: SplitSearchPass,
    ): FastModeFindResult {
        val found = try {
            parser.findCandidates(request, option)
        } catch (e: SourceAppNotFoundException) {
            return FastModeFindResult.None
        } catch (e: Exception) {
            return FastModeFindResult.Failed(sourceFailureMessage(source, e))
        }.distinctBy(DownloadCandidate::identityKey)
        if (option == CandidateOption.LATEST) {
            fun List<DownloadCandidate>.latest() = firstOrNull {
                it.directDownload && it.files.isNotEmpty() &&
                    (request.requestsVariantBuild || !it.hasVariantBuildMarker)
            }
            val visible = found.filter { SplitSearchPlan.acceptsCandidate(request, it, pass) }
            visible.latest()?.let { return FastModeFindResult.Exact(it) }
            return if (pass == SplitSearchPass.SPLIT && found.latest() != null) FastModeFindResult.Deferred else FastModeFindResult.None
        }
        val candidates = buildList {
            addAll(found.filter(request::isRequestedMatch))
            if (none { it.option == CandidateOption.REQUESTED }) {
                parser.requestedFallbackCandidate(request)?.let(::add)
            }
        }.distinctBy(DownloadCandidate::identityKey).sortedBy { it.sortIndex }
        // Take the first format in the picker's order (APK before APKM/APKS/XAPK). A split pass
        // drops plain APKs first, so a later source can still supply the archive.
        val stopping = candidates.withIndex().filter { (_, c) ->
            !c.syntheticFallback && !c.opensOnlyWebSearch &&
                ((c.directDownload && c.files.isNotEmpty()) || c.captchaUrl != null) &&
                request.matchesRequestedVersionStrict(c)
        }
        val allowed = stopping.filter { (_, c) -> SplitSearchPlan.acceptsCandidate(request, c, pass) }
        val exact = allowed
            .minWithOrNull(compareBy({ request.fileKindPriority(it.value.fileKind) }, { it.index }))
            ?.value
        if (exact != null) return FastModeFindResult.Exact(exact)
        if (pass == SplitSearchPass.SPLIT && stopping.size != allowed.size) return FastModeFindResult.Deferred
        // Same version name, another build: the app asks the user before using it.
        val mismatch = candidates.firstOrNull { c ->
            SplitSearchPlan.acceptsCandidate(request, c, pass) &&
                c.directDownload && c.files.isNotEmpty() &&
                (request.requestsVariantBuild || !c.hasVariantBuildMarker) &&
                request.requestedVersionName != null && c.versionName != null &&
                c.versionName.versionNameEquals(request.requestedVersionName) &&
                c.versionCode != null &&
                !request.matchesRequestedVersionStrict(c.versionName, c.versionCode)
        }
        return mismatch?.let { FastModeFindResult.VersionMismatch(it) } ?: FastModeFindResult.None
    }

    /** The upstream request for [query]. */
    private fun helperRequest(query: ApkQuery): HelperRequest {
        val formFactor = query.formFactor?.let { wanted ->
            FormFactor.entries.firstOrNull { it.extraValue == wanted.lowercase() } ?: error("unknown form factor $wanted")
        }
        return HelperRequest(
            callerPackage = "morphe-helper-cli",
            packageName = query.packageName,
            appName = query.packageName,
            versionName = query.versionName,
            versionCode = query.versionCode,
            versionCodes = query.versionCodes,
            compatibleVersionNames = setOfNotNull(query.versionName) + query.compatibleVersionNames,
            compatibleVersionCodes = setOfNotNull(query.versionCode) + query.versionCodes,
            supportedAbis = listOf(query.abi),
            requestedFileType = query.fileType,
            allowSplitArchive = query.allowSplit,
            stockInstallRequired = false,
            fallbackWebUrl = "",
            sourceHintUrls = query.hintUrls,
            formFactor = formFactor,
            deviceVersionCode = query.deviceVersionCode,
            // A desktop counts as a phone: a TV, watch or car build always runs on another device.
            runningFormFactor = FormFactor.MOBILE,
        )
    }

    /** A pinned version means the requested build, otherwise the latest one. */
    private fun optionFor(query: ApkQuery) =
        if (!query.latest && (query.versionName != null || query.versionCode != null)) CandidateOption.REQUESTED else CandidateOption.LATEST

    /**
     * Web pages for [query], one per source in order: the page of a candidate that needs a browser,
     * else the source's own search page. Sources with neither are left out.
     */
    suspend fun webLinks(query: ApkQuery): List<WebLink> {
        val request = helperRequest(query)
        return query.sources.mapNotNull { name ->
            val source = SOURCES_BY_NAME[name] ?: error("unknown source $name")
            val parser = parsers[source] ?: return@mapNotNull null
            val candidate = runCatching { parser.findCandidates(request, optionFor(query)) }
                .getOrDefault(emptyList())
                .firstOrNull { !it.directDownload }
            (candidate?.let { it.captchaUrl ?: it.url } ?: parser.searchUrl(query.packageName))
                ?.let { WebLink(source.label, it) }
        }
    }

    /**
     * Downloads [apk] into [dir] (segmented, resumable), verifies it and returns the file.
     * The SHA-256 the source published and the package, variant and version name of the request
     * are always checked; the build code too unless [ResolvedApk.buildMismatch]. A failed check deletes the file
     * and throws [VerificationException]. [onProgress] receives bytes copied and total bytes.
     */
    suspend fun download(
        apk: ResolvedApk,
        dir: File,
        connections: Int = 4,
        onProgress: (copied: Long, total: Long) -> Unit = { _, _ -> },
    ): File {
        dir.mkdirs()
        val target = File(dir, apk.file.fileName)
        ApkDownloader(web, apkPureClient).downloadToFile(apk.file, target, connections, onProgress = onProgress)
        verifyDownloaded(apk.request, apk.candidate, apk.file, target, checkBuild = !apk.buildMismatch)
        return target
    }
}

/** Sends the upstream parsers' log lines to stderr. */
fun enableDebugLogging() {
    android.util.Log.sink = { tag, msg, t -> System.err.println("[$tag] $msg ${t?.message.orEmpty()}") }
    dev.rushi.apkdownloadhelper.storage.AppLog.sink = { level, msg -> System.err.println("[${level.badge}] $msg") }
}

/** An OkHttp client that sends [userAgent]. */
private fun httpClient(userAgent: String, followRedirects: Boolean = true): OkHttpClient =
    OkHttpClient.Builder()
        .followRedirects(followRedirects)
        .followSslRedirects(followRedirects)
        // The app resolves through AdGuard DoH; some ISPs answer the source hosts with their own certificate.
        .dns(dev.rushi.apkdownloadhelper.download.AdGuardDns)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
        }
        .build()

private inline fun <reified T> retrofit(client: OkHttpClient, baseUrl: String): T =
    Retrofit.Builder()
        .client(client)
        .baseUrl(baseUrl)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(T::class.java)

/**
 * Aptoide's web pages now answer 404. Upstream treats that as fatal and drops the build its API
 * already found, so a failed aptoide.com page reads as an empty page and the API result wins.
 */
private fun SourceTextFetcher.tolerantForAptoide(): SourceTextFetcher = SourceTextFetcher { url, referer ->
    try {
        fetchText(url, referer)
    } catch (e: Exception) {
        if (url.substringAfter("://").substringBefore('/').endsWith("aptoide.com")) "" else throw e
    }
}
