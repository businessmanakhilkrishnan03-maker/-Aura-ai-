package com.aura.assistant.ai

import com.aura.assistant.data.AuraDb
import com.aura.assistant.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZonedDateTime

/**
 * Orchestration layer: sends the conversation plus tool definitions to the model,
 * executes requested tools (asking the user first for sensitive ones), feeds results
 * back, and repeats until the model produces a final answer.
 */
class AuraBrain(
    private val db: AuraDb,
    private val client: AnthropicClient,
    private val tools: ToolRegistry,
    private val prefs: Prefs
) {
    private fun system(): String {
        val mem = prefs.memories()
        val memBlock = if (mem.isEmpty()) "None." else mem.joinToString("\n") { "- $it" }
        return """
You are AURA, a personal assistant running on the user's Android phone.
Current date/time: ${ZonedDateTime.now()}.
Replies may be read aloud, so be concise and plain (no markdown).
For multi-step requests, plan briefly, then call tools in sequence and say what you are doing.
Report outcomes accurately: tools that open another app (alarm, calendar, message, maps, search) only hand off to that app; the user still has to confirm there. Say so, and never claim a message was sent or an event saved unless a tool result says so.
Sensitive tools ask the user for confirmation automatically. If the user declines, do not retry; acknowledge it.
If a tool returns an error, explain it and suggest a fix.
User-approved memories:
$memBlock
""".trimIndent()
    }

    suspend fun respond(
        confirm: suspend (String) -> Boolean,
        onStatus: (String) -> Unit,
        log: suspend (String) -> Unit
    ): String {
        val history = db.msgs().last(24).reversed().filter { it.role == "user" || it.role == "assistant" }
        val msgs = JSONArray()
        var started = false
        for (m in history) {
            if (!started && m.role != "user") continue
            started = true
            msgs.put(JSONObject().put("role", m.role).put("content", m.text))
        }

        val allText = mutableListOf<String>()
        repeat(8) {
            onStatus("Thinking…")
            val resp = client.send(system(), msgs, tools.specs())
            val content = resp.getJSONArray("content")
            msgs.put(JSONObject().put("role", "assistant").put("content", content))

            val results = JSONArray()
            for (i in 0 until content.length()) {
                val b = content.getJSONObject(i)
                when (b.getString("type")) {
                    "text" -> b.getString("text").trim().takeIf { it.isNotEmpty() }?.let { allText += it }
                    "tool_use" -> {
                        val name = b.getString("name")
                        onStatus("Running: $name")
                        val out = tools.execute(name, b.getJSONObject("input"), confirm)
                        log("⚙ $name → ${out.take(140)}")
                        results.put(
                            JSONObject()
                                .put("type", "tool_result")
                                .put("tool_use_id", b.getString("id"))
                                .put("content", out)
                        )
                    }
                }
            }
            if (results.length() == 0) {
                return allText.joinToString("\n\n").ifEmpty { "Done." }
            }
            msgs.put(JSONObject().put("role", "user").put("content", results))
        }
        return (allText + "I stopped after too many steps. Please review what was completed above.")
            .joinToString("\n\n")
    }
}
