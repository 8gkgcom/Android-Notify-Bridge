package com.example.android_to_ios

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.os.Build

data class BridgeSettings(
    val enabled: Boolean,
    val appToken: String,
    val appTokenMode: Int,
    val customAppToken: String,
    val uid: String,
    val deviceName: String,
    val summaryShowsFullContent: Boolean,
    val summaryStyle: Int,
    val messageDetailLevel: Int,
    val showDeviceInMessage: Boolean,
    val showEventInMessage: Boolean,
    val showPackageInMessage: Boolean,
    val showTimeInMessage: Boolean,
    val summaryTemplate: String,
    val markdownTemplate: String,
    val includeOngoing: Boolean,
    val forwardExistingOnConnect: Boolean,
    val forwardOnlyWhenLocked: Boolean,
    val keepAliveEnabled: Boolean,
    val recordRetentionDays: Int
)

object AppSettings {
    private const val PREFS = "bridge_settings"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_APP_TOKEN = "app_token"
    private const val KEY_APP_TOKEN_MODE = "app_token_mode"
    private const val KEY_CUSTOM_APP_TOKEN = "custom_app_token"
    private const val KEY_UID = "uid"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_SUMMARY_SHOWS_FULL_CONTENT = "summary_shows_full_content"
    private const val KEY_SUMMARY_STYLE = "summary_style"
    private const val KEY_MESSAGE_DETAIL_LEVEL = "message_detail_level"
    private const val KEY_SHOW_DEVICE_IN_MESSAGE = "show_device_in_message"
    private const val KEY_SHOW_EVENT_IN_MESSAGE = "show_event_in_message"
    private const val KEY_SHOW_PACKAGE_IN_MESSAGE = "show_package_in_message"
    private const val KEY_SHOW_TIME_IN_MESSAGE = "show_time_in_message"
    private const val KEY_SUMMARY_TEMPLATE = "summary_template"
    private const val KEY_MARKDOWN_TEMPLATE = "markdown_template"
    private const val KEY_INCLUDE_ONGOING = "include_ongoing"
    private const val KEY_FORWARD_EXISTING = "forward_existing"
    private const val KEY_FORWARD_ONLY_WHEN_LOCKED = "forward_only_when_locked"
    private const val KEY_KEEP_ALIVE_ENABLED = "keep_alive_enabled"
    private const val KEY_RECORD_RETENTION_DAYS = "record_retention_days"

    const val DEFAULT_APP_TOKEN = ""
    const val DEFAULT_UID = ""
    const val APP_TOKEN_MODE_DEFAULT = 0
    const val APP_TOKEN_MODE_CUSTOM = 1
    const val SUMMARY_STYLE_DEVICE_TITLE = 0
    const val SUMMARY_STYLE_APP_TITLE = 1
    const val SUMMARY_STYLE_TITLE_ONLY = 2
    const val SUMMARY_STYLE_FULL = 3
    const val SUMMARY_STYLE_APP_CONTENT = 4
    const val MESSAGE_DETAIL_COMPACT = 0
    const val MESSAGE_DETAIL_STANDARD = 1
    const val MESSAGE_DETAIL_FULL = 2
    const val DEFAULT_SUMMARY_TEMPLATE = "{device}：{title}"
    const val DEFAULT_MARKDOWN_TEMPLATE =
        "**设备**：{device}\n" +
            "**事件**：{event}\n" +
            "**应用**：{app}\n" +
            "**包名**：{package}\n" +
            "**时间**：{time}\n" +
            "**标题**：{title}\n" +
            "**内容**：{content}\n" +
            "{lines}"
    private const val LEGACY_DEFAULT_UID = ""

    fun defaultDeviceName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        return listOf(manufacturer, model).filter { it.isNotEmpty() }.joinToString(" ").ifBlank {
            "Android Device"
        }
    }

    fun read(context: Context): BridgeSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val legacyAppToken = prefs.getString(KEY_APP_TOKEN, "").orEmpty().trim()
        val customAppToken = prefs.getString(KEY_CUSTOM_APP_TOKEN, "").orEmpty().ifBlank {
            legacyAppToken.takeIf { it.isNotBlank() && it != DEFAULT_APP_TOKEN }.orEmpty()
        }
        val appTokenMode = prefs.getInt(
            KEY_APP_TOKEN_MODE,
            if (customAppToken.isBlank()) APP_TOKEN_MODE_DEFAULT else APP_TOKEN_MODE_CUSTOM
        )
        return BridgeSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            appToken = if (appTokenMode == APP_TOKEN_MODE_DEFAULT) {
                DEFAULT_APP_TOKEN
            } else {
                customAppToken.ifBlank { DEFAULT_APP_TOKEN }
            },
            appTokenMode = appTokenMode,
            customAppToken = customAppToken,
            uid = prefs.getString(KEY_UID, DEFAULT_UID).orEmpty().let { storedUid ->
                when {
                    storedUid.isBlank() -> DEFAULT_UID
                    storedUid == LEGACY_DEFAULT_UID -> DEFAULT_UID
                    else -> storedUid
                }
            },
            deviceName = prefs.getString(KEY_DEVICE_NAME, defaultDeviceName()).orEmpty().ifBlank {
                defaultDeviceName()
            },
            summaryShowsFullContent = prefs.getBoolean(KEY_SUMMARY_SHOWS_FULL_CONTENT, false),
            summaryStyle = prefs.getInt(
                KEY_SUMMARY_STYLE,
                SUMMARY_STYLE_DEVICE_TITLE
            ).coerceIn(SUMMARY_STYLE_DEVICE_TITLE, SUMMARY_STYLE_APP_CONTENT),
            messageDetailLevel = prefs.getInt(
                KEY_MESSAGE_DETAIL_LEVEL,
                MESSAGE_DETAIL_STANDARD
            ).coerceIn(MESSAGE_DETAIL_COMPACT, MESSAGE_DETAIL_FULL),
            showDeviceInMessage = prefs.getBoolean(KEY_SHOW_DEVICE_IN_MESSAGE, true),
            showEventInMessage = prefs.getBoolean(KEY_SHOW_EVENT_IN_MESSAGE, true),
            showPackageInMessage = prefs.getBoolean(KEY_SHOW_PACKAGE_IN_MESSAGE, true),
            showTimeInMessage = prefs.getBoolean(KEY_SHOW_TIME_IN_MESSAGE, true),
            summaryTemplate = prefs.getString(
                KEY_SUMMARY_TEMPLATE,
                DEFAULT_SUMMARY_TEMPLATE
            ).orEmpty().ifBlank { DEFAULT_SUMMARY_TEMPLATE },
            markdownTemplate = prefs.getString(
                KEY_MARKDOWN_TEMPLATE,
                DEFAULT_MARKDOWN_TEMPLATE
            ).orEmpty().ifBlank { DEFAULT_MARKDOWN_TEMPLATE },
            includeOngoing = prefs.getBoolean(KEY_INCLUDE_ONGOING, false),
            forwardExistingOnConnect = prefs.getBoolean(KEY_FORWARD_EXISTING, true),
            forwardOnlyWhenLocked = prefs.getBoolean(KEY_FORWARD_ONLY_WHEN_LOCKED, false),
            keepAliveEnabled = prefs.getBoolean(KEY_KEEP_ALIVE_ENABLED, true),
            recordRetentionDays = prefs.getInt(KEY_RECORD_RETENTION_DAYS, 30).coerceAtLeast(0)
        )
    }

    fun save(context: Context, settings: BridgeSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putString(KEY_APP_TOKEN, settings.appToken.trim())
            .putInt(KEY_APP_TOKEN_MODE, settings.appTokenMode)
            .putString(KEY_CUSTOM_APP_TOKEN, settings.customAppToken.trim())
            .putString(KEY_UID, settings.uid.trim())
            .putString(KEY_DEVICE_NAME, settings.deviceName.trim())
            .putBoolean(KEY_SUMMARY_SHOWS_FULL_CONTENT, settings.summaryShowsFullContent)
            .putInt(KEY_SUMMARY_STYLE, settings.summaryStyle)
            .putInt(KEY_MESSAGE_DETAIL_LEVEL, settings.messageDetailLevel)
            .putBoolean(KEY_SHOW_DEVICE_IN_MESSAGE, settings.showDeviceInMessage)
            .putBoolean(KEY_SHOW_EVENT_IN_MESSAGE, settings.showEventInMessage)
            .putBoolean(KEY_SHOW_PACKAGE_IN_MESSAGE, settings.showPackageInMessage)
            .putBoolean(KEY_SHOW_TIME_IN_MESSAGE, settings.showTimeInMessage)
            .putString(KEY_SUMMARY_TEMPLATE, settings.summaryTemplate.trim())
            .putString(KEY_MARKDOWN_TEMPLATE, settings.markdownTemplate.trim())
            .putBoolean(KEY_INCLUDE_ONGOING, settings.includeOngoing)
            .putBoolean(KEY_FORWARD_EXISTING, settings.forwardExistingOnConnect)
            .putBoolean(KEY_FORWARD_ONLY_WHEN_LOCKED, settings.forwardOnlyWhenLocked)
            .putBoolean(KEY_KEEP_ALIVE_ENABLED, settings.keepAliveEnabled)
            .putInt(KEY_RECORD_RETENTION_DAYS, settings.recordRetentionDays.coerceAtLeast(0))
            .apply()
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val component = ComponentName(context, NotificationForwarderService::class.java)
        return enabledListeners.split(':').any { it.equals(component.flattenToString(), true) }
    }
}
