package com.aura.assistant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.ai.AnthropicClient
import com.aura.assistant.ai.AuraBrain
import com.aura.assistant.ai.ToolRegistry
import com.aura.assistant.data.AuraDb
import com.aura.assistant.data.MessageEntity
import com.aura.assistant.data.Prefs
import com.aura.assistant.data.SecureStore
import com.aura.assistant.data.TaskEntity
import com.aura.assistant.voice.Speaker
import com.aura.assistant.voice.VoiceInput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Mode { IDLE, LISTENING, THINKING, SPEAKING }

class ConfirmRequest(val description: String, val deferred: CompletableDeferred<Boolean>)

class AuraViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AuraDb.get(app)
    val prefs = Prefs(app)
    private val secure = SecureStore(app)
    private val client = AnthropicClient({ secure.apiKey }, { prefs.model })
    private val brain = AuraBrain(db, client, ToolRegistry(app, db, prefs), prefs)

    val messages: StateFlow<List<MessageEntity>> =
        db.msgs().observe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tasks: StateFlow<List<TaskEntity>> =
        db.tasks().observe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val mode = MutableStateFlow(Mode.IDLE)
    val level = MutableStateFlow(0f)
    val partial = MutableStateFlow("")
    val status = MutableStateFlow("")
    val notice = MutableStateFlow<String?>(null)
    val confirm = MutableStateFlow<ConfirmRequest?>(null)
    val memories = MutableStateFlow(prefs.memories())
    val hasKey = MutableStateFlow(secure.apiKey.isNotBlank())

    private val speaker = Speaker(app)
    private val voice = VoiceInput(
        app,
        partialCb = { partial.value = it },
        resultCb = { text ->
            partial.value = ""
            send(text, fromVoice = true)
        },
        levelCb = { level.value = it },
        failCb = { msg ->
            partial.value = ""
            mode.value = Mode.IDLE
            notice.value = msg
            AuraListenService.resume()
        }
    )

    fun send(text: String, fromVoice: Boolean = false) {
        val t = text.trim()
        if (t.isEmpty() || mode.value == Mode.THINKING) return
        viewModelScope.launch {
            db.msgs().insert(MessageEntity(role = "user", text = t))
            mode.value = Mode.THINKING
            val reply = try {
                brain.respond(
                    confirm = { desc ->
                        val d = CompletableDeferred<Boolean>()
                        confirm.value = ConfirmRequest(desc, d)
                        val ok = d.await()
                        confirm.value = null
                        ok
                    },
                    onStatus = { status.value = it },
                    log = { db.msgs().insert(MessageEntity(role = "tool", text = it)) }
                )
            } catch (e: Exception) {
                "Sorry, that failed: ${e.message ?: e.javaClass.simpleName}"
            }
            status.value = ""
            db.msgs().insert(MessageEntity(role = "assistant", text = reply))

            if (prefs.speakReplies) {
                mode.value = Mode.SPEAKING
                val started = speaker.speak(reply) {
                    viewModelScope.launch {
                        mode.value = Mode.IDLE
                        if (prefs.continuousVoice && fromVoice) toggleListening() else AuraListenService.resume()
                    }
                }
                if (!started) {
                    mode.value = Mode.IDLE
                    AuraListenService.resume()
                }
            } else {
                mode.value = Mode.IDLE
                AuraListenService.resume()
            }
        }
    }

    fun answerConfirm(ok: Boolean) {
        confirm.value?.deferred?.complete(ok)
    }

    /** Caller must have verified RECORD_AUDIO permission. */
    fun toggleListening() {
        if (mode.value == Mode.LISTENING) {
            voice.stop()
            return
        }
        if (mode.value == Mode.THINKING) return
        speaker.stop()
        AuraListenService.pause()
        partial.value = ""
        mode.value = Mode.LISTENING
        voice.start()
    }

    fun addTask(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { db.tasks().insert(TaskEntity(title = title.trim())) }
    }

    fun toggleTask(t: TaskEntity) {
        viewModelScope.launch { db.tasks().setDone(t.id, !t.done) }
    }

    fun deleteTask(t: TaskEntity) {
        viewModelScope.launch { db.tasks().delete(t.id) }
    }

    fun clearHistory() {
        viewModelScope.launch { db.msgs().clear() }
    }

    fun removeMemory(i: Int) {
        prefs.removeMemory(i)
        memories.value = prefs.memories()
    }

    fun saveKey(k: String) {
        secure.apiKey = k
        hasKey.value = secure.apiKey.isNotBlank()
        notice.value = if (hasKey.value) "API key saved securely on this device." else "API key removed."
    }

    fun saveModel(m: String) {
        if (m.isNotBlank()) prefs.model = m
    }

    fun testConnection() {
        viewModelScope.launch {
            notice.value = "Testing connection…"
            notice.value = try {
                "Connected. Model replied: ${client.ping().take(40)}"
            } catch (e: Exception) {
                "Connection failed: ${e.message}"
            }
        }
    }

    override fun onCleared() {
        voice.destroy()
        speaker.shutdown()
        super.onCleared()
    }
}
