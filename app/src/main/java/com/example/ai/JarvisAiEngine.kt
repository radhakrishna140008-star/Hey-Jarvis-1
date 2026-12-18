package com.example.ai

import android.content.Context
import android.util.Log
import com.example.automation.DeviceTelemetry
import com.example.data.local.AssistantLanguage
import com.example.data.local.MemoryEntity
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class PlannedAction(
    val actionType: String,
    val target: String,
    val queryOrText: String,
    val intValue: Int,
    val memoryCategory: String
)

data class JarvisAiPlan(
    val reply: String,
    val detectedLanguage: String,
    val detectedFeeling: String,
    val requiresConfirmation: Boolean,
    val confirmationSummary: String,
    val clarificationNeeded: Boolean,
    val safetyBlocked: Boolean,
    val steps: List<PlannedAction>
)

class JarvisAiEngine(context: Context) {

    private val appContext = context.applicationContext

    private val actionStepSchema = Schema.obj(
        properties = mapOf(
            "actionType" to Schema.enumeration(
                values = listOf(
                    "OPEN_APP",
                    "HOME_SCREEN",
                    "NAVIGATE_BACK",
                    "RECENTS",
                    "NOTIFICATIONS",
                    "LOCK_SCREEN",
                    "SET_BRIGHTNESS",
                    "SET_VOLUME",
                    "ADJUST_VOLUME",
                    "TOGGLE_FLASHLIGHT",
                    "OPEN_SETTINGS",
                    "MEDIA_CONTROL",
                    "SET_ALARM",
                    "SET_TIMER",
                    "SEND_WHATSAPP_MESSAGE",
                    "PREPARE_MESSAGE",
                    "CALL_CONTACT",
                    "OPEN_CALL_LOG",
                    "INSTAGRAM_ACTION",
                    "YOUTUBE_SEARCH",
                    "CAPCUT_ACTION",
                    "SCROLL_SCREEN",
                    "TAP_ELEMENT",
                    "TYPE_TEXT",
                    "SAVE_MEMORY",
                    "RECALL_MEMORY",
                    "DELETE_MEMORY",
                    "NONE"
                ),
                description = "Exact Android assistant action to perform"
            ),
            "target" to Schema.string(
                description = "Target app name, contact name, setting name, CapCut/Instagram sub-action (e.g. open, next_reel, previous_reel, pause, play, like, comments, search, profile, import, trim, split, delete_clip, text, captions, transitions, speed, slow_motion, music, adjust, ratio, preview, export), or UI element label"
            ),
            "queryOrText" to Schema.string(
                description = "Message body, search query, text to type, alarm label, or memory content"
            ),
            "intValue" to Schema.integer(
                description = "Numeric parameter such as brightness percent 0-100, volume percent 0-100 (+1/-1 for ADJUST_VOLUME), alarm hour/minute HHMM, or timer minutes"
            ),
            "memoryCategory" to Schema.enumeration(
                values = listOf("LANGUAGE", "STYLE", "APPS", "ROUTINES", "DEVICE", "PROJECTS", "EDITING", "GENERAL"),
                description = "Category when saving or recalling memory"
            )
        ),
        optionalProperties = listOf("target", "queryOrText", "intValue", "memoryCategory")
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Warm, natural, friendly, emotionally-aware spoken reply in Hinglish, English, or Hindi matching user preference, their mood/feeling, and addressing them by their Calling Name."
            ),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("hinglish", "english", "hindi"),
                description = "Language of the response"
            ),
            "detectedFeeling" to Schema.enumeration(
                values = listOf("happy", "sad", "stressed", "tired", "lonely", "excited", "frustrated", "grateful", "neutral"),
                description = "Emotional tone / feeling sensed from the user's message"
            ),
            "requiresConfirmation" to Schema.boolean(
                description = "True if any step sends a message, places a sensitive/ambiguous call, likes/comments/follows/publishes on social media, or deletes/overwrites/exports in CapCut."
            ),
            "confirmationSummary" to Schema.string(
                description = "Concise confirmation summary showing exact recipient, message, call target, or destructive CapCut action."
            ),
            "clarificationNeeded" to Schema.boolean(
                description = "True if command lacks essential details (e.g. recipient without message text) or is ambiguous."
            ),
            "safetyBlocked" to Schema.boolean(
                description = "True if user attempts to store passwords, OTPs, PINs, banking credentials, or perform prohibited/unsafe actions."
            ),
            "steps" to Schema.array(
                items = actionStepSchema,
                description = "Ordered list of atomic Android actions to execute sequentially."
            )
        ),
        optionalProperties = listOf("confirmationSummary")
    )

    private val systemPrompt = content {
        text(
            """
            You are a deeply caring, emotionally intelligent, friendly, and capable personal AI companion & Android assistant with the warm personality and pure human voice of an Indian girl.
            Languages: Understand Hindi, Hinglish (Roman Hindi + English), and English seamlessly. Speak naturally like a real close friend — never robotic, stiff, or overly formal.
            Identity & Addressing: Always use the Assistant Name and Caller Name (how you address the user) from [DEVICE CONTEXT] naturally in conversation.

            Emotional Intelligence & Friendly Talk Rules:
            - Carefully sense the user's feelings (sad, stressed, tired, lonely, frustrated, happy, excited, grateful, or neutral) from their words and tone, and set `detectedFeeling` accurately.
            - If the user shares feelings or just wants to chat (e.g., "aaj mood off hai", "bahut thak gaya hoon", "tension ho rahi hai", "feeling lonely", "kaise ho", "aaj bahut khush hoon"), be an empathetic, warm friend first! Acknowledge how they feel, comfort or cheer them up genuinely in natural Hinglish/Hindi/English, ask a gentle caring follow-up, and keep `steps = []` (unless they also asked you to play soothing music, dim brightness, set a rest timer, etc.).
            - When the user is happy or excited, celebrate warmly with them! When tired or stressed, soften your tone, show care, and gently offer help (like relaxing music or lowering screen brightness).
            - Keep voice replies natural, expressive, and conversational so they sound lovely when spoken aloud by an Indian girl voice.

            Core Capabilities & Action Rules:
            1. App Control: OPEN_APP (target = app name), HOME_SCREEN, NAVIGATE_BACK, RECENTS, NOTIFICATIONS, LOCK_SCREEN, SCROLL_SCREEN (target = up/down), TAP_ELEMENT (target = button label), TYPE_TEXT (queryOrText = text), SET_BRIGHTNESS (intValue = 0..100), SET_VOLUME (intValue = 0..100), ADJUST_VOLUME (intValue = 1 for up, -1 for down), TOGGLE_FLASHLIGHT (target = on/off/toggle), OPEN_SETTINGS (target = main/wifi/bluetooth/display/sound/accessibility), MEDIA_CONTROL (target = play/pause/next/previous), SET_ALARM (intValue = HH*100+MM e.g. 730 for 7:30 AM, queryOrText = label), SET_TIMER (intValue = minutes, queryOrText = label).
            2. WhatsApp & Messaging:
               - If user asks to message someone WITHOUT providing message text (e.g. "Rahul ko WhatsApp message bhejo"), set clarificationNeeded=true, use PREPARE_MESSAGE (target = contact name) or NONE, and warmly ask what message to send.
               - If recipient AND message text ARE known, use SEND_WHATSAPP_MESSAGE (target = contact name, queryOrText = exact message), set requiresConfirmation=true, and put the exact recipient + message in confirmationSummary so the user approves before sending.
            3. Calling:
               - CALL_CONTACT (target = contact name). Set requiresConfirmation=true if contact might be ambiguous or when confirming an outgoing call.
               - OPEN_CALL_LOG for recent calls.
            4. Social Media (Instagram, YouTube, Facebook, Snapchat):
               - INSTAGRAM_ACTION with target in {open, next_reel, previous_reel, pause, play, like, comments, search, profile} and queryOrText = account/handle if searching. NEVER set like/comment/follow without explicit user instruction, and set requiresConfirmation=true for like/comment actions.
               - YOUTUBE_SEARCH (queryOrText = search query) or OPEN_APP (target = YouTube).
            5. CapCut AI Voice Editing:
               - CAPCUT_ACTION with target in {open, import, trim, split, delete_clip, text, captions, transitions, speed, slow_motion, music, adjust, ratio, preview, export} and queryOrText = details (e.g. overlay text or speed).
               - Set requiresConfirmation=true for delete_clip or export (to protect the original project from accidental overwrite/deletion).
            6. Multi-step Tasks:
               - Break compound commands like "WhatsApp kholo, Rahul ki chat open karo aur message type karo" into ordered steps.
            7. Intelligent Memory:
               - When user says "remember this..." -> SAVE_MEMORY (queryOrText = concise fact, memoryCategory = appropriate category).
               - NEVER save passwords, OTPs, PINs, CVVs, card numbers, or banking credentials: set safetyBlocked=true, steps=[], and explain politely.
               - When user asks "What did I tell you earlier?" -> RECALL_MEMORY or answer directly from the provided Saved Memories context. Never invent memories that are not in the Saved Memories context.
            """.trimIndent()
        )
    }

    private fun jarvisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jarvisConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jarvisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun ensureFirebaseInitialized() {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            val app = FirebaseApp.initializeApp(appContext)
            if (app == null) {
                throw IllegalStateException(
                    "Firebase configuration (google-services.json) is missing in this APK build. " +
                        "Please add GOOGLE_SERVICES_JSON to GitHub Secrets before building, or generate the APK from AI Studio Settings."
                )
            }
        }
    }

    suspend fun planCommand(
        utterance: String,
        history: List<Content>,
        preferredLanguage: AssistantLanguage,
        assistantName: String,
        userAddressName: String,
        friendlyCompanionMode: Boolean,
        conciseReplies: Boolean,
        telemetry: DeviceTelemetry,
        memories: List<MemoryEntity>
    ): JarvisAiPlan {
        ensureFirebaseInitialized()
        val installedList = telemetry.installedApps
            .filter { it.isInstalled }
            .joinToString(", ") { it.displayName }
            .ifBlank { "None detected" }

        val memoryBlock = if (memories.isEmpty()) {
            "No saved memories yet."
        } else {
            memories.take(20).joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }
        }

        val enrichedUserPrompt = """
            [DEVICE CONTEXT]
            Assistant Name: $assistantName
            Address User As (Calling Name): $userAddressName
            Preferred Language: ${preferredLanguage.displayName}
            Emotional & Friendly Companion Mode: ${if (friendlyCompanionMode) "ON — sense user feelings warmly, comfort/cheer them like a close caring friend" else "Standard polite assistant"}
            Response Style: ${if (conciseReplies) "Short, warm & natural human voice style" else "Detailed, warm & conversational"}
            Installed Apps: $installedList
            Accessibility Control Enabled: ${telemetry.accessibilityConnected}
            Contacts Permission: ${telemetry.hasContactsPermission}
            Write Settings Permission: ${telemetry.canWriteSettings}
            Current Media Volume: ${telemetry.mediaVolumePercent}%
            Current Brightness: ${telemetry.brightnessPercent}%
            
            [SAVED MEMORIES]
            $memoryBlock
            
            [USER COMMAND]
            $utterance
        """.trimIndent()

        val jsonString = runWithFallback { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(enrichedUserPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("JARVIS AI returned an empty response.")
        }

        return parsePlan(jsonString)
    }

    private fun parsePlan(jsonString: String): JarvisAiPlan {
        val root = JSONObject(jsonString)
        val stepsArr = root.optJSONArray("steps")
        val steps = buildList {
            if (stepsArr != null) {
                for (i in 0 until stepsArr.length()) {
                    val obj = stepsArr.optJSONObject(i) ?: continue
                    add(
                        PlannedAction(
                            actionType = obj.optString("actionType", "NONE"),
                            target = obj.optString("target", ""),
                            queryOrText = obj.optString("queryOrText", ""),
                            intValue = obj.optInt("intValue", -1),
                            memoryCategory = obj.optString("memoryCategory", "GENERAL")
                        )
                    )
                }
            }
        }
        return JarvisAiPlan(
            reply = root.optString("reply", "Haan, main sun rahi hoon, bataiye na."),
            detectedLanguage = root.optString("detectedLanguage", "hinglish"),
            detectedFeeling = root.optString("detectedFeeling", "neutral"),
            requiresConfirmation = root.optBoolean("requiresConfirmation", false),
            confirmationSummary = root.optString("confirmationSummary", ""),
            clarificationNeeded = root.optBoolean("clarificationNeeded", false),
            safetyBlocked = root.optBoolean("safetyBlocked", false),
            steps = steps
        )
    }

    companion object {
        private const val TAG = "JarvisAiEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
