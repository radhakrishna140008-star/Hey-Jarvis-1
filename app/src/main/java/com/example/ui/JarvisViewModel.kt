package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.JarvisAiEngine
import com.example.ai.JarvisAiPlan
import com.example.ai.PlannedAction
import com.example.automation.ActionExecutionResult
import com.example.automation.ContactMatch
import com.example.automation.DeviceController
import com.example.automation.DeviceTelemetry
import com.example.automation.JarvisAccessibilityService
import com.example.data.local.AssistantLanguage
import com.example.data.local.CommandLogEntity
import com.example.data.local.ExecutionStatus
import com.example.data.local.JarvisDatabase
import com.example.data.local.MemoryCategory
import com.example.data.local.MemoryEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SensitiveDataGuard
import com.example.voice.VoiceController
import com.example.voice.VoiceStatus
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
            text = "Yes Sir, JARVIS online. Hinglish, Hindi ya English mein command dijiye.",
            statusBadge = "READY"
        )
    ),
    val processingState: AiProcessingState = AiProcessingState.Idle,
    val pendingConfirmation: PendingConfirmation? = null,
    val telemetry: DeviceTelemetry? = null,
    val voiceStatus: VoiceStatus = VoiceStatus.IDLE,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val statusToast: String? = null
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val db = JarvisDatabase.getInstance(application)
    private val memoryDao = db.memoryDao()
    private val commandLogDao = db.commandLogDao()
    private val prefsRepo = PreferencesRepository(application)
    val deviceController = DeviceController(application)
    private val aiEngine = JarvisAiEngine()

    private val chatHistory = mutableListOf<Content>()

    val userPreferences = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = com.example.data.local.JarvisUserPreferences()
    )

    val memories: StateFlow<List<MemoryEntity>> = memoryDao.observeAllMemories().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val commandLogs: StateFlow<List<CommandLogEntity>> = commandLogDao.observeRecentLogs().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(
        JarvisUiState(telemetry = deviceController.readTelemetry())
    )
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    val voiceController = VoiceController(
        context = application,
        onWakeCommandCaptured = { captured ->
            handleCommand(captured)
        },
        onVoiceError = { err ->
            _uiState.update { it.copy(statusToast = err) }
        }
    )

    init {
        viewModelScope.launch {
            combine(
                voiceController.voiceStatus,
                voiceController.partialTranscript,
                voiceController.rmsLevel,
                JarvisAccessibilityService.isConnected
            ) { status, partial, rms, _ ->
                Triple(status, partial, rms)
            }.collect { (status, partial, rms) ->
                _uiState.update { state ->
                    state.copy(
                        voiceStatus = status,
                        partialTranscript = partial,
                        rmsLevel = rms,
                        telemetry = deviceController.readTelemetry()
                    )
                }
            }
        }

        viewModelScope.launch {
            userPreferences.collect { prefs ->
                voiceController.setLanguage(prefs.language)
            }
        }
    }

    fun refreshTelemetry() {
        _uiState.update { it.copy(telemetry = deviceController.readTelemetry()) }
    }

    fun clearStatusToast() {
        _uiState.update { it.copy(statusToast = null) }
    }

    fun setLanguage(language: AssistantLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            voiceController.setLanguage(language)
            _uiState.update { it.copy(statusToast = "Primary language switched to ${language.displayName}, Sir.") }
        }
    }

    fun setVoiceFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setVoiceFeedbackEnabled(enabled)
            if (!enabled) voiceController.stopSpeaking()
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setWakeWordEnabled(enabled)
            voiceController.setWakeStandby(enabled)
        }
    }

    fun setConfirmBeforeCalls(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setConfirmBeforeOutgoingCalls(enabled) }
    }

    fun setConciseReplies(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setConciseReplies(enabled) }
    }

    fun saveManualMemory(category: MemoryCategory, title: String, contentText: String) {
        if (contentText.isBlank()) return
        if (SensitiveDataGuard.isSensitive(title) || SensitiveDataGuard.isSensitive(contentText)) {
            _uiState.update {
                it.copy(statusToast = "Security block: Passwords, OTPs, PINs, or banking data cannot be saved.")
            }
            return
        }
        viewModelScope.launch {
            memoryDao.insertMemory(
                MemoryEntity(
                    category = category.name,
                    title = title.ifBlank { category.label },
                    content = contentText.trim()
                )
            )
            _uiState.update { it.copy(statusToast = "Saved to JARVIS Memory, Sir.") }
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            memoryDao.deleteMemoryById(id)
            _uiState.update { it.copy(statusToast = "Memory entry removed, Sir.") }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryDao.clearAllMemories()
            _uiState.update { it.copy(statusToast = "All saved preferences cleared, Sir.") }
        }
    }

    fun handleCommand(rawInput: String) {
        val command = rawInput.trim()
        if (command.isBlank()) return

        // Check quick voice confirmation when a PendingConfirmation is active
        val pending = _uiState.value.pendingConfirmation
        if (pending != null) {
            val lower = command.lowercase()
            if (lower in listOf("yes", "confirm", "haan", "han", "ok", "okay", "bhej do", "send", "kar do", "yes sir")) {
                confirmPendingAction()
                return
            }
            if (lower in listOf("no", "cancel", "mat bhejo", "ruko", "stop", "nahi")) {
                cancelPendingAction()
                return
            }
        }

        // Fast wake-only greeting without unnecessary latency
        if (command.lowercase() in listOf("jarvis", "hey jarvis", "ok jarvis", "hi jarvis")) {
            val greet = "Yes Sir, how can I help you?"
            appendMessage(isUser = true, text = command)
            appendMessage(isUser = false, text = greet, statusBadge = "ACTIVE")
            voiceController.speak(greet, userPreferences.value.voiceFeedbackEnabled)
            return
        }

        appendMessage(isUser = true, text = command)
        _uiState.update { it.copy(processingState = AiProcessingState.Thinking) }

        viewModelScope.launch {
            try {
                val prefs = userPreferences.value
                val telemetry = deviceController.readTelemetry()
                val savedMemories = memoryDao.getAllMemoriesOnce()

                val plan = aiEngine.planCommand(
                    utterance = command,
                    history = chatHistory.toList(),
                    preferredLanguage = prefs.language,
                    conciseReplies = prefs.conciseReplies,
                    telemetry = telemetry,
                    memories = savedMemories
                )

                chatHistory.add(content("user") { text(command) })
                chatHistory.add(content("model") { text(plan.reply) })
                if (chatHistory.size > 16) {
                    chatHistory.removeAt(0)
                    chatHistory.removeAt(0)
                }

                processAiPlan(command, plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI planning timed out", e)
                val msg = "Sir, AI response timed out. Please check your connection and try again."
                _uiState.update { it.copy(processingState = AiProcessingState.Error(msg)) }
                appendMessage(isUser = false, text = msg, statusBadge = "TIMEOUT", isError = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI planning failed", e)
                val errMsg = e.localizedMessage ?: "AI planning failed."
                _uiState.update { it.copy(processingState = AiProcessingState.Error(errMsg)) }
                appendMessage(
                    isUser = false,
                    text = "Sir, I encountered an AI error: $errMsg",
                    statusBadge = "ERROR",
                    isError = true
                )
            }
        }
    }

    private suspend fun processAiPlan(originalCommand: String, plan: JarvisAiPlan) {
        _uiState.update { it.copy(processingState = AiProcessingState.Idle) }

        if (plan.safetyBlocked || SensitiveDataGuard.isSensitive(originalCommand) &&
            plan.steps.any { it.actionType == "SAVE_MEMORY" }
        ) {
            val blockMsg = plan.reply.ifBlank {
                "Sir, for your security I cannot store passwords, OTPs, PINs, or banking credentials."
            }
            appendMessage(isUser = false, text = blockMsg, statusBadge = "BLOCKED")
            voiceController.speak(blockMsg, userPreferences.value.voiceFeedbackEnabled)
            logCommand(originalCommand, blockMsg, "Security filter triggered", ExecutionStatus.BLOCKED)
            return
        }

        // Check whether any step requires user confirmation before execution
        val sensitiveStep = plan.steps.firstOrNull { step ->
            when (step.actionType) {
                "SEND_WHATSAPP_MESSAGE" -> true
                "CALL_CONTACT" -> userPreferences.value.confirmBeforeOutgoingCalls
                "INSTAGRAM_ACTION" -> step.target.lowercase() in listOf("like", "comments")
                "CAPCUT_ACTION" -> step.target.lowercase() in listOf("delete_clip", "export")
                else -> false
            }
        }

        if (plan.clarificationNeeded) {
            val msgTarget = plan.steps.firstOrNull { it.actionType == "PREPARE_MESSAGE" }?.target
            val contacts = if (!msgTarget.isNullOrBlank()) deviceController.findContactsByName(msgTarget) else emptyList()
            val replyText = if (contacts.isNotEmpty() && !msgTarget.isNullOrBlank()) {
                "Sir, ${contacts.first().displayName} has been found. What message should I send?"
            } else {
                plan.reply
            }
            appendMessage(isUser = false, text = replyText, statusBadge = "CLARIFY")
            voiceController.speak(replyText, userPreferences.value.voiceFeedbackEnabled)
            return
        }

        if (plan.requiresConfirmation || sensitiveStep != null) {
            val contactName = sensitiveStep?.target.orEmpty()
            val matchedContacts = if (sensitiveStep?.actionType in listOf("SEND_WHATSAPP_MESSAGE", "CALL_CONTACT") &&
                contactName.isNotBlank()
            ) {
                deviceController.findContactsByName(contactName)
            } else emptyList()

            val summary = buildConfirmationSummary(plan, sensitiveStep, matchedContacts)
            _uiState.update {
                it.copy(
                    pendingConfirmation = PendingConfirmation(
                        summary = summary,
                        originalCommand = originalCommand,
                        steps = plan.steps,
                        matchedContacts = matchedContacts,
                        selectedContact = matchedContacts.firstOrNull(),
                        requiresContactChoice = matchedContacts.size > 1,
                        draftMessage = sensitiveStep?.queryOrText.orEmpty()
                    )
                )
            }
            appendMessage(isUser = false, text = summary, statusBadge = "CONFIRM")
            voiceController.speak(summary, userPreferences.value.voiceFeedbackEnabled)
            logCommand(originalCommand, summary, plan.steps.joinToString(" -> ") { it.actionType }, ExecutionStatus.AWAITING_CONFIRMATION)
            return
        }

        // Execute non-sensitive / read / navigation / launch steps sequentially
        executeStepsAndReport(originalCommand, plan.reply, plan.steps)
    }

    private fun buildConfirmationSummary(
        plan: JarvisAiPlan,
        sensitiveStep: PlannedAction?,
        contacts: List<ContactMatch>
    ): String {
        if (plan.confirmationSummary.isNotBlank() && contacts.size <= 1) {
            val contactHint = contacts.firstOrNull()?.let { " (${it.displayName}: ${it.phoneNumber})" }.orEmpty()
            return "${plan.confirmationSummary}$contactHint"
        }
        return when (sensitiveStep?.actionType) {
            "SEND_WHATSAPP_MESSAGE" -> {
                val who = contacts.firstOrNull()?.let { "${it.displayName} (${it.phoneNumber})" }
                    ?: sensitiveStep.target.ifBlank { "selected contact" }
                "Sir, ready to send WhatsApp message to $who: \"${sensitiveStep.queryOrText}\". Please confirm."
            }
            "CALL_CONTACT" -> {
                if (contacts.size > 1) {
                    "Sir, multiple contacts matched '${sensitiveStep.target}'. Please choose the exact contact below to call."
                } else {
                    val who = contacts.firstOrNull()?.let { "${it.displayName} (${it.phoneNumber})" }
                        ?: sensitiveStep.target
                    "Sir, please confirm calling $who."
                }
            }
            "CAPCUT_ACTION" -> "Sir, please confirm CapCut '${sensitiveStep.target}' action to protect your original project."
            else -> plan.confirmationSummary.ifBlank { plan.reply }
        }
    }

    fun selectPendingContact(contact: ContactMatch) {
        _uiState.update { state ->
            state.copy(
                pendingConfirmation = state.pendingConfirmation?.copy(selectedContact = contact)
            )
        }
    }

    fun updatePendingDraftMessage(text: String) {
        _uiState.update { state ->
            state.copy(
                pendingConfirmation = state.pendingConfirmation?.copy(draftMessage = text)
            )
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }

        viewModelScope.launch {
            val adjustedSteps = pending.steps.map { step ->
                when (step.actionType) {
                    "SEND_WHATSAPP_MESSAGE" -> step.copy(
                        target = pending.selectedContact?.displayName ?: step.target,
                        queryOrText = pending.draftMessage.ifBlank { step.queryOrText }
                    )
                    "CALL_CONTACT" -> step.copy(
                        target = pending.selectedContact?.displayName ?: step.target
                    )
                    else -> step
                }
            }
            executeStepsAndReport(
                originalCommand = pending.originalCommand,
                aiReply = "Confirmed, Sir. Executing now.",
                steps = adjustedSteps,
                overrideContact = pending.selectedContact
            )
        }
    }

    fun cancelPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        val reply = "Understood, Sir. Action cancelled."
        appendMessage(isUser = false, text = reply, statusBadge = "CANCELLED")
        voiceController.speak(reply, userPreferences.value.voiceFeedbackEnabled)
        viewModelScope.launch {
            logCommand(pending.originalCommand, reply, "Cancelled by user", ExecutionStatus.BLOCKED)
        }
    }

    private suspend fun executeStepsAndReport(
        originalCommand: String,
        aiReply: String,
        steps: List<PlannedAction>,
        overrideContact: ContactMatch? = null
    ) {
        if (steps.isEmpty() || steps.all { it.actionType == "NONE" }) {
            appendMessage(isUser = false, text = aiReply, statusBadge = "INFO")
            voiceController.speak(aiReply, userPreferences.value.voiceFeedbackEnabled)
            logCommand(originalCommand, aiReply, "Conversational reply", ExecutionStatus.SUCCESS)
            return
        }

        val outcomes = mutableListOf<ActionExecutionResult>()
        for (step in steps) {
            if (step.actionType == "NONE") continue
            val result = executeSingleStep(step, overrideContact)
            outcomes.add(result)
        }

        val anyFailed = outcomes.any { !it.success }
        val allFailed = outcomes.isNotEmpty() && outcomes.all { !it.success }

        val finalReply = when {
            allFailed -> outcomes.first().detail
            anyFailed -> "$aiReply (${outcomes.count { it.success }}/${outcomes.size} steps succeeded; ${outcomes.first { !it.success }.detail})"
            outcomes.size == 1 && outcomes.first().detail.isNotBlank() -> outcomes.first().detail
            else -> aiReply
        }

        val badge = when {
            allFailed -> if (outcomes.any { it.guidanceSteps.isNotEmpty() }) "GUIDE" else "FAILED"
            anyFailed -> "PARTIAL"
            else -> "DONE"
        }

        val status = when {
            allFailed -> if (outcomes.any { it.guidanceSteps.isNotEmpty() }) ExecutionStatus.GUIDANCE_ONLY else ExecutionStatus.FAILED
            anyFailed -> ExecutionStatus.PARTIAL
            else -> ExecutionStatus.SUCCESS
        }

        appendMessage(
            isUser = false,
            text = finalReply,
            statusBadge = badge,
            stepOutcomes = outcomes,
            isError = allFailed && outcomes.none { it.guidanceSteps.isNotEmpty() }
        )
        voiceController.speak(finalReply, userPreferences.value.voiceFeedbackEnabled)
        refreshTelemetry()
        logCommand(
            originalCommand,
            finalReply,
            steps.joinToString(" -> ") { "${it.actionType}(${it.target})" },
            status
        )
    }

    private suspend fun executeSingleStep(
        step: PlannedAction,
        overrideContact: ContactMatch?
    ): ActionExecutionResult {
        return when (step.actionType) {
            "OPEN_APP" -> deviceController.openApp(step.target)
            "HOME_SCREEN" -> deviceController.performGlobalAction("home")
            "NAVIGATE_BACK" -> deviceController.performGlobalAction("back")
            "RECENTS" -> deviceController.performGlobalAction("recents")
            "NOTIFICATIONS" -> deviceController.performGlobalAction("notifications")
            "LOCK_SCREEN" -> deviceController.performGlobalAction("lock")
            "SCROLL_SCREEN" -> deviceController.scrollScreen(step.target.ifBlank { "down" })
            "TAP_ELEMENT" -> deviceController.tapElement(step.target)
            "TYPE_TEXT" -> deviceController.typeTextIntoFocused(step.queryOrText)
            "SET_BRIGHTNESS" -> deviceController.setBrightnessPercent(if (step.intValue >= 0) step.intValue else 50)
            "SET_VOLUME" -> deviceController.setMediaVolumePercent(if (step.intValue >= 0) step.intValue else 60)
            "ADJUST_VOLUME" -> deviceController.adjustVolumeDirection(step.intValue >= 0)
            "TOGGLE_FLASHLIGHT" -> {
                val enable = when (step.target.lowercase()) {
                    "on", "true", "enable" -> true
                    "off", "false", "disable" -> false
                    else -> null
                }
                deviceController.toggleFlashlight(enable)
            }
            "OPEN_SETTINGS" -> deviceController.openSystemSettings(step.target.ifBlank { "main" })
            "MEDIA_CONTROL" -> deviceController.controlMediaPlayback(step.target.ifBlank { "toggle" })
            "SET_ALARM" -> {
                val hhmm = if (step.intValue in 0..2359) step.intValue else 700
                deviceController.setAlarm(hhmm / 100, hhmm % 100, step.queryOrText)
            }
            "SET_TIMER" -> deviceController.setTimer(if (step.intValue > 0) step.intValue else 5, step.queryOrText)
            "OPEN_CALL_LOG" -> deviceController.openCallHistory()
            "CALL_CONTACT" -> {
                val contact = overrideContact ?: deviceController.findContactsByName(step.target).firstOrNull()
                if (contact != null) {
                    deviceController.placeCall(contact.phoneNumber, contact.displayName)
                } else if (step.target.any { it.isDigit() }) {
                    deviceController.placeCall(step.target, step.target)
                } else {
                    ActionExecutionResult(
                        success = false,
                        detail = "Sir, I couldn't find '${step.target}' in your contacts (or Contacts permission is not granted).",
                        needsPermission = if (!deviceController.hasPermission(android.Manifest.permission.READ_CONTACTS)) {
                            android.Manifest.permission.READ_CONTACTS
                        } else null
                    )
                }
            }
            "SEND_WHATSAPP_MESSAGE" -> {
                val contact = overrideContact ?: deviceController.findContactsByName(step.target).firstOrNull()
                deviceController.sendWhatsAppMessage(
                    phoneNumber = contact?.phoneNumber,
                    contactName = contact?.displayName ?: step.target.ifBlank { "Contact" },
                    message = step.queryOrText
                )
            }
            "INSTAGRAM_ACTION" -> deviceController.executeInstagramAction(step.target, step.queryOrText)
            "YOUTUBE_SEARCH" -> deviceController.searchYouTube(step.queryOrText.ifBlank { step.target })
            "CAPCUT_ACTION" -> deviceController.executeCapCutAction(step.target, step.queryOrText)
            "SAVE_MEMORY" -> {
                val contentToSave = step.queryOrText.ifBlank { step.target }
                if (SensitiveDataGuard.isSensitive(contentToSave)) {
                    ActionExecutionResult(false, "Blocked saving sensitive credential information.")
                } else {
                    val cat = MemoryCategory.entries.firstOrNull { it.name == step.memoryCategory } ?: MemoryCategory.GENERAL
                    memoryDao.insertMemory(
                        MemoryEntity(
                            category = cat.name,
                            title = step.target.ifBlank { cat.label },
                            content = contentToSave
                        )
                    )
                    ActionExecutionResult(true, "Remembered in ${cat.label}: \"$contentToSave\", Sir.")
                }
            }
            "RECALL_MEMORY" -> {
                val all = memoryDao.getAllMemoriesOnce()
                if (all.isEmpty()) {
                    ActionExecutionResult(true, "Sir, you haven't saved any personal preferences yet.")
                } else {
                    val summary = all.take(5).joinToString("; ") { "${it.title}: ${it.content}" }
                    ActionExecutionResult(true, "Sir, here is what you asked me to remember: $summary")
                }
            }
            "DELETE_MEMORY" -> {
                val all = memoryDao.getAllMemoriesOnce()
                val query = step.queryOrText.ifBlank { step.target }.lowercase()
                val match = all.firstOrNull {
                    it.title.lowercase().contains(query) || it.content.lowercase().contains(query)
                }
                if (match != null) {
                    memoryDao.deleteMemoryById(match.id)
                    ActionExecutionResult(true, "Deleted memory '${match.title}', Sir.")
                } else {
                    ActionExecutionResult(false, "Sir, I could not find a saved memory matching '$query'.")
                }
            }
            else -> ActionExecutionResult(false, "Unsupported action: ${step.actionType}")
        }
    }

    private fun appendMessage(
        isUser: Boolean,
        text: String,
        statusBadge: String? = null,
        stepOutcomes: List<ActionExecutionResult> = emptyList(),
        isError: Boolean = false
    ) {
        _uiState.update { state ->
            state.copy(
                conversation = state.conversation + ConversationEntry(
                    isUser = isUser,
                    text = text,
                    statusBadge = statusBadge,
                    stepOutcomes = stepOutcomes,
                    isError = isError
                )
            )
        }
    }

    private suspend fun logCommand(
        utterance: String,
        reply: String,
        stepsSummary: String,
        status: ExecutionStatus
    ) {
        commandLogDao.insertLog(
            CommandLogEntity(
                userUtterance = utterance,
                jarvisReply = reply,
                stepsSummary = stepsSummary,
                status = status.name
            )
        )
    }

    override fun onCleared() {
        super.onCleared()
        voiceController.release()
    }

    companion object {
        private const val TAG = "JarvisViewModel"
    }
}
