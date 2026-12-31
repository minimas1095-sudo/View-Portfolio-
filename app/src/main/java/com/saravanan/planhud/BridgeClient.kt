package com.saravanan.planhud

import android.content.Context
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object BridgeClient {

    private const val PREFS_NAME = "plan_hud_prefs"
    private const val KEY_URL = "bridge_url"
    private const val KEY_SECRET = "bridge_secret"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5

    data class Config(val url: String, val secret: String) {
        val isReady: Boolean get() = url.isNotBlank() && secret.isNotBlank()
    }

    data class Result(val ok: Boolean, val payload: String)

    fun loadConfig(context: Context): Config {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return Config(
            url = prefs.getString(KEY_URL, "")?.trim() ?: "",
            secret = prefs.getString(KEY_SECRET, "")?.trim() ?: ""
        )
    }

    fun saveConfig(context: Context, url: String, secret: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_URL, url.trim())
            .putString(KEY_SECRET, secret.trim())
            .apply()
    }

    fun clearConfig(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_URL)
            .remove(KEY_SECRET)
            .apply()
    }

    fun validateUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "Please paste your bridge link."
        if (!trimmed.startsWith("https://")) {
            return "The link must start with https://"
        }
        return null
    }

    fun fetchTasks(config: Config): Result {
        val err = validateUrl(config.url)
        if (err != null) return Result(false, err)
        if (config.secret.isBlank()) return Result(false, "Please enter your secret word.")

        val sep = if (config.url.contains("?")) "&" else "?"
        val encodedKey = URLEncoder.encode(config.secret, "UTF-8")
        val target = "${config.url}${sep}key=$encodedKey"
        return executeWithRedirects(target, method = "GET", bodyJson = null)
    }

    fun postAction(config: Config, payload: JSONObject): Result {
        val err = validateUrl(config.url)
        if (err != null) return Result(false, err)
        if (config.secret.isBlank()) return Result(false, "Please enter your secret word.")

        payload.put("key", config.secret)
        return executeWithRedirects(config.url, method = "POST", bodyJson = payload.toString())
    }

    private fun executeWithRedirects(initialUrl: String, method: String, bodyJson: String?): Result {
        var currentUrl = initialUrl
        var currentMethod = method
        var currentBody = bodyJson

        return try {
            var hops = 0
            while (hops <= MAX_REDIRECTS) {
                val parsedUrl = URL(currentUrl)
                if (!parsedUrl.protocol.equals("https", ignoreCase = true)) {
                    return Result(false, "Blocked unsafe non-HTTPS redirect.")
                }

                val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = currentMethod
                    setRequestProperty("Accept", "application/json, text/plain, */*")
                    if (currentMethod == "POST" && currentBody != null) {
                        doOutput = true
                        setRequestProperty("Content-Type", "text/plain;charset=utf-8")
                        val bytes = currentBody.toByteArray(StandardCharsets.UTF_8)
                        setFixedLengthStreamingMode(bytes.size)
                        outputStream.use { it.write(bytes) }
                    }
                }

                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 || code == 308
                ) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank()) {
                        return Result(false, "Empty redirect from Google.")
                    }
                    currentUrl = URL(parsedUrl, location).toString()
                    // Google Apps Script returns 302 pointing to a one-time GET echo URL.
                    if (code != 307 && code != 308) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    hops++
                    continue
                }

                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = if (stream != null) {
                    BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
                } else {
                    ""
                }
                conn.disconnect()

                val trimmed = text.trim()
                if (trimmed.startsWith("<")) {
                    return Result(
                        false,
                        "Google returned a sign-in or error page. Check that 'Who has access' is set to 'Anyone' and the link ends in /exec."
                    )
                }
                if (code !in 200..299) {
                    return Result(false, "Server returned HTTP $code.")
                }

                return try {
                    val json = JSONObject(trimmed)
                    if (json.optBoolean("ok", false)) {
                        Result(true, trimmed)
                    } else {
                        Result(false, json.optString("error", "Bridge returned an error."))
                    }
                } catch (_: Exception) {
                    Result(false, "Unexpected reply from bridge link.")
                }
            }
            Result(false, "Too many redirects from Google.")
        } catch (_: Exception) {
            Result(false, "Could not reach Google Tasks. Check your internet and bridge link.")
        }
    }
}
