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

enum class IndianGirlVoicePersona(
    val displayName: String,
    val subtitle: String,
    val geminiVoiceName: String
) {
    AANYA("Aanya", "Warm & Expressive Indian Voice", "Aoede"),
    TARA("Tara", "Clear & Confident Indian Voice", "Kore"),
    MEERA("Meera", "Soft & Gentle Indian Voice", "Leda"),
    DIYA("Diya", "Bright & Cheerful Indian Voice", "Zephyr")
}

data class JarvisUserPreferences(
    val language: AssistantLanguage = AssistantLanguage.HINGLISH,
    val assistantName: String = "JARVIS",
    val userAddressName: String = "Sir",
    val voicePersona: IndianGirlVoicePersona = IndianGirlVoicePersona.AANYA,
    val hdHumanVoiceEnabled: Boolean = true,
    val voiceFeedbackEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val backgroundModeEnabled: Boolean = false,
    val friendlyCompanionMode: Boolean = true,
    val confirmBeforeOutgoingCalls: Boolean = true,
    val conciseReplies: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("preferred_language")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val USER_ADDRESS_NAME = stringPreferencesKey("user_address_name")
        val VOICE_PERSONA = stringPreferencesKey("voice_persona")
        val HD_HUMAN_VOICE = booleanPreferencesKey("hd_human_voice_enabled")
        val VOICE_FEEDBACK = booleanPreferencesKey("voice_feedback_enabled")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val BACKGROUND_MODE = booleanPreferencesKey("background_mode_enabled")
        val FRIENDLY_COMPANION = booleanPreferencesKey("friendly_companion_mode")
        val CONFIRM_CALL = booleanPreferencesKey("confirm_before_call")
        val CONCISE_REPLIES = booleanPreferencesKey("concise_replies")
    }

    val preferencesFlow: Flow<JarvisUserPreferences> = context.jarvisDataStore.data.map { prefs ->
        val lang = prefs[Keys.LANGUAGE]?.let { name ->
            AssistantLanguage.entries.firstOrNull { it.name == name }
        } ?: AssistantLanguage.HINGLISH

        val persona = prefs[Keys.VOICE_PERSONA]?.let { name ->
            IndianGirlVoicePersona.entries.firstOrNull { it.name == name }
        } ?: IndianGirlVoicePersona.AANYA

        JarvisUserPreferences(
            language = lang,
            assistantName = prefs[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() } ?: "JARVIS",
            userAddressName = prefs[Keys.USER_ADDRESS_NAME]?.takeIf { it.isNotBlank() } ?: "Sir",
            voicePersona = persona,
            hdHumanVoiceEnabled = prefs[Keys.HD_HUMAN_VOICE] ?: true,
            voiceFeedbackEnabled = prefs[Keys.VOICE_FEEDBACK] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            backgroundModeEnabled = prefs[Keys.BACKGROUND_MODE] ?: false,
            friendlyCompanionMode = prefs[Keys.FRIENDLY_COMPANION] ?: true,
            confirmBeforeOutgoingCalls = prefs[Keys.CONFIRM_CALL] ?: true,
            conciseReplies = prefs[Keys.CONCISE_REPLIES] ?: true
        )
    }

    suspend fun setLanguage(language: AssistantLanguage) {
        context.jarvisDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setAssistantName(name: String) {
        val clean = name.trim().ifBlank { "JARVIS" }
        context.jarvisDataStore.edit { it[Keys.ASSISTANT_NAME] = clean }
    }

    suspend fun setUserAddressName(name: String) {
        val clean = name.trim().ifBlank { "Sir" }
        context.jarvisDataStore.edit { it[Keys.USER_ADDRESS_NAME] = clean }
    }

    suspend fun setVoicePersona(persona: IndianGirlVoicePersona) {
        context.jarvisDataStore.edit { it[Keys.VOICE_PERSONA] = persona.name }
    }

    suspend fun setHdHumanVoiceEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.HD_HUMAN_VOICE] = enabled }
    }

    suspend fun setVoiceFeedbackEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.VOICE_FEEDBACK] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setBackgroundModeEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BACKGROUND_MODE] = enabled }
    }

    suspend fun setFriendlyCompanionMode(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.FRIENDLY_COMPANION] = enabled }
    }

    suspend fun setConfirmBeforeOutgoingCalls(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_CALL] = enabled }
    }

    suspend fun setConciseReplies(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONCISE_REPLIES] = enabled }
    }
}
