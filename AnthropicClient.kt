package com.aura.assistant.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class AnthropicClient(
    private val keyProvider: () -> String,
    private val modelProvider: () -> String
) {
    private val http = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun send(system: String, messages: JSONArray, tools: JSONArray): JSONObject =
        withContext(Dispatchers.IO) {
            val key = keyProvider()
            if (key.isBlank()) throw IOException("No API key set. Add one in Settings.")
            val body = JSONObject()
                .put("model", modelProvider())
                .put("max_tokens", 1024)
                .put("system", system)
                .put("messages", messages)
            if (tools.length() > 0) body.put("tools", tools)

            val req = Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .header("x-api-key", key)
                .header("anthropic-version", "2023-06-01")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            http.newCall(req).execute().use { r ->
                val s = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    val msg = try {
                        JSONObject(s).getJSONObject("error").getString("message")
                    } catch (e: Exception) {
                        s.take(200)
                    }
                    throw IOException("API error ${r.code}: $msg")
                }
                JSONObject(s)
            }
        }

    /** Minimal connectivity check used by Settings. */
    suspend fun ping(): String {
        val msgs = JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with the single word: ok"))
        val resp = send("You are a connectivity test.", msgs, JSONArray())
        return resp.getJSONArray("content").getJSONObject(0).optString("text", "(no text)")
    }
}
