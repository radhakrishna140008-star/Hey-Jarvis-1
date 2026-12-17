package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jarvis_preferences"
)

enum class AssistantLanguage(val displayName: String, val localeTag: String) {
    HINGLISH("Hinglish", "en-IN"),
    ENGLISH("English", "en-IN"),
    HINDI("Hindi", "hi-IN")
}

data class JarvisUserPreferences(
    val language: AssistantLanguage = AssistantLanguage.HINGLISH,
    val voiceFeedbackEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val confirmBeforeOutgoingCalls: Boolean = true,
    val conciseReplies: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("preferred_language")
        val VOICE_FEEDBACK = booleanPreferencesKey("voice_feedback_enabled")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val CONFIRM_CALL = booleanPreferencesKey("confirm_before_call")
        val CONCISE_REPLIES = booleanPreferencesKey("concise_replies")
    }

    val preferencesFlow: Flow<JarvisUserPreferences> = context.jarvisDataStore.data.map { prefs ->
        val lang = prefs[Keys.LANGUAGE]?.let { name ->
            AssistantLanguage.entries.firstOrNull { it.name == name }
        } ?: AssistantLanguage.HINGLISH

        JarvisUserPreferences(
            language = lang,
            voiceFeedbackEnabled = prefs[Keys.VOICE_FEEDBACK] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            confirmBeforeOutgoingCalls = prefs[Keys.CONFIRM_CALL] ?: true,
            conciseReplies = prefs[Keys.CONCISE_REPLIES] ?: true
        )
    }

    suspend fun setLanguage(language: AssistantLanguage) {
        context.jarvisDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setVoiceFeedbackEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.VOICE_FEEDBACK] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setConfirmBeforeOutgoingCalls(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_CALL] = enabled }
    }

    suspend fun setConciseReplies(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONCISE_REPLIES] = enabled }
    }
}
