package com.example.android_to_ios

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class SendResult(
    val success: Boolean,
    val code: Int,
    val body: String
)

object WxpusherClient {
    private const val ENDPOINT = "https://wxpusher.zjiecode.com/api/send/message"

    fun sendMarkdown(
        appToken: String,
        uids: List<String>,
        summary: String,
        markdown: String,
        url: String = "",
        verifyPayType: Int = 0
    ): SendResult {
        val payload = JSONObject()
            .put("appToken", appToken)
            .put("content", markdown)
            .put("contentType", 3)
            .put("uids", JSONArray(uids))
            .put("verifyPayType", verifyPayType)

        if (summary.isNotBlank()) {
            payload.put("summary", summary)
        }
        if (url.isNotBlank()) {
            payload.put("url", url)
        }

        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }

        return try {
            connection.outputStream.use { stream ->
                stream.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseStream = if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream ?: connection.inputStream
            }
            val body = BufferedReader(InputStreamReader(responseStream, Charsets.UTF_8)).use {
                it.readText()
            }
            SendResult(
                success = statusCode in 200..299 && isApiSuccess(body),
                code = statusCode,
                body = body
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun isApiSuccess(body: String): Boolean {
        return runCatching {
            val json = JSONObject(body)
            json.optInt("code", -1) == 1000 || json.optBoolean("success", false)
        }.getOrDefault(true)
    }
}
