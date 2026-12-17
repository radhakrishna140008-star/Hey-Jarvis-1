package com.example.automation

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class SupportedAppInfo(
    val id: String,
    val displayName: String,
    val packageNames: List<String>,
    val aliases: List<String>,
    val isInstalled: Boolean,
    val resolvedPackage: String?
)

data class ContactMatch(
    val displayName: String,
    val phoneNumber: String
)

data class DeviceTelemetry(
    val mediaVolumePercent: Int,
    val brightnessPercent: Int,
    val canWriteSettings: Boolean,
    val accessibilityConnected: Boolean,
    val hasMicPermission: Boolean,
    val hasContactsPermission: Boolean,
    val hasCallPermission: Boolean,
    val torchOn: Boolean,
    val installedApps: List<SupportedAppInfo>
)

data class ActionExecutionResult(
    val success: Boolean,
    val detail: String,
    val guidanceSteps: List<String> = emptyList(),
    val needsAccessibility: Boolean = false,
    val needsWriteSettings: Boolean = false,
    val needsPermission: String? = null
)

class DeviceController(private val context: Context) {

    private var isTorchOn = false

    private data class AppDefinition(
        val id: String,
        val displayName: String,
        val packageNames: List<String>,
        val aliases: List<String>
    )

    private val appCatalogDefs = listOf(
        AppDefinition("whatsapp", "WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b"), listOf("whatsapp", "wa", "whats app", "व्हाट्सएप")),
        AppDefinition("instagram", "Instagram", listOf("com.instagram.android"), listOf("instagram", "insta", "ig", "इंस्टाग्राम")),
        AppDefinition("youtube", "YouTube", listOf("com.google.android.youtube"), listOf("youtube", "yt", "यूट्यूब")),
        AppDefinition("capcut", "CapCut", listOf("com.lemon.lvoverseas"), listOf("capcut", "cap cut", "video editor", "कैपकट")),
        AppDefinition("facebook", "Facebook", listOf("com.facebook.katana", "com.facebook.lite"), listOf("facebook", "fb", "फेसबुक")),
        AppDefinition("snapchat", "Snapchat", listOf("com.snapchat.android"), listOf("snapchat", "snap", "स्नैपचैट")),
        AppDefinition("chrome", "Chrome", listOf("com.android.chrome"), listOf("chrome", "browser", "क्रोम")),
        AppDefinition("settings", "Settings", listOf("com.android.settings"), listOf("settings", "setting", "सेटिंग्स")),
        AppDefinition("camera", "Camera", emptyList(), listOf("camera", "cam", "कैमरा")),
        AppDefinition("gallery", "Gallery / Photos", listOf("com.google.android.apps.photos", "com.motorola.MotGallery2", "com.android.gallery3d"), listOf("gallery", "photos", "गैलरी")),
        AppDefinition("phone", "Phone", emptyList(), listOf("phone", "dialer", "call log", "फ़ोन")),
        AppDefinition("messages", "Messages", listOf("com.google.android.apps.messaging", "com.android.mms"), listOf("messages", "sms", "text messages"))
    )

    fun readTelemetry(): DeviceTelemetry {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val currVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val volPct = ((currVol * 100f) / maxVol).toInt().coerceIn(0, 100)

        val currBrightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        val brightPct = ((currBrightness * 100f) / 255f).toInt().coerceIn(0, 100)

        return DeviceTelemetry(
            mediaVolumePercent = volPct,
            brightnessPercent = brightPct,
            canWriteSettings = Settings.System.canWrite(context),
            accessibilityConnected = JarvisAccessibilityService.isServiceEnabledInSettings(context),
            hasMicPermission = hasPermission(Manifest.permission.RECORD_AUDIO),
            hasContactsPermission = hasPermission(Manifest.permission.READ_CONTACTS),
            hasCallPermission = hasPermission(Manifest.permission.CALL_PHONE),
            torchOn = isTorchOn,
            installedApps = getSupportedAppsStatus()
        )
    }

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun getSupportedAppsStatus(): List<SupportedAppInfo> {
        val pm = context.packageManager
        val launcherPackages = queryLauncherPackages()
        return appCatalogDefs.map { def ->
            val resolved = when (def.id) {
                "camera" -> resolveIntentPackage(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "phone" -> resolveIntentPackage(Intent(Intent.ACTION_DIAL))
                else -> def.packageNames.firstOrNull { pkg -> isPackageInstalled(pm, pkg) || pkg in launcherPackages }
                    ?: launcherPackages.firstOrNull { pkg -> pkg.contains(def.id, ignoreCase = true) }
            }
            SupportedAppInfo(
                id = def.id,
                displayName = def.displayName,
                packageNames = def.packageNames,
                aliases = def.aliases,
                isInstalled = resolved != null,
                resolvedPackage = resolved
            )
        }
    }

    private fun queryLauncherPackages(): Set<String> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        return runCatching {
            pm.queryIntentActivities(mainIntent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())
    }

    private fun resolveIntentPackage(intent: Intent): String? {
        return runCatching {
            context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        }.getOrNull()
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun openApp(appNameOrQuery: String): ActionExecutionResult {
        val lower = appNameOrQuery.trim().lowercase()
        if (lower.contains("setting")) {
            return openSystemSettings("main")
        }
        if (lower.contains("camera")) {
            return launchIntentSafely(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                "Camera opened, Sir."
            )
        }
        if (lower.contains("phone") || lower.contains("dialer")) {
            return launchIntentSafely(
                Intent(Intent.ACTION_DIAL),
                "Phone dialer opened, Sir."
            )
        }

        val apps = getSupportedAppsStatus()
        val matched = apps.firstOrNull { app ->
            app.displayName.lowercase() == lower ||
                app.id == lower ||
                app.aliases.any { lower.contains(it) }
        }

        if (matched != null) {
            val pkg = matched.resolvedPackage
            if (pkg != null) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return ActionExecutionResult(
                        success = true,
                        detail = "Yes Sir, ${matched.displayName} is opening."
                    )
                }
            }
            return ActionExecutionResult(
                success = false,
                detail = "Sir, ${matched.displayName} is not installed on this device.",
                guidanceSteps = listOf(
                    "Install ${matched.displayName} from Google Play Store to enable direct launching."
                )
            )
        }

        // Dynamic search across all launcher apps
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val dynamicMatch = runCatching {
            pm.queryIntentActivities(mainIntent, 0).firstOrNull { info ->
                val label = info.loadLabel(pm).toString().lowercase()
                label.contains(lower) || lower.contains(label)
            }
        }.getOrNull()

        if (dynamicMatch != null) {
            val pkg = dynamicMatch.activityInfo.packageName
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                val label = dynamicMatch.loadLabel(pm).toString()
                return ActionExecutionResult(true, "Yes Sir, $label is opening.")
            }
        }

        return ActionExecutionResult(
            success = false,
            detail = "Sir, '$appNameOrQuery' application was not found on this device.",
            guidanceSteps = listOf("Verify the app is installed or check its exact name on your home screen.")
        )
    }

    fun performGlobalAction(type: String): ActionExecutionResult {
        val service = JarvisAccessibilityService.instance
        return when (type.lowercase()) {
            "home" -> {
                if (service?.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_HOME) == true) {
                    ActionExecutionResult(true, "Returned to Home Screen, Sir.")
                } else {
                    val home = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(home)
                    ActionExecutionResult(true, "Navigated to Home Screen, Sir.")
                }
            }
            "back" -> {
                if (service == null) {
                    ActionExecutionResult(
                        success = false,
                        detail = "Sir, Back navigation requires JARVIS Accessibility control to be enabled.",
                        needsAccessibility = true,
                        guidanceSteps = listOf("Open Accessibility Settings and enable 'JARVIS Assistant Control'.")
                    )
                } else if (service.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_BACK)) {
                    ActionExecutionResult(true, "Navigated back, Sir.")
                } else {
                    ActionExecutionResult(false, "Could not perform Back action right now, Sir.")
                }
            }
            "recents", "switch" -> {
                if (service == null) {
                    ActionExecutionResult(
                        success = false,
                        detail = "Sir, switching recent apps requires JARVIS Accessibility control.",
                        needsAccessibility = true,
                        guidanceSteps = listOf("Enable 'JARVIS Assistant Control' in Accessibility Settings.")
                    )
                } else if (service.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_RECENTS)) {
                    ActionExecutionResult(true, "Opened recent applications, Sir.")
                } else {
                    ActionExecutionResult(false, "Could not open recent apps, Sir.")
                }
            }
            "notifications" -> {
                if (service?.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) == true) {
                    ActionExecutionResult(true, "Opened notification shade, Sir.")
                } else {
                    ActionExecutionResult(
                        false,
                        "Sir, opening notifications requires JARVIS Accessibility control.",
                        needsAccessibility = true
                    )
                }
            }
            "lock" -> {
                if (service == null) {
                    ActionExecutionResult(
                        false,
                        "Sir, locking the screen requires JARVIS Accessibility control.",
                        needsAccessibility = true
                    )
                } else if (service.lockDeviceScreen()) {
                    ActionExecutionResult(true, "Screen locked, Sir.")
                } else {
                    ActionExecutionResult(false, "Lock screen is not supported on this Android version, Sir.")
                }
            }
            else -> ActionExecutionResult(false, "Unsupported navigation action: $type")
        }
    }

    fun scrollScreen(direction: String): ActionExecutionResult {
        val service = JarvisAccessibilityService.instance
            ?: return ActionExecutionResult(
                success = false,
                detail = "Sir, scrolling inside apps requires JARVIS Accessibility control.",
                needsAccessibility = true,
                guidanceSteps = listOf("Enable 'JARVIS Assistant Control' in Accessibility Settings.")
            )
        val up = direction.lowercase() in listOf("down", "next", "forward")
        val ok = service.swipeVertical(swipeUp = up)
        return if (ok) {
            ActionExecutionResult(true, "Scrolled ${direction.lowercase()}, Sir.")
        } else {
            ActionExecutionResult(false, "Scroll gesture could not be dispatched, Sir.")
        }
    }

    fun tapElement(label: String): ActionExecutionResult {
        val service = JarvisAccessibilityService.instance
            ?: return ActionExecutionResult(
                success = false,
                detail = "Sir, tapping on-screen elements requires JARVIS Accessibility control.",
                needsAccessibility = true
            )
        val ok = service.findAndClickByLabels(listOf(label))
        return if (ok) {
            ActionExecutionResult(true, "Tapped '$label', Sir.")
        } else {
            ActionExecutionResult(
                success = false,
                detail = "Sir, I couldn't find '$label' on the active screen.",
                guidanceSteps = listOf("Make sure the target app screen is visible and try again.")
            )
        }
    }

    fun typeTextIntoFocused(text: String): ActionExecutionResult {
        val service = JarvisAccessibilityService.instance
            ?: return ActionExecutionResult(
                success = false,
                detail = "Sir, typing text into another app requires JARVIS Accessibility control.",
                needsAccessibility = true
            )
        val ok = service.findAndSetText(text)
        return if (ok) {
            ActionExecutionResult(true, "Typed text into the active input field, Sir.")
        } else {
            ActionExecutionResult(false, "Sir, no editable text field was detected on the active screen.")
        }
    }

    fun setBrightnessPercent(percent: Int): ActionExecutionResult {
        val clamped = percent.coerceIn(5, 100)
        if (!Settings.System.canWrite(context)) {
            return ActionExecutionResult(
                success = false,
                detail = "Sir, system brightness adjustment needs 'Modify system settings' permission.",
                needsWriteSettings = true,
                guidanceSteps = listOf("Tap 'Grant Write Settings' to allow JARVIS to adjust system brightness.")
            )
        }
        return try {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val value = ((clamped / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                value
            )
            ActionExecutionResult(true, "Brightness set to $clamped%, Sir.")
        } catch (e: Exception) {
            Log.e(TAG, "Brightness update failed", e)
            ActionExecutionResult(false, "Could not update brightness: ${e.localizedMessage}")
        }
    }

    fun setMediaVolumePercent(percent: Int): ActionExecutionResult {
        val clamped = percent.coerceIn(0, 100)
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return ActionExecutionResult(true, "Media volume set to $clamped%, Sir.")
    }

    fun adjustVolumeDirection(up: Boolean): ActionExecutionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val label = if (up) "increased" else "decreased"
        return ActionExecutionResult(true, "Media volume $label, Sir.")
    }

    fun toggleFlashlight(enable: Boolean? = null): ActionExecutionResult {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ActionExecutionResult(false, "No camera flash hardware found on this device, Sir.")

            val target = enable ?: !isTorchOn
            camManager.setTorchMode(cameraId, target)
            isTorchOn = target
            ActionExecutionResult(true, if (target) "Flashlight turned on, Sir." else "Flashlight turned off, Sir.")
        } catch (e: Exception) {
            Log.e(TAG, "Torch error", e)
            ActionExecutionResult(false, "Flashlight control unavailable: ${e.localizedMessage}")
        }
    }

    fun controlMediaPlayback(command: String): ActionExecutionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (command.lowercase()) {
            "play", "resume" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause", "stop" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        return ActionExecutionResult(true, "Media playback command '$command' sent, Sir.")
    }

    fun setAlarm(hour: Int, minute: Int, message: String): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            if (message.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return launchIntentSafely(intent, "Alarm prepared for %02d:%02d, Sir.".format(hour, minute))
    }

    fun setTimer(minutes: Int, message: String): ActionExecutionResult {
        val seconds = (minutes.coerceAtLeast(1)) * 60
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            if (message.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return launchIntentSafely(intent, "Timer set for $minutes minute(s), Sir.")
    }

    fun openSystemSettings(section: String): ActionExecutionResult {
        val action = when (section.lowercase()) {
            "wifi", "wi-fi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_WIFI
            } else Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_VOLUME
            } else Settings.ACTION_SOUND_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return launchIntentSafely(Intent(action), "Opened $section settings, Sir.")
    }

    fun openWriteSettingsScreen() {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        runCatching { context.startActivity(intent) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun findContactsByName(nameQuery: String): List<ContactMatch> {
        if (!hasPermission(Manifest.permission.READ_CONTACTS) || nameQuery.isBlank()) {
            return emptyList()
        }
        val matches = mutableListOf<ContactMatch>()
        val seenNumbers = mutableSetOf<String>()
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%${nameQuery.trim()}%")
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && matches.size < 6) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val rawNumber = cursor.getString(numIdx) ?: continue
                    val normalized = rawNumber.replace(Regex("[\\s\\-()]"), "")
                    if (seenNumbers.add(normalized)) {
                        matches.add(ContactMatch(name, rawNumber))
                    }
                }
            }
        }.onFailure { Log.e(TAG, "Contact query failed", it) }
        return matches
    }

    fun placeCall(phoneNumber: String, displayName: String): ActionExecutionResult {
        val clean = phoneNumber.replace(Regex("[^+0-9]"), "")
        if (clean.isBlank()) {
            return ActionExecutionResult(false, "Sir, no valid phone number was provided.")
        }
        return if (hasPermission(Manifest.permission.CALL_PHONE)) {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$clean")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            launchIntentSafely(intent, "Calling $displayName now, Sir.")
        } else {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            launchIntentSafely(
                intent,
                "Opened dialer for $displayName ($phoneNumber), Sir. Grant Call permission for direct calling."
            )
        }
    }

    fun openCallHistory(): ActionExecutionResult {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            type = CallLog.Calls.CONTENT_TYPE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val primary = launchIntentSafely(intent, "Opened recent call history, Sir.")
        if (primary.success) return primary
        return launchIntentSafely(Intent(Intent.ACTION_DIAL), "Opened Phone app for recent calls, Sir.")
    }

    fun sendWhatsAppMessage(phoneNumber: String?, contactName: String, message: String): ActionExecutionResult {
        val apps = getSupportedAppsStatus()
        val whatsapp = apps.firstOrNull { it.id == "whatsapp" }
        if (whatsapp?.isInstalled != true) {
            return ActionExecutionResult(
                success = false,
                detail = "Sir, WhatsApp is not installed on this device.",
                guidanceSteps = listOf("Install WhatsApp or use SMS messaging instead.")
            )
        }

        val encodedMsg = URLEncoder.encode(message, StandardCharsets.UTF_8.name())
        if (!phoneNumber.isNullOrBlank()) {
            var digits = phoneNumber.replace(Regex("[^0-9]"), "")
            if (digits.length == 10) digits = "91$digits"
            val waUri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=$encodedMsg")
            val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                setPackage(whatsapp.resolvedPackage)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val result = launchIntentSafely(
                intent,
                "WhatsApp chat with $contactName opened with your drafted message, Sir."
            )
            if (result.success) {
                return result.copy(
                    guidanceSteps = listOf(
                        "Review the pre-filled message in WhatsApp and tap Send (or enable Accessibility to assist)."
                    )
                )
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage(whatsapp.resolvedPackage)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return launchIntentSafely(
            shareIntent,
            "Opened WhatsApp to share your message for $contactName, Sir."
        )
    }

    fun searchYouTube(query: String): ActionExecutionResult {
        val ytApp = getSupportedAppsStatus().firstOrNull { it.id == "youtube" }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
            if (ytApp?.resolvedPackage != null) {
                setPackage(ytApp.resolvedPackage)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return launchIntentSafely(intent, "Searching YouTube for '$query', Sir.")
    }

    fun executeInstagramAction(subAction: String, query: String? = null): ActionExecutionResult {
        val insta = getSupportedAppsStatus().firstOrNull { it.id == "instagram" }
        if (insta?.isInstalled != true) {
            return ActionExecutionResult(false, "Sir, Instagram is not installed on this device.")
        }
        val service = JarvisAccessibilityService.instance
        return when (subAction.lowercase()) {
            "open" -> openApp("instagram")
            "search", "profile" -> {
                val handle = query.orEmpty().trim().removePrefix("@")
                if (handle.isNotBlank()) {
                    val uri = Uri.parse("https://www.instagram.com/${Uri.encode(handle)}/")
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        setPackage(insta.resolvedPackage)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    launchIntentSafely(intent, "Opening Instagram profile '$handle', Sir.")
                } else {
                    openApp("instagram")
                }
            }
            "next_reel", "scroll_reels" -> {
                if (service == null) {
                    ActionExecutionResult(false, "Sir, scrolling Reels requires JARVIS Accessibility control.", needsAccessibility = true)
                } else {
                    service.swipeVertical(swipeUp = true)
                    ActionExecutionResult(true, "Swiped to the next Reel, Sir.")
                }
            }
            "previous_reel" -> {
                if (service == null) {
                    ActionExecutionResult(false, "Sir, navigating Reels requires JARVIS Accessibility control.", needsAccessibility = true)
                } else {
                    service.swipeVertical(swipeUp = false)
                    ActionExecutionResult(true, "Returned to the previous Reel, Sir.")
                }
            }
            "pause", "play" -> {
                if (service == null) {
                    ActionExecutionResult(false, "Sir, pausing/playing Reels requires JARVIS Accessibility control.", needsAccessibility = true)
                } else {
                    service.tapCenterScreen()
                    ActionExecutionResult(true, "Toggled Reel playback, Sir.")
                }
            }
            "like" -> {
                if (service == null) {
                    ActionExecutionResult(false, "Sir, liking a Reel requires JARVIS Accessibility control.", needsAccessibility = true)
                } else if (service.findAndClickByLabels(listOf("like", "heart"))) {
                    ActionExecutionResult(true, "Liked the active Reel as requested, Sir.")
                } else {
                    ActionExecutionResult(false, "Could not locate the Like button on the current screen, Sir.")
                }
            }
            "comments" -> {
                if (service == null) {
                    ActionExecutionResult(false, "Sir, opening comments requires JARVIS Accessibility control.", needsAccessibility = true)
                } else if (service.findAndClickByLabels(listOf("comment", "comments"))) {
                    ActionExecutionResult(true, "Opened Reel comments, Sir.")
                } else {
                    ActionExecutionResult(false, "Could not find the Comments button on the current screen, Sir.")
                }
            }
            else -> openApp("instagram")
        }
    }

    fun executeCapCutAction(subAction: String, detailText: String = ""): ActionExecutionResult {
        val capcut = getSupportedAppsStatus().firstOrNull { it.id == "capcut" }
        val normalized = subAction.lowercase().trim()
        val guidance = capCutGuidanceFor(normalized, detailText)

        if (capcut?.isInstalled != true) {
            return ActionExecutionResult(
                success = false,
                detail = "Sir, CapCut is not installed on this device. Here is your editing workflow guide once installed:",
                guidanceSteps = guidance
            )
        }

        if (normalized == "open" || normalized == "launch") {
            val launched = openApp("capcut")
            return launched.copy(guidanceSteps = guidance)
        }

        val service = JarvisAccessibilityService.instance
        if (service == null) {
            return ActionExecutionResult(
                success = false,
                detail = "Sir, automated CapCut button control requires JARVIS Accessibility. Follow these steps in CapCut:",
                needsAccessibility = true,
                guidanceSteps = guidance
            )
        }

        val labels = when (normalized) {
            "import", "new_project" -> listOf("new project", "create", "add", "import")
            "trim" -> listOf("edit", "trim")
            "split" -> listOf("split")
            "delete_clip" -> listOf("delete")
            "text", "add_text" -> listOf("text", "add text")
            "captions", "subtitles" -> listOf("auto captions", "captions", "lyrics")
            "transitions" -> listOf("transition", "transitions")
            "speed", "slow_motion" -> listOf("speed", "normal", "curve")
            "music", "audio" -> listOf("audio", "sounds", "music")
            "adjust", "filters" -> listOf("adjust", "filters", "brightness")
            "ratio", "aspect_ratio" -> listOf("ratio", "aspect ratio")
            "preview", "play" -> listOf("play", "preview")
            "export" -> listOf("export")
            else -> emptyList()
        }

        val clicked = if (labels.isNotEmpty()) service.findAndClickByLabels(labels) else false
        return if (clicked) {
            ActionExecutionResult(
                success = true,
                detail = "Triggered CapCut '${subAction}' tool, Sir.",
                guidanceSteps = guidance
            )
        } else {
            ActionExecutionResult(
                success = false,
                detail = "Sir, I couldn't locate '$subAction' on the current CapCut screen. Open your project timeline and follow these steps:",
                guidanceSteps = guidance
            )
        }
    }

    private fun capCutGuidanceFor(action: String, detailText: String): List<String> = when (action) {
        "import", "new_project" -> listOf(
            "1. Tap 'New project' on the CapCut home screen.",
            "2. Select the target video clip(s) from your gallery.",
            "3. Tap 'Add' in the bottom-right corner to place them on the timeline."
        )
        "trim" -> listOf(
            "1. Tap your video clip on the timeline to highlight its white border.",
            "2. Drag the left or right white handle inward to trim the starting or ending section.",
            "3. Preview playback to verify the cut point."
        )
        "split" -> listOf(
            "1. Scrub the playhead (vertical white line) to the exact cut frame.",
            "2. Select the clip, then tap 'Edit' -> 'Split' in the bottom toolbar."
        )
        "text", "add_text" -> listOf(
            "1. Tap 'Text' -> 'Add text' in the bottom bar.",
            if (detailText.isNotBlank()) "2. Type: \"$detailText\" and choose font/animation." else "2. Type your overlay text and pick a clean style/animation."
        )
        "captions", "subtitles" -> listOf(
            "1. Tap 'Text' -> 'Auto captions' in CapCut.",
            "2. Choose Spoken Language (English / Hindi / Auto) and tap 'Generate'."
        )
        "speed", "slow_motion" -> listOf(
            "1. Select the target clip on the timeline.",
            "2. Tap 'Speed' -> 'Normal' and slide to 0.5x (or 0.7x) for smooth slow motion.",
            "3. Enable 'Make it smoother' -> 'Optical flow' if available."
        )
        "transitions" -> listOf(
            "1. Tap the small white transition square between two split clips.",
            "2. Choose a clean cinematic transition (e.g. Mix, Black Fade, or Pull In) and set duration ~0.5s."
        )
        "music", "audio" -> listOf(
            "1. Tap 'Audio' -> 'Sounds' or 'Sound FX'.",
            "2. Add your track and adjust 'Volume' so voiceover remains clear."
        )
        "adjust", "filters" -> listOf(
            "1. Tap 'Adjust' in the bottom toolbar.",
            "2. Fine-tune Brightness, Contrast, Saturation, and Sharpen (+10 to +15 for crispness)."
        )
        "export" -> listOf(
            "1. Check resolution (1080p / 4K) and frame rate (60fps) at the top-right.",
            "2. Confirm you do not want to overwrite your original file, then tap 'Export'."
        )
        else -> listOf(
            "1. Open your project in CapCut.",
            "2. Select the clip on the timeline to access Edit, Text, Audio, Speed, and Adjust tools."
        )
    }

    private fun launchIntentSafely(intent: Intent, successMessage: String): ActionExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionExecutionResult(true, successMessage)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch intent", e)
            ActionExecutionResult(
                success = false,
                detail = "Sir, no supported app could handle that action (${e.localizedMessage})."
            )
        }
    }

    companion object {
        private const val TAG = "DeviceController"
    }
}
