package dev.fakh.morphehelpercli.core

import android.content.Context
import dev.rushi.apkdownloadhelper.download.compareVersionNames
import dev.rushi.apkdownloadhelper.download.readDownloadedApkMetadata
import dev.rushi.apkdownloadhelper.download.readSupportedFormFactors
import dev.rushi.apkdownloadhelper.download.versionNameEquals
import dev.rushi.apkdownloadhelper.ui.model.CandidateDownloadFile
import dev.rushi.apkdownloadhelper.ui.model.CandidateOption
import dev.rushi.apkdownloadhelper.ui.model.DownloadCandidate
import dev.rushi.apkdownloadhelper.ui.model.HelperRequest
import java.io.File
import java.security.MessageDigest

/** The downloaded file is not what was asked for. The file has been deleted. */
class VerificationException(message: String) : Exception(message)

/**
 * Checks [file] against the SHA-256 the source published and against the request, as the app does
 * after a download. On any failure the file is deleted and [VerificationException] is thrown.
 *
 * With [checkBuild] a file whose version code is not one of the requested codes is rejected too
 * (Fast Mode's build check); without it only the package, variant and version name are enforced.
 */
internal fun verifyDownloaded(
    request: HelperRequest,
    candidate: DownloadCandidate,
    download: CandidateDownloadFile,
    file: File,
    checkBuild: Boolean,
) {
    fun fail(message: String): Nothing {
        file.delete()
        throw VerificationException(message)
    }

    download.expectedSha256?.lowercase()?.filter { it in '0'..'9' || it in 'a'..'f' }
        ?.takeIf { it.length == 64 }
        ?.let { expected ->
            val actual = sha256Hex(file)
            if (actual != expected) fail("SHA-256 mismatch: expected $expected, got $actual")
        }

    val isArchive = candidate.fileKind.lowercase() in ARCHIVE_KINDS || file.extension.lowercase() in ARCHIVE_KINDS
    val metadata = Context().readDownloadedApkMetadata(
        file = file,
        expectedPackage = request.packageName,
        expectedVersionNames = if (candidate.option == CandidateOption.REQUESTED) request.knownVersionNames else emptyList(),
        expectedVersionCodes = if (candidate.option == CandidateOption.REQUESTED) request.requestedVersionCodes.toList() else emptyList(),
    ) ?: if (isArchive) fail("the file could not be read as an APK") else return

    val problems = buildList {
        if (metadata.packageName != request.packageName) {
            add("package: requested ${request.packageName}, found ${metadata.packageName}")
        }
        if (candidate.hasVariantBuildMarker && !request.requestsVariantBuild) {
            add("variant: the source offered a secondary build Morphe cannot patch")
        }
        val names = request.knownVersionNames
        if (candidate.option == CandidateOption.REQUESTED && names.isNotEmpty() &&
            names.none { metadata.versionName.versionNameEquals(it) }
        ) {
            add("version: requested ${names.joinToString()}, found ${metadata.versionName ?: "unknown"}")
        }
    }
    if (problems.isNotEmpty()) fail("the file does not match the request: ${problems.joinToString("; ")}")

    request.formFactor?.takeIf { it.isNonMobile }?.let { wanted ->
        val supported = readSupportedFormFactors(file)
        if (checkBuild && supported != null && wanted !in supported) {
            fail("the file is for ${supported.joinToString(" / ") { it.label }.ifBlank { "unknown" }}, not a ${wanted.label} build")
        }
    }

    if (checkBuild && candidate.option == CandidateOption.REQUESTED) {
        val codes = request.requestedVersionCodes
        if (codes.isNotEmpty() && metadata.versionCode !in codes) {
            fail("build differs: requested ${codes.joinToString()}, found ${metadata.versionCode}")
        }
    }
    if (checkBuild && candidate.option == CandidateOption.LATEST) {
        val requested = request.requestedVersionName
        val found = metadata.versionName
        if (requested != null && found != null && compareVersionNames(found, requested) <= 0) {
            fail("latest version $found is not newer than requested $requested")
        }
    }
}

private val ARCHIVE_KINDS = setOf("apk", "apks", "apkm", "xapk")

/** Lowercase hex SHA-256 of [file], read as a stream. */
private fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
