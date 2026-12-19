package com.cooreo.gift.data

import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** The only network client in Gift: it fetches public site metadata after an explicit user action. */
object UpdateClient {
    private const val SITE_BASE = "https://cooreo.github.io/Gift/"
    private const val METADATA_URL = "${SITE_BASE}latest.json"
    private const val FALLBACK_APK = "${SITE_BASE}release/Gift.apk"
    private const val APK_PATH = "/Gift/release/Gift.apk"

    fun fetch(): UpdateInfo {
        val connection = (URL(METADATA_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            instanceFollowRedirects = false
        }
        try {
            if (connection.responseCode !in 200..299) error("Update metadata returned HTTP ${connection.responseCode}.")
            val body = connection.inputStream.use { input ->
                val bytes = input.readBounded(256 * 1024)
                bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            }
            val json = JsonParser.parseString(body).asJsonObject
            val apk = json.get("apk")?.asString?.let(::resolveTrustedDownloadUrl) ?: FALLBACK_APK
            return UpdateInfo(
                version = json.get("version")?.asString?.takeIf(String::isNotBlank) ?: "unknown",
                versionCode = json.get("versionCode")?.asInt ?: 0,
                apk = apk,
                changelog = json.get("changelog")?.asString.orEmpty().take(4_000),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readBounded(limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4_096)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(output.size() + count <= limit) { "Update metadata was too large." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    fun isTrustedDownloadUrl(value: String): Boolean = resolveTrustedDownloadUrl(value) != null

    private fun resolveTrustedDownloadUrl(value: String): String? = try {
        val input = URI(value)
        val uri = if (input.isAbsolute) input else URI(SITE_BASE).resolve(input)
        if (uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("cooreo.github.io", ignoreCase = true) &&
            uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            uri.path == APK_PATH && uri.query == null && uri.fragment == null
        ) uri.toASCIIString() else null
    } catch (_: Exception) {
        null
    }
}
