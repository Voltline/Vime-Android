package com.voltline.vime

import com.voltline.vime.update.AppRelease
import com.voltline.vime.update.AppVersion
import com.voltline.vime.update.UpdateSources
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateTest {
    private fun release(tag: String, name: String, build: Int?, prerelease: Boolean, apk: Boolean = true, draft: Boolean = false) =
        JSONObject().put("tag_name", tag).put("name", name).put("prerelease", prerelease).put("draft", draft)
            .put("html_url", "https://github.com/Voltline/Vime-Android/releases/tag/$tag")
            .put("body", (build?.let { "验收构建：$it\r\n\r\n" } ?: "") +
                "## zh-Hans\r\n\r\n- 中文说明 **重点**\r\n\r\n## en-US\r\n\r\n- English notes\r\n\r\n---\r\n\r\n## What's Changed\r\n* x")
            .put("assets", JSONArray().apply {
                if (apk) {
                    put(JSONObject().put("name", "Vime-$tag.apk").put("size", 240_505_781L)
                        .put("digest", "sha256:" + "AB".repeat(32))
                        .put("browser_download_url", "https://github.com/Voltline/Vime-Android/releases/download/$tag/Vime-$tag.apk"))
                    put(JSONObject().put("name", "Vime-$tag.apk.sha256").put("browser_download_url", "https://example.invalid/$tag.sha256"))
                }
            })

    @Test fun versionsOrderStagesBeforeTheRelease() {
        val order = listOf("1.0 alpha 2", "1.0 beta 1", "v1.0-beta.2", "1.0 rc 1", "1.0", "1.0.1", "1.1 beta 1", "2.0")
        order.zipWithNext().forEach { (a, b) -> assertTrue("$a < $b", AppVersion.parse(a) < AppVersion.parse(b)) }
        assertEquals(0, AppVersion.parse("1.0 beta 1").compareTo(AppVersion.parse("v1.0-beta.1")))
        assertEquals("1.0 beta 1", AppVersion.display("Vime Android 1.0 beta 1", "v1.0-beta.1"))
    }

    @Test fun readsAGitHubRelease() {
        val parsed = AppRelease.fromGitHub(release("v1.0-beta.2", "Vime Android 1.0 beta 2", 3, prerelease = true))!!
        assertEquals("1.0 beta 2", parsed.versionName)
        assertEquals(3, parsed.versionCode)
        assertEquals("ab".repeat(32), parsed.sha256)
        assertEquals(240_505_781L, parsed.apkSize)
        assertEquals("- 中文说明 **重点**", parsed.notes("zh-Hans"))
        assertEquals("- English notes", parsed.notes("en"))
        // A language without its own notes falls back to Simplified Chinese, never the changelog.
        assertEquals("- 中文说明 **重点**", parsed.notes("ko"))
        assertNull(AppRelease.fromGitHub(release("v0", "draft", 1, false, draft = true)))
        assertNull(AppRelease.fromGitHub(release("v0", "no apk", 1, false, apk = false)))
    }

    @Test fun picksTheNewestAllowedRelease() {
        val list = JSONArray()
            .put(release("v1.1-beta.1", "Vime Android 1.1 beta 1", 5, prerelease = true))
            .put(release("v1.0", "Vime Android 1.0", 4, prerelease = false))
            .put(release("v1.0-beta.1", "Vime Android 1.0 beta 1", 2, prerelease = true))
        assertEquals("v1.1-beta.1", AppRelease.pick(list, includePrereleases = true, code = 2, name = "1.0 beta 1")?.tag)
        assertEquals("v1.0", AppRelease.pick(list, includePrereleases = false, code = 2, name = "1.0 beta 1")?.tag)
        assertNull(AppRelease.pick(list, includePrereleases = true, code = 5, name = "1.1 beta 1"))
        // Without a build number the version name decides.
        val unnumbered = JSONArray().put(release("v1.0-beta.2", "Vime Android 1.0 beta 2", null, prerelease = true))
        assertEquals("v1.0-beta.2", AppRelease.pick(unnumbered, true, 2, "1.0 beta 1")?.tag)
        assertNull(AppRelease.pick(unnumbered, true, 9, "1.0"))
    }

    /** The keyboard runs inside other apps: it must never reach the network. */
    @Test fun keyboardCodeHasNoNetworkAccess() {
        val root = listOf(File("src/main/java/com/voltline/vime"), File("app/src/main/java/com/voltline/vime")).first { it.isDirectory }
        val network = Regex("""\b(java\.net|javax\.net|okhttp3|HttpURLConnection|android\.net\.http|com\.voltline\.vime\.update)\b""")
        val offenders = listOf("ime", "keyboard", "engine").flatMap { File(root, it).walk().filter { f -> f.extension == "kt" }.toList() }
            .filter { network.containsMatchIn(it.readText()) }
        assertTrue("Network use in keyboard code: $offenders", offenders.isEmpty())
        assertFalse(network.containsMatchIn(File(root, "ime/VimeInputMethodService.kt").readText()))
    }

    @Test fun mirrorsForwardGitHubsOwnUrls() {
        val url = "https://github.com/Voltline/Vime-Android/releases/download/v1.0-beta.3/Vime-Android-1.0-beta-3-arm64-v8a.apk"
        val sources = UpdateSources.of(url)
        assertEquals(url, sources.first())
        assertEquals("https://gh-proxy.com/$url", sources[1])
        assertFalse(UpdateSources.isMirror(url))
        assertTrue(UpdateSources.isMirror(sources[1]))
    }

    @Test fun checksumsMustAgreeAndNameTheFile() {
        val a = "ab".repeat(32)
        val b = "cd".repeat(32)
        assertEquals(a, UpdateSources.parseChecksum("${a.uppercase()}  Vime.apk\n", "Vime.apk"))
        assertEquals(a, UpdateSources.parseChecksum("$a *Vime.apk", "Vime.apk"))
        assertEquals(a, UpdateSources.parseChecksum(a, "Vime.apk"))
        assertNull(UpdateSources.parseChecksum("$a  Other.apk", "Vime.apk"))
        assertNull(UpdateSources.parseChecksum("<html>not found</html>", "Vime.apk"))
        assertEquals(a, UpdateSources.expectedDigest(a, a))
        assertNull("disagreeing hashes install nothing", UpdateSources.expectedDigest(a, b))
        assertEquals(a, UpdateSources.expectedDigest(a, null))
        assertEquals(b, UpdateSources.expectedDigest(null, b))
        assertNull(UpdateSources.expectedDigest(null, null))
    }
}
