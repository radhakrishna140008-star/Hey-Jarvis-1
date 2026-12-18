package com.example

import android.Manifest
import android.content.Context
import android.util.Log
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
import com.example.data.local.IndianGirlVoicePersona
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.MemoryCategory
import com.example.data.local.MemoryEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SensitiveDataGuard
import com.example.service.JarvisBackgroundService
import com.example.ui.AiProcessingState
import com.example.ui.ConversationEntry
import com.example.ui.JarvisUiState
import com.example.ui.PendingConfirmation
import com.example.voice.VoiceController
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Process-scoped assistant coordinator shared by [com.example.ui.JarvisViewModel]
 * and [JarvisBackgroundService] so voice recognition, empathetic conversation,
 * and device control continue seamlessly when the app runs in the background.
 */
class JarvisAssistantRuntime private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val db = JarvisDatabase.getInstance(appContext)
    private val memoryDao = db.memoryDao()
    private val commandLogDao = db.commandLogDao()
    private val prefsRepo = PreferencesRepository(appContext)
    val deviceController = DeviceController(appContext)
    private val aiEngine = JarvisAiEngine(appContext)

    private val chatHistory = mutableListOf<Content>()

    val userPreferences: StateFlow<JarvisUserPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = runtimeScope,
        started = SharingStarted.Eagerly,
        initialValue = JarvisUserPreferences()
    )

    val memories: StateFlow<List<MemoryEntity>> = memoryDao.observeAllMemories().stateIn(
        scope = runtimeScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val commandLogs: StateFlow<List<CommandLogEntity>> = commandLogDao.observeRecentLogs().stateIn(
        scope = runtimeScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _isBackgroundServiceRunning = MutableStateFlow(false)
    val isBackgroundServiceRunning: StateFlow<Boolean> = _isBackgroundServiceRunning.asStateFlow()

    private val _uiState = MutableStateFlow(
        JarvisUiState(telemetry = deviceController.readTelemetry())
    )
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    val voiceController = VoiceController(
        context = appContext,
        onWakeCommandCaptured = { captured ->
            handleCommand(captured)
        },
        onVoiceError = { err ->
            _uiState.update { it.copy(statusToast = err) }
        }
    )

    init {
        runtimeScope.launch {
            combine(
                voiceController.voiceStatus,
                voiceController.partialTranscript,
                voiceController.rmsLevel,
                JarvisAccessibilityService.isConnected,
                _isBackgroundServiceRunning
            ) { status, partial, rms, _, bgRunning ->
                VoiceAndServiceSnapshot(status, partial, rms, bgRunning)
            }.collect { snap ->
                _uiState.update { state ->
                    state.copy(
                        voiceStatus = snap.status,
                        partialTranscript = snap.partial,
                        rmsLevel = snap.rms,
                        isBackgroundRunning = snap.bgRunning,
                        telemetry = deviceController.readTelemetry()
                    )
                }
            }
        }

        runtimeScope.launch {
            userPreferences.collect { prefs ->
                voiceController.updateVoiceSettings(
                    language = prefs.language,
                    persona = prefs.voicePersona,
                    assistantName = prefs.assistantName
                )
            }
        }
    }

    private data class VoiceAndServiceSnapshot(
        val status: com.example.voice.VoiceStatus,
        val partial: String,
        val rms: Float,
        val bgRunning: Boolean
    )

    fun markBackgroundServiceRunning(running: Boolean) {
        _isBackgroundServiceRunning.value = running
    }

    fun restoreBackgroundServiceIfEnabled() {
        val prefs = userPreferences.value
        if (prefs.backgroundModeEnabled &&
            deviceController.hasPermission(Manifest.permission.RECORD_AUDIO) &&
            !_isBackgroundServiceRunning.value
        ) {
            JarvisBackgroundService.start(appContext)
        }
    }

    private fun callerName(): String = userPreferences.value.userAddressName.ifBlank { "Sir" }
    private fun botName(): String = userPreferences.value.assistantName.ifBlank { "JARVIS" }

    private fun speakIfEnabled(text: String) {
        val prefs = userPreferences.value
        voiceController.speak(
            text = text,
            enabled = prefs.voiceFeedbackEnabled,
            useHdHumanVoice = prefs.hdHumanVoiceEnabled
        )
    }

    fun refreshTelemetry() {
        _uiState.update { it.copy(telemetry = deviceController.readTelemetry()) }
    }

    fun clearStatusToast() {
        _uiState.update { it.copy(statusToast = null) }
    }

    fun setLanguage(language: AssistantLanguage) {
        runtimeScope.launch {
            prefsRepo.setLanguage(language)
            _uiState.update { it.copy(statusToast = "Language switched to ${language.displayName}, ${callerName()}.") }
        }
    }

    fun setAssistantName(name: String) {
        runtimeScope.launch {
            prefsRepo.setAssistantName(name)
            _uiState.update { it.copy(statusToast = "Assistant name updated to ${name.trim().ifBlank { "JARVIS" }}.") }
        }
    }

    fun setUserAddressName(name: String) {
        runtimeScope.launch {
            val clean = name.trim().ifBlank { "Sir" }
            prefsRepo.setUserAddressName(clean)
            _uiState.update { it.copy(statusToast = "I will call you $clean from now on!") }
        }
    }

    fun setVoicePersona(persona: IndianGirlVoicePersona) {
        runtimeScope.launch {
            prefsRepo.setVoicePersona(persona)
            _uiState.update { it.copy(statusToast = "Voice changed to ${persona.displayName} (${persona.subtitle}).") }
        }
    }

    fun setHdHumanVoiceEnabled(enabled: Boolean) {
        runtimeScope.launch {
            prefsRepo.setHdHumanVoiceEnabled(enabled)
            _uiState.update {
                it.copy(
                    statusToast = if (enabled) "Pure Human Indian Voice (HD) enabled." else "Fast Device Voice enabled."
                )
            }
        }
    }

    fun setFriendlyCompanionMode(enabled: Boolean) {
        runtimeScope.launch {
            prefsRepo.setFriendlyCompanionMode(enabled)
            _uiState.update {
                it.copy(
                    statusToast = if (enabled) {
                        "Friendly & Emotional Companion mode active, ${callerName()}!"
                    } else {
                        "Standard assistant mode active."
                    }
                )
            }
        }
    }

    fun setBackgroundModeEnabled(enabled: Boolean) {
        runtimeScope.launch {
            if (enabled) {
                if (!deviceController.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                    _uiState.update {
                        it.copy(statusToast = "Microphone permission is needed to run in background.")
                    }
                    return@launch
                }
                prefsRepo.setBackgroundModeEnabled(true)
                prefsRepo.setWakeWordEnabled(true)
                JarvisBackgroundService.start(appContext)
                _uiState.update {
                    it.copy(statusToast = "${botName()} is now active in the background, ${callerName()}!")
                }
            } else {
                prefsRepo.setBackgroundModeEnabled(false)
                JarvisBackgroundService.stop(appContext)
                voiceController.setWakeStandby(false)
                prefsRepo.setWakeWordEnabled(false)
                _uiState.update {
                    it.copy(statusToast = "Background mode stopped.")
                }
            }
        }
    }

    fun previewVoiceSample() {
        val prefs = userPreferences.value
        val sample = when (prefs.language) {
            AssistantLanguage.HINDI -> "नमस्ते ${prefs.userAddressName}, मैं ${prefs.assistantName} हूँ। आज आपका मूड कैसा है? बताइए, मैं आपकी क्या मदद करूँ?"
            AssistantLanguage.ENGLISH -> "Hey ${prefs.userAddressName}, I'm ${prefs.assistantName}. How are you feeling today? I'm right here with you!"
            AssistantLanguage.HINGLISH -> "Hey ${prefs.userAddressName}, main ${prefs.assistantName} bol rahi hoon! Aaj kaisa feel kar rahe hain? Bataiye kya help karoon?"
        }
        speakIfEnabled(sample)
    }

    fun setVoiceFeedbackEnabled(enabled: Boolean) {
        runtimeScope.launch {
            prefsRepo.setVoiceFeedbackEnabled(enabled)
            if (!enabled) voiceController.stopSpeaking()
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        runtimeScope.launch {
            prefsRepo.setWakeWordEnabled(enabled)
            voiceController.setWakeStandby(enabled)
            if (!enabled && userPreferences.value.backgroundModeEnabled) {
                prefsRepo.setBackgroundModeEnabled(false)
                JarvisBackgroundService.stop(appContext)
            }
        }
    }

    fun setConfirmBeforeCalls(enabled: Boolean) {
        runtimeScope.launch { prefsRepo.setConfirmBeforeOutgoingCalls(enabled) }
    }

    fun setConciseReplies(enabled: Boolean) {
        runtimeScope.launch { prefsRepo.setConciseReplies(enabled) }
    }

    fun saveManualMemory(category: MemoryCategory, title: String, contentText: String) {
        if (contentText.isBlank()) return
        if (SensitiveDataGuard.isSensitive(title) || SensitiveDataGuard.isSensitive(contentText)) {
            _uiState.update {
                it.copy(statusToast = "Security block: Passwords, OTPs, PINs, or banking data cannot be saved.")
            }
            return
        }
        runtimeScope.launch {
            memoryDao.insertMemory(
                MemoryEntity(
                    category = category.name,
                    title = title.ifBlank { category.label },
                    content = contentText.trim()
                )
            )
            _uiState.update { it.copy(statusToast = "Saved to Memory, ${callerName()}.") }
        }
    }

    fun deleteMemory(id: Long) {
        runtimeScope.launch {
            memoryDao.deleteMemoryById(id)
            _uiState.update { it.copy(statusToast = "Memory entry removed, ${callerName()}.") }
        }
    }

    fun clearAllMemories() {
        runtimeScope.launch {
            memoryDao.clearAllMemories()
            _uiState.update { it.copy(statusToast = "All saved preferences cleared, ${callerName()}.") }
        }
    }

    fun handleCommand(rawInput: String) {
        val command = rawInput.trim()
        if (command.isBlank()) return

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

        val wakeLower = command.lowercase()
        val botLower = botName().lowercase()
        if (wakeLower in listOf("jarvis", "hey jarvis", "ok jarvis", "hi jarvis", botLower, "hey $botLower", "hi $botLower")) {
            val greet = "Haan ${callerName()}, main yahin hoon! Bataiye aaj kaise feel kar rahe hain ya kya help karoon?"
            appendMessage(isUser = true, text = command)
            appendMessage(isUser = false, text = greet, statusBadge = "ACTIVE")
            speakIfEnabled(greet)
            return
        }

        appendMessage(isUser = true, text = command)
        _uiState.update { it.copy(processingState = AiProcessingState.Thinking) }

        runtimeScope.launch {
            try {
                val prefs = userPreferences.value
                val telemetry = deviceController.readTelemetry()
                val savedMemories = memoryDao.getAllMemoriesOnce()

                val plan = aiEngine.planCommand(
                    utterance = command,
                    history = chatHistory.toList(),
                    preferredLanguage = prefs.language,
                    assistantName = prefs.assistantName,
                    userAddressName = prefs.userAddressName,
                    friendlyCompanionMode = prefs.friendlyCompanionMode,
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

                _uiState.update { it.copy(detectedFeeling = plan.detectedFeeling) }
                processAiPlan(command, plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI planning timed out", e)
                val msg = "${callerName()}, network thoda slow lag raha hai — please ek baar phir try karein."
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
                    text = "${callerName()}, sorry, thoda issue aa gaya: $errMsg",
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
                "${callerName()}, aapki safety ke liye main passwords, OTPs, PINs, ya banking details save nahi kar sakti."
            }
            appendMessage(isUser = false, text = blockMsg, statusBadge = "BLOCKED")
            speakIfEnabled(blockMsg)
            logCommand(originalCommand, blockMsg, "Security filter triggered", ExecutionStatus.BLOCKED)
            return
        }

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
                "${callerName()}, ${contacts.first().displayName} mil gaye hain. Bataiye kya message bhejna hai?"
            } else {
                plan.reply
            }
            appendMessage(isUser = false, text = replyText, statusBadge = "CLARIFY")
            speakIfEnabled(replyText)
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
            speakIfEnabled(summary)
            logCommand(originalCommand, summary, plan.steps.joinToString(" -> ") { it.actionType }, ExecutionStatus.AWAITING_CONFIRMATION)
            return
        }

        executeStepsAndReport(originalCommand, plan.reply, plan.steps, plan.detectedFeeling)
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
        val whoName = callerName()
        return when (sensitiveStep?.actionType) {
            "SEND_WHATSAPP_MESSAGE" -> {
                val who = contacts.firstOrNull()?.let { "${it.displayName} (${it.phoneNumber})" }
                    ?: sensitiveStep.target.ifBlank { "selected contact" }
                "$whoName, $who ko WhatsApp message ready hai: \"${sensitiveStep.queryOrText}\". Confirm karoon?"
            }
            "CALL_CONTACT" -> {
                if (contacts.size > 1) {
                    "$whoName, '${sensitiveStep.target}' ke multiple contacts mile hain — please neeche se exact contact choose karein."
                } else {
                    val who = contacts.firstOrNull()?.let { "${it.displayName} (${it.phoneNumber})" }
                        ?: sensitiveStep.target
                    "$whoName, $who ko call lagane ke liye confirm kar dein."
                }
            }
            "CAPCUT_ACTION" -> "$whoName, CapCut '${sensitiveStep.target}' action confirm kar dein taaki aapka original project safe rahe."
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

        runtimeScope.launch {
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
                aiReply = "Done ${callerName()}, abhi execute kar rahi hoon!",
                steps = adjustedSteps,
                detectedFeeling = _uiState.value.detectedFeeling,
                overrideContact = pending.selectedContact
            )
        }
    }

    fun cancelPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        val reply = "Theek hai ${callerName()}, maine cancel kar diya."
        appendMessage(isUser = false, text = reply, statusBadge = "CANCELLED")
        speakIfEnabled(reply)
        runtimeScope.launch {
            logCommand(pending.originalCommand, reply, "Cancelled by user", ExecutionStatus.BLOCKED)
        }
    }

    private suspend fun executeStepsAndReport(
        originalCommand: String,
        aiReply: String,
        steps: List<PlannedAction>,
        detectedFeeling: String,
        overrideContact: ContactMatch? = null
    ) {
        if (steps.isEmpty() || steps.all { it.actionType == "NONE" }) {
            val badge = when (detectedFeeling.lowercase()) {
                "sad", "lonely", "stressed", "tired", "frustrated" -> "CARING"
                "happy", "excited", "grateful" -> "HAPPY"
                else -> "FRIENDLY"
            }
            appendMessage(isUser = false, text = aiReply, statusBadge = badge)
            speakIfEnabled(aiReply)
            logCommand(originalCommand, aiReply, "Friendly conversation ($detectedFeeling)", ExecutionStatus.SUCCESS)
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
            outcomes.size == 1 && outcomes.first().detail.isNotBlank() && detectedFeeling == "neutral" ->
                outcomes.first().detail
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
        speakIfEnabled(finalReply)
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
                        detail = "${callerName()}, '${step.target}' contacts mein nahi mile (ya Contacts permission chahiye).",
                        needsPermission = if (!deviceController.hasPermission(Manifest.permission.READ_CONTACTS)) {
                            Manifest.permission.READ_CONTACTS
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
                    ActionExecutionResult(true, "Yaad rakh liya in ${cat.label}: \"$contentToSave\", ${callerName()}.")
                }
            }
            "RECALL_MEMORY" -> {
                val all = memoryDao.getAllMemoriesOnce()
                if (all.isEmpty()) {
                    ActionExecutionResult(true, "${callerName()}, abhi tak aapne koi personal preference save nahi ki hai.")
                } else {
                    val summary = all.take(5).joinToString("; ") { "${it.title}: ${it.content}" }
                    ActionExecutionResult(true, "${callerName()}, aapne yeh sab yaad rakhne ko kaha tha: $summary")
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
                    ActionExecutionResult(true, "Memory '${match.title}' hata di, ${callerName()}.")
                } else {
                    ActionExecutionResult(false, "${callerName()}, '$query' se match karti hui koi memory nahi mili.")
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

    companion object {
        private const val TAG = "JarvisAssistantRuntime"

        @Volatile
        private var INSTANCE: JarvisAssistantRuntime? = null

        fun getInstance(context: Context): JarvisAssistantRuntime {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: JarvisAssistantRuntime(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
