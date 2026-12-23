package com.projectgraphite.strata.updates

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val APK = "strata.apk"
private const val MAX_BYTES = 256L * 1024 * 1024
private val digest = Regex("sha256:([0-9a-f]{64})")
private val credit = Regex(" by @\\S+ in https://\\S+")
private val bullet = Regex("^[*-] ")
private val conventional = Regex("^\\w+(\\([^)]*\\))?!?: ")

@Serializable
class GitHubAsset(val name: String, val size: Long = 0, val digest: String? = null, val state: String = "uploaded", @SerialName("browser_download_url") val address: String)

@Serializable
class GitHubRelease(@SerialName("tag_name") val tag: String, val body: String? = null, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<GitHubAsset> = emptyList())

data class Release(val version: String, val notes: List<String>, val size: Long, val sha256: String, val address: String)

fun version(text: String): List<Int>? =
    text.split('.').takeIf { parts -> parts.size == 3 && parts.all { it.length in 1..6 && it.all(Char::isDigit) } }?.map(String::toInt)

fun compareVersions(one: List<Int>, other: List<Int>): Int = one.zip(other).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a.compareTo(b) } ?: 0

fun newestRelease(releases: List<GitHubRelease>, running: String): Release? {
    val current = version(running)?.takeIf { parts -> parts.any { it > 0 } } ?: return null
    return releases.filter { !it.draft && !it.prerelease }.mapNotNull { release ->
        val number = version(release.tag.removePrefix("v")) ?: return@mapNotNull null
        val asset = release.assets.find { it.name == APK && it.state == "uploaded" && it.size in 1..MAX_BYTES } ?: return@mapNotNull null
        val sha256 = digest.matchEntire(asset.digest.orEmpty())?.groupValues?.get(1) ?: return@mapNotNull null
        (number to Release(release.tag.removePrefix("v"), readableNotes(release.body.orEmpty()), asset.size, sha256, asset.address)).takeIf { compareVersions(number, current) > 0 }
    }.maxWithOrNull { one, other -> compareVersions(one.first, other.first) }?.second
}

fun readableNotes(body: String): List<String> =
    body.lines().map(String::trim).filter(bullet::containsMatchIn).map { it.replace(bullet, "").replace(credit, "").replace(conventional, "").replaceFirstChar(Char::uppercase) }

fun copyChecked(input: InputStream, output: OutputStream?, size: Long, sha256: String, progress: (Long) -> Unit): Boolean {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var received = 0L
    while (received < size) {
        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), size - received).toInt())
        if (read == -1) throw IOException("The download stopped after $received of $size bytes")
        hash.update(buffer, 0, read)
        output?.write(buffer, 0, read)
        received += read
        progress(received)
    }
    return hash.digest().joinToString("") { "%02x".format(it) } == sha256
}
