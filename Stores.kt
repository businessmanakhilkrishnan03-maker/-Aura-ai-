package com.aura.assistant.data

import android.content.Context
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray

/** API key lives only in encrypted storage on the device; it is never part of the APK. */
class SecureStore(ctx: Context) {
    private val sp = EncryptedSharedPreferences.create(
        ctx,
        "aura_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(v) = sp.edit { putString("api_key", v.trim()) }
}

/** Non-secret settings and user-approved memories. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("aura_prefs", Context.MODE_PRIVATE)

    var model: String
        get() = sp.getString("model", "claude-sonnet-5-5") ?: "claude-sonnet-5-5"
        set(v) = sp.edit { putString("model", v.trim()) }

    var speakReplies: Boolean
        get() = sp.getBoolean("speak", true)
        set(v) = sp.edit { putBoolean("speak", v) }

    var continuousVoice: Boolean
        get() = sp.getBoolean("continuous", false)
        set(v) = sp.edit { putBoolean("continuous", v) }

    var wakeWord: String
        get() = sp.getString("wake", "hey aura") ?: "hey aura"
        set(v) = sp.edit { putString("wake", v.trim().lowercase()) }

    fun memories(): List<String> {
        val arr = JSONArray(sp.getString("memories", "[]") ?: "[]")
        return List(arr.length()) { arr.getString(it) }
    }

    private fun saveMemories(list: List<String>) =
        sp.edit { putString("memories", JSONArray(list).toString()) }

    fun addMemory(text: String) = saveMemories((memories() + text.trim()).takeLast(50))

    fun removeMemory(index: Int) = saveMemories(memories().toMutableList().also { it.removeAt(index) })
}
