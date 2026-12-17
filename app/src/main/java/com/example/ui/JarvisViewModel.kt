package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.JarvisAssistantRuntime
import com.example.ai.PlannedAction
import com.example.automation.ActionExecutionResult
import com.example.automation.ContactMatch
import com.example.automation.DeviceController
import com.example.automation.DeviceTelemetry
import com.example.data.local.AssistantLanguage
import com.example.data.local.CommandLogEntity
import com.example.data.local.IndianGirlVoicePersona
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.MemoryCategory
import com.example.data.local.MemoryEntity
import com.example.voice.VoiceController
import com.example.voice.VoiceStatus
import kotlinx.coroutines.flow.StateFlow

data class ConversationEntry(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val statusBadge: String? = null,
    val stepOutcomes: List<ActionExecutionResult> = emptyList(),
    val isError: Boolean = false
)

data class PendingConfirmation(
    val summary: String,
    val originalCommand: String,
    val steps: List<PlannedAction>,
    val matchedContacts: List<ContactMatch> = emptyList(),
    val selectedContact: ContactMatch? = null,
    val requiresContactChoice: Boolean = false,
    val draftMessage: String = ""
)

sealed interface AiProcessingState {
    data object Idle : AiProcessingState
    data object Thinking : AiProcessingState
    data class Error(val message: String) : AiProcessingState
}

data class JarvisUiState(
    val conversation: List<ConversationEntry> = listOf(
        ConversationEntry(
            isUser = false,
            text = "Namaste! Main aapki dost aur AI assistant hoon. Aap mujhse apni feelings share kar sakte hain ya koi bhi command de sakte hain!",
            statusBadge = "READY"
        )
    ),
    val processingState: AiProcessingState = AiProcessingState.Idle,
    val pendingConfirmation: PendingConfirmation? = null,
    val telemetry: DeviceTelemetry? = null,
    val voiceStatus: VoiceStatus = VoiceStatus.IDLE,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val detectedFeeling: String = "neutral",
    val isBackgroundRunning: Boolean = false,
    val statusToast: String? = null
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val runtime = JarvisAssistantRuntime.getInstance(application)

    val deviceController: DeviceController get() = runtime.deviceController
    val voiceController: VoiceController get() = runtime.voiceController
    val userPreferences: StateFlow<JarvisUserPreferences> get() = runtime.userPreferences
    val memories: StateFlow<List<MemoryEntity>> get() = runtime.memories
    val commandLogs: StateFlow<List<CommandLogEntity>> get() = runtime.commandLogs
    val uiState: StateFlow<JarvisUiState> get() = runtime.uiState

    init {
        runtime.restoreBackgroundServiceIfEnabled()
    }

    fun refreshTelemetry() = runtime.refreshTelemetry()
    fun clearStatusToast() = runtime.clearStatusToast()
    fun setLanguage(language: AssistantLanguage) = runtime.setLanguage(language)
    fun setAssistantName(name: String) = runtime.setAssistantName(name)
    fun setUserAddressName(name: String) = runtime.setUserAddressName(name)
    fun setVoicePersona(persona: IndianGirlVoicePersona) = runtime.setVoicePersona(persona)
    fun setHdHumanVoiceEnabled(enabled: Boolean) = runtime.setHdHumanVoiceEnabled(enabled)
    fun setFriendlyCompanionMode(enabled: Boolean) = runtime.setFriendlyCompanionMode(enabled)
    fun setBackgroundModeEnabled(enabled: Boolean) = runtime.setBackgroundModeEnabled(enabled)
    fun previewVoiceSample() = runtime.previewVoiceSample()
    fun setVoiceFeedbackEnabled(enabled: Boolean) = runtime.setVoiceFeedbackEnabled(enabled)
    fun setWakeWordEnabled(enabled: Boolean) = runtime.setWakeWordEnabled(enabled)
    fun setConfirmBeforeCalls(enabled: Boolean) = runtime.setConfirmBeforeCalls(enabled)
    fun setConciseReplies(enabled: Boolean) = runtime.setConciseReplies(enabled)
    fun saveManualMemory(category: MemoryCategory, title: String, contentText: String) =
        runtime.saveManualMemory(category, title, contentText)
    fun deleteMemory(id: Long) = runtime.deleteMemory(id)
    fun clearAllMemories() = runtime.clearAllMemories()
    fun handleCommand(rawInput: String) = runtime.handleCommand(rawInput)
    fun selectPendingContact(contact: ContactMatch) = runtime.selectPendingContact(contact)
    fun updatePendingDraftMessage(text: String) = runtime.updatePendingDraftMessage(text)
    fun confirmPendingAction() = runtime.confirmPendingAction()
    fun cancelPendingAction() = runtime.cancelPendingAction()
}
