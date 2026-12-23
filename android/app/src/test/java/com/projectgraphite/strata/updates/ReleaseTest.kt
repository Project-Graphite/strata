package com.projectgraphite.strata.updates

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    private fun apk(name: String = "strata.apk", digest: String? = "sha256:${"a".repeat(64)}", size: Long = 10, state: String = "uploaded") = GitHubAsset(name, size, digest, state, "https://github.com/$name")

    private fun release(tag: String, vararg assets: GitHubAsset, draft: Boolean = false, prerelease: Boolean = false) = GitHubRelease(tag, "", draft, prerelease, assets.toList())

    @Test
    fun `the highest version with an apk wins, whatever the order`() {
        val releases = listOf(release("v2.9.0", apk()), release("v2.11.0"), release("v2.10.0", apk()), release("v1.9.9", apk()))
        assertEquals("2.10.0", newestRelease(releases, "2.0.0")?.version)
    }

    @Test
    fun `drafts, previews, other files and unverifiable files are passed over`() {
        val unusable = listOf(
            release("v3.0.0", apk(), draft = true),
            release("v3.0.0", apk(), prerelease = true),
            release("v3.0.0", apk(name = "strata.zip")),
            release("v3.0.0", apk(digest = null)),
            release("v3.0.0", apk(digest = "sha512:abc")),
            release("v3.0.0", apk(size = 0)),
            release("v3.0.0", apk(state = "starter")),
            release("nightly", apk()),
        )
        assertNull(newestRelease(unusable, "2.0.0"))
    }

    @Test
    fun `the same or an older version is not an update`() {
        assertNull(newestRelease(listOf(release("v2.0.0", apk()), release("v1.5.0", apk())), "2.0.0"))
    }

    @Test
    fun `a development build is never offered a release`() {
        assertNull(newestRelease(listOf(release("v2.0.0", apk())), "0.0.0"))
    }

    @Test
    fun `release notes read as sentences`() {
        val body = "## What's Changed\n* feat(nav): one navigation tree by @someone in https://github.com/o/r/pull/282\n- Fix the clock\n\n**Full Changelog**: https://github.com/o/r/compare/v1...v2"
        assertEquals(listOf("One navigation tree", "Fix the clock"), readableNotes(body))
    }

    @Test
    fun `a download is accepted only with the promised contents`() {
        val content = "strata".toByteArray()
        val sha256 = java.security.MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
        val copied = ByteArrayOutputStream()
        assertTrue(copyChecked(ByteArrayInputStream(content), copied, content.size.toLong(), sha256) {})
        assertArrayEquals(content, copied.toByteArray())
        assertFalse(copyChecked(ByteArrayInputStream(content), null, content.size.toLong(), "0".repeat(64)) {})
        assertThrows(IOException::class.java) { copyChecked(ByteArrayInputStream(content), null, content.size + 1L, sha256) {} }
    }
}
