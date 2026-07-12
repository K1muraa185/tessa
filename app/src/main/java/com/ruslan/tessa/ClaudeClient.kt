package com.ruslan.tessa

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Мозок: виклик Claude Messages API з памʼяттю розмови та веб-пошуком. */
object ClaudeClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    // Памʼять поточної розмови.
    private var history = JSONArray()

    fun reset() {
        history = JSONArray()
    }

    /** Надсилає репліку користувача, повертає текст відповіді у cb(text, error). */
    fun send(apiKey: String, system: String, userText: String, cb: (String?, String?) -> Unit) {
        Thread {
            try {
                history.put(JSONObject().put("role", "user").put("content", userText))

                val tool = JSONObject()
                    .put("type", "web_search_20260209")
                    .put("name", "web_search")
                    .put("max_uses", 3)

                val body = JSONObject()
                    .put("model", "claude-opus-4-8")
                    .put("max_tokens", 1024)
                    .put("system", system)
                    .put("tools", JSONArray().put(tool))
                    .put("messages", history)

                val req = Request.Builder()
                    .url("https://api.anthropic.com/v1/messages")
                    .addHeader("x-api-key", apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val s = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) {
                        popLastUser()
                        cb(null, "HTTP ${resp.code}: $s")
                        return@use
                    }
                    val json = JSONObject(s)
                    val content = json.optJSONArray("content") ?: JSONArray()
                    val sb = StringBuilder()
                    for (i in 0 until content.length()) {
                        val b = content.getJSONObject(i)
                        if (b.optString("type") == "text") sb.append(b.optString("text"))
                    }
                    val text = sb.toString().trim()
                    history.put(JSONObject().put("role", "assistant").put("content", text))
                    // Обмежуємо памʼять, щоб не роздувати запити.
                    while (history.length() > 20) history.remove(0)
                    cb(text, null)
                }
            } catch (e: Exception) {
                popLastUser()
                cb(null, e.message ?: "невідома помилка")
            }
        }.start()
    }

    private fun popLastUser() {
        val n = history.length()
        if (n > 0) {
            val last = history.optJSONObject(n - 1)
            if (last?.optString("role") == "user") history.remove(n - 1)
        }
    }
}
