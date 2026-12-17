package com.saile.sxtream.core.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.MessageDigest

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256Hex: String,
)

data class AppRelease(
    val version: String,
    val notes: String,
    val publishedAt: String,
    val apkAsset: ReleaseAsset?,
    val msiAsset: ReleaseAsset?,
)

/** Consulta e validação estrita de releases oficiais do GitHub (Bruno1991/sXtream) com conferência SHA-256. */
object UpdateValidator {
    const val ALLOWED_DOWNLOAD_PREFIX = "https://github.com/Bruno1991/sXtream/releases/"
    const val CHECK_INTERVAL_MS = 6L * 3_600_000L

    private val SHA256_RE = Regex("""^(?:sha256:)?([a-fA-F0-9]{64})$""")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseRelease(rawJson: String): AppRelease? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val tag = (root["tag_name"] as? JsonPrimitive)?.content?.trim()?.removePrefix("v")?.removePrefix("V").orEmpty()
        if (tag.isEmpty()) return null
        val notes = (root["body"] as? JsonPrimitive)?.content.orEmpty()
        val publishedAt = (root["published_at"] as? JsonPrimitive)?.content.orEmpty()
        val assets = (root["assets"] as? JsonArray).orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.content.orEmpty()
            val url = (obj["browser_download_url"] as? JsonPrimitive)?.content.orEmpty()
            val size = (obj["size"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
            val digest = (obj["digest"] as? JsonPrimitive)?.content.orEmpty()
            val sha = SHA256_RE.matchEntire(digest.trim())?.groupValues?.get(1)?.lowercase() ?: return@mapNotNull null
            if (!url.startsWith(ALLOWED_DOWNLOAD_PREFIX)) return@mapNotNull null
            ReleaseAsset(name = name, downloadUrl = url, sizeBytes = size, sha256Hex = sha)
        }
        return AppRelease(
            version = tag,
            notes = notes,
            publishedAt = publishedAt,
            apkAsset = assets.firstOrNull { it.name == "sXtream.apk" },
            msiAsset = assets.firstOrNull { it.name == "sXtream-pc.msi" },
        )
    }

    /** Retorna true se `candidate` for estritamente maior que `current` (semver major.minor.patch). */
    fun isNewerVersion(current: String, candidate: String): Boolean {
        val c = parseSemver(current)
        val n = parseSemver(candidate)
        for (i in 0..2) {
            if (n[i] != c[i]) return n[i] > c[i]
        }
        return false
    }

    fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean {
        val clean = SHA256_RE.matchEntire(expectedHex.trim())?.groupValues?.get(1)?.lowercase() ?: return false
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(actual.toByteArray(Charsets.US_ASCII), clean.toByteArray(Charsets.US_ASCII))
    }

    private fun parseSemver(v: String): IntArray {
        val parts = v.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.')
        return IntArray(3) { i -> parts.getOrNull(i)?.toIntOrNull() ?: 0 }
    }
}
