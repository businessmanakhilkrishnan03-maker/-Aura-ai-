package com.aura.assistant.ai

import android.Manifest
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.aura.assistant.AuraNotificationListener
import com.aura.assistant.ReminderWorker
import com.aura.assistant.data.AuraDb
import com.aura.assistant.data.Prefs
import com.aura.assistant.data.TaskEntity
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class ToolDef(
    val name: String,
    val description: String,
    val schema: JSONObject,
    val sensitive: Boolean = false,
    val confirmText: (JSONObject) -> String = { name },
    val run: suspend (JSONObject) -> String
)

class ToolRegistry(
    private val ctx: Context,
    private val db: AuraDb,
    private val prefs: Prefs
) {
    private fun schema(props: List<Triple<String, String, String>>, required: List<String>): JSONObject {
        val p = JSONObject()
        props.forEach { (n, type, desc) ->
            p.put(n, JSONObject().put("type", type).put("description", desc))
        }
        return JSONObject()
            .put("type", "object")
            .put("properties", p)
            .put("required", JSONArray(required))
    }

    private fun launch(i: Intent): String {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(i)
            "ok"
        } catch (e: ActivityNotFoundException) {
            "no app on this phone can handle that request"
        }
    }

    private fun parseMillis(s: String): Long = try {
        OffsetDateTime.parse(s).toInstant().toEpochMilli()
    } catch (e: Exception) {
        LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private val tools: List<ToolDef> = listOf(
        ToolDef(
            "create_task", "Add a to-do item to AURA's task list.",
            schema(
                listOf(
                    Triple("title", "string", "Task title"),
                    Triple("notes", "string", "Optional notes"),
                    Triple("due", "string", "Optional due date-time, ISO-8601 local e.g. 2026-12-07T09:00")
                ), listOf("title")
            )
        ) { i ->
            val due = i.optString("due").takeIf { it.isNotBlank() }?.let { parseMillis(it) }
            val id = db.tasks().insert(TaskEntity(title = i.getString("title"), notes = i.optString("notes"), dueAt = due))
            "Task created with id $id"
        },
        ToolDef("list_tasks", "List all tasks with ids and status.", schema(emptyList(), emptyList())) {
            val all = db.tasks().all()
            if (all.isEmpty()) "No tasks." else all.joinToString("\n") {
                "#${it.id} [${if (it.done) "done" else "open"}] ${it.title}"
            }
        },
        ToolDef(
            "complete_task", "Mark a task as done.",
            schema(listOf(Triple("id", "integer", "Task id from list_tasks")), listOf("id"))
        ) { i ->
            val n = db.tasks().setDone(i.getLong("id"), true)
            if (n > 0) "Task marked done" else "No task with that id"
        },
        ToolDef(
            "set_reminder", "Show a notification reminder after a number of minutes (timing is approximate).",
            schema(
                listOf(
                    Triple("title", "string", "Reminder text"),
                    Triple("minutes_from_now", "integer", "Delay in minutes, at least 1")
                ), listOf("title", "minutes_from_now")
            )
        ) { i ->
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                "Error: notification permission is not granted. Ask the user to enable it in AURA Settings."
            } else {
                val mins = i.getLong("minutes_from_now").coerceAtLeast(1)
                val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(mins, TimeUnit.MINUTES)
                    .setInputData(workDataOf("title" to i.getString("title")))
                    .build()
                WorkManager.getInstance(ctx).enqueue(req)
                "Reminder scheduled in about $mins minute(s). Android may deliver it slightly late to save battery."
            }
        },
        ToolDef(
            "set_alarm", "Set an alarm in the phone's clock app.",
            schema(
                listOf(
                    Triple("hour", "integer", "Hour 0-23"),
                    Triple("minute", "integer", "Minute 0-59"),
                    Triple("label", "string", "Alarm label")
                ), listOf("hour", "minute")
            )
        ) { i ->
            val r = launch(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, i.getInt("hour"))
                    .putExtra(AlarmClock.EXTRA_MINUTES, i.getInt("minute"))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, i.optString("label", "AURA"))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            )
            if (r == "ok") "Alarm request sent to the clock app. Not independently verified; the user can check the Clock app." else "Error: $r"
        },
        ToolDef(
            "set_timer", "Start a countdown timer in the clock app.",
            schema(
                listOf(
                    Triple("seconds", "integer", "Duration in seconds"),
                    Triple("label", "string", "Timer label")
                ), listOf("seconds")
            )
        ) { i ->
            val r = launch(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, i.getInt("seconds"))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, i.optString("label", "AURA"))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            )
            if (r == "ok") "Timer request sent to the clock app." else "Error: $r"
        },
        ToolDef(
            "open_app", "Open an installed app by (part of) its name.",
            schema(listOf(Triple("name", "string", "App name, e.g. Maps")), listOf("name"))
        ) { i ->
            val pm = ctx.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val match = pm.queryIntentActivities(main, 0)
                .firstOrNull { it.loadLabel(pm).toString().contains(i.getString("name"), ignoreCase = true) }
            val intent = match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
            if (match == null || intent == null) "Error: no installed app matches '${i.getString("name")}'"
            else {
                val r = launch(intent)
                if (r == "ok") "Opened ${match.loadLabel(pm)}" else "Error: $r"
            }
        },
        ToolDef(
            "web_search", "Open a web search for the query in the browser (results are shown to the user, not returned to you).",
            schema(listOf(Triple("query", "string", "Search query")), listOf("query"))
        ) { i ->
            val q = i.getString("query")
            var r = launch(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))
            if (r != "ok") r = launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
            if (r == "ok") "Search opened in the browser for the user." else "Error: $r"
        },
        ToolDef(
            "navigate", "Start navigation to a destination in the maps app.",
            schema(listOf(Triple("destination", "string", "Place or address")), listOf("destination"))
        ) { i ->
            val d = Uri.encode(i.getString("destination"))
            var r = launch(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$d")))
            if (r != "ok") r = launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$d")))
            if (r == "ok") "Maps opened for the destination." else "Error: $r"
        },
        ToolDef(
            "add_calendar_event", "Open the calendar's new-event screen pre-filled; the user must tap Save.",
            schema(
                listOf(
                    Triple("title", "string", "Event title"),
                    Triple("start", "string", "ISO-8601 local start, e.g. 2026-12-07T15:00"),
                    Triple("end", "string", "Optional ISO-8601 end; defaults to 1 hour"),
                    Triple("location", "string", "Optional location")
                ), listOf("title", "start")
            )
        ) { i ->
            val start = parseMillis(i.getString("start"))
            val end = i.optString("end").takeIf { it.isNotBlank() }?.let { parseMillis(it) } ?: (start + 3_600_000)
            val r = launch(
                Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
                    .putExtra(CalendarContract.Events.TITLE, i.getString("title"))
                    .putExtra(CalendarContract.Events.EVENT_LOCATION, i.optString("location"))
            )
            if (r == "ok") "Calendar form opened. The event is NOT saved until the user taps Save." else "Error: $r"
        },
        ToolDef(
            "draft_message", "Open the SMS composer with a drafted message. The user must press Send themselves.",
            schema(
                listOf(
                    Triple("phone_number", "string", "Optional recipient number"),
                    Triple("body", "string", "Message text")
                ), listOf("body")
            ),
            sensitive = true,
            confirmText = { "Open the message composer with this draft:\n\"${it.optString("body")}\"" }
        ) { i ->
            val r = launch(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(i.optString("phone_number"))))
                    .putExtra("sms_body", i.getString("body"))
            )
            if (r == "ok") "Composer opened with the draft. It is NOT sent until the user presses Send." else "Error: $r"
        },
        ToolDef(
            "read_notifications", "Read the titles/text of recent notifications from other apps (kept in memory only).",
            schema(emptyList(), emptyList()),
            sensitive = true,
            confirmText = { "Let AURA read your recent notifications from other apps?" }
        ) {
            val enabled = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
            if (!enabled) "Error: Notification access is off. The user can enable it in AURA Settings."
            else AuraNotificationListener.snapshot().ifEmpty { "No notifications captured since access was enabled." }
        },
        ToolDef(
            "remember_preference", "Save a user preference or fact for future conversations.",
            schema(listOf(Triple("text", "string", "What to remember")), listOf("text")),
            sensitive = true,
            confirmText = { "Remember this: \"${it.optString("text")}\"?" }
        ) { i ->
            prefs.addMemory(i.getString("text"))
            "Saved."
        }
    )

    fun specs(): JSONArray = JSONArray().also { arr ->
        tools.forEach {
            arr.put(
                JSONObject().put("name", it.name).put("description", it.description).put("input_schema", it.schema)
            )
        }
    }

    suspend fun execute(name: String, input: JSONObject, confirm: suspend (String) -> Boolean): String {
        val t = tools.find { it.name == name } ?: return "Error: unknown tool $name"
        if (t.sensitive && !confirm(t.confirmText(input))) {
            return "The user declined this action. Do not retry."
        }
        return try {
            t.run(input)
        } catch (e: Exception) {
            "Error: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
