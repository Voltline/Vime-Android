package com.voltline.vime.update

import org.json.JSONArray
import org.json.JSONObject

/** A published build the app could update to, read from GitHub Releases.
 *  Pure parsing, no I/O, so the JVM tests cover it. */
internal data class AppRelease(
    val tag: String,
    val versionName: String,
    /** The release notes' "验收构建：N" line; null when a release leaves it out. */
    val versionCode: Int?,
    val prerelease: Boolean,
    val page: String,
    val apkUrl: String,
    val apkSize: Long,
    /** Lowercase hex, from the asset's digest or the .sha256 file beside it. */
    val sha256: String?,
    val sha256Url: String?,
    val body: String,
) {
    /** The notes for one language: the body's "## <code>" part, else the first one. */
    fun notes(language: String): String {
        val parts = sections()
        val wanted = when (language) { "en" -> listOf("en-US", "en"); else -> listOf(language) }
        return wanted.firstNotNullOfOrNull { parts[it] } ?: parts["zh-Hans"] ?: parts.values.firstOrNull() ?: ""
    }

    private fun sections(): Map<String, String> {
        val text = body.replace("\r\n", "\n").substringBefore("\n---")
        val result = linkedMapOf<String, String>()
        val heading = Regex("^## +(\\S+) *$", RegexOption.MULTILINE)
        val marks = heading.findAll(text).toList()
        marks.forEachIndexed { index, mark ->
            val end = marks.getOrNull(index + 1)?.range?.first ?: text.length
            result[mark.groupValues[1]] = text.substring(mark.range.last + 1, end).trim()
        }
        return result
    }

    /** Newer than the build that is running. */
    fun isNewerThan(code: Int, name: String): Boolean =
        versionCode?.let { it > code } ?: (AppVersion.parse(versionName) > AppVersion.parse(name))

    companion object {
        private val build = Regex("验收构建[：:]\\s*(\\d+)")

        /** One entry of GET /repos/{owner}/{repo}/releases; null for drafts
         *  and releases with no arm64 APK. */
        fun fromGitHub(json: JSONObject): AppRelease? {
            if (json.optBoolean("draft")) return null
            val assets = json.optJSONArray("assets") ?: JSONArray()
            val all = List(assets.length()) { assets.getJSONObject(it) }
            val apk = all.firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
            val digest = apk.optString("digest").removePrefix("sha256:").lowercase().takeIf { it.matches(Regex("[0-9a-f]{64}")) }
            val checksum = all.firstOrNull { it.optString("name") == apk.optString("name") + ".sha256" }
            val tag = json.getString("tag_name")
            val body = json.optString("body")
            return AppRelease(
                tag = tag,
                versionName = json.optString("name").ifBlank { tag }.let { AppVersion.display(it, tag) },
                versionCode = build.find(body)?.groupValues?.get(1)?.toIntOrNull(),
                prerelease = json.optBoolean("prerelease"),
                page = json.optString("html_url"),
                apkUrl = apk.getString("browser_download_url"),
                apkSize = apk.optLong("size"),
                sha256 = digest,
                sha256Url = checksum?.optString("browser_download_url"),
                body = body,
            )
        }

        /** The newest release to offer, or null when the running build is current. */
        fun pick(list: JSONArray, includePrereleases: Boolean, code: Int, name: String): AppRelease? =
            List(list.length()) { fromGitHub(list.getJSONObject(it)) }.filterNotNull()
                .filter { includePrereleases || !it.prerelease }
                .filter { it.isNewerThan(code, name) }
                .maxWithOrNull(compareBy<AppRelease>({ it.versionCode ?: -1 }, { AppVersion.parse(it.versionName) }))
    }
}

/** "1.0 beta 1", "v1.0-beta.1", "1.2.3": numbers, then a stage (beta before
 *  rc before the release) and its number. */
internal data class AppVersion(val parts: List<Int>) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val c = (parts.getOrElse(i) { 0 }).compareTo(other.parts.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    companion object {
        private val pattern = Regex("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:[\\s._-]*(alpha|beta|rc|a|b)[\\s._-]*(\\d+)?)?", RegexOption.IGNORE_CASE)

        fun parse(text: String): AppVersion {
            val m = pattern.find(text) ?: return AppVersion(emptyList())
            val (major, minor, patch, stage, number) = m.destructured
            val rank = when (stage.lowercase()) { "alpha", "a" -> 0; "beta", "b" -> 1; "rc" -> 2; else -> 3 }
            return AppVersion(listOf(major.toInt(), minor.toIntOrNull() ?: 0, patch.toIntOrNull() ?: 0, rank, number.toIntOrNull() ?: 0))
        }

        /** "Vime Android 1.0 beta 1" → "1.0 beta 1"; falls back to the tag. */
        fun display(name: String, tag: String): String {
            val m = pattern.find(name) ?: return tag.removePrefix("v")
            return name.substring(m.range).trim()
        }
    }
}

/** Where the release list and files can come from: GitHub itself, then a
 *  mirror that forwards GitHub's own URLs (for places where GitHub is hard
 *  to reach). A file is always checked against the SHA-256 the release list
 *  gives, never against anything the host serving the file says. */
internal object UpdateSources {
    val mirrors = listOf("https://gh-proxy.com/")

    /** `url` first, then each mirror's copy of it. */
    fun of(url: String): List<String> = listOf(url) + mirrors.map { it + url }

    fun isMirror(url: String) = mirrors.any { url.startsWith(it) }

    /** The hash in a `.sha256` file ("<hex>  <name>"), only when it names `file` (or nothing). */
    fun parseChecksum(text: String, file: String): String? {
        val line = text.trim().lineSequence().firstOrNull()?.trim() ?: return null
        val parts = line.split(Regex("\\s+"), limit = 2)
        val hash = parts[0].lowercase().takeIf { it.matches(Regex("[0-9a-f]{64}")) } ?: return null
        val name = parts.getOrNull(1)?.trim()?.removePrefix("*")
        return hash.takeIf { name.isNullOrEmpty() || name == file }
    }

    /** The SHA-256 to check against: the release's asset digest and its
     *  `.sha256` file must agree when both are known; null when they
     *  disagree or neither is known, and then nothing is installed. */
    fun expectedDigest(assetDigest: String?, checksumFile: String?): String? = when {
        assetDigest != null && checksumFile != null -> assetDigest.takeIf { it == checksumFile }
        else -> assetDigest ?: checksumFile
    }
}
