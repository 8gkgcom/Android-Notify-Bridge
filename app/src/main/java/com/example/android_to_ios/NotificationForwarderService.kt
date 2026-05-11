package com.example.android_to_ios

import android.app.Notification
import android.app.KeyguardManager
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.PowerManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class NotificationForwarderService : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val recentlySent = ConcurrentHashMap<String, Int>()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    override fun onListenerConnected() {
        val settings = AppSettings.read(this)
        if (settings.enabled && settings.keepAliveEnabled) {
            KeepAliveService.start(this)
        }
        if (!settings.enabled || !settings.forwardExistingOnConnect) return
        activeNotifications?.forEach { notification ->
            forward(notification, settings, "当前活跃通知")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        forward(sbn, AppSettings.read(this), "新通知")
    }

    private fun forward(
        sbn: StatusBarNotification,
        settings: BridgeSettings,
        eventName: String
    ) {
        if (!settings.enabled) return
        val uids = settings.uid.split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (settings.appToken.isBlank() || uids.isEmpty()) return
        if (!settings.includeOngoing && sbn.isOngoing) return
        if (sbn.packageName == packageName) return
        if (isLikelyWxPusherNotification(sbn)) {
            record(
                settings = settings,
                sbn = sbn,
                eventName = eventName,
                status = ForwardRecordStatus.SKIPPED,
                detail = "疑似 WxPusher 通知，避免循环转发"
            )
            return
        }
        if (settings.forwardOnlyWhenLocked && isDeviceInUseAndUnlocked()) {
            record(
                settings = settings,
                sbn = sbn,
                eventName = eventName,
                status = ForwardRecordStatus.SKIPPED,
                detail = "手机正在使用且未锁屏，按规则跳过"
            )
            return
        }

        val notificationData = buildNotificationData(sbn, eventName, settings)
        val message = renderTemplate(
            settings.markdownTemplate.ifBlank { AppSettings.DEFAULT_MARKDOWN_TEMPLATE },
            notificationData
        )
        val dedupeKey = "${sbn.key}:${message.hashCode()}"
        if (recentlySent.put(dedupeKey, message.hashCode()) != null) return
        if (recentlySent.size > 200) {
            recentlySent.keys.take(80).forEach { recentlySent.remove(it) }
        }

        val summaryTitle = if (settings.summaryShowsFullContent) {
            buildFullSummaryTitle(notificationData)
        } else {
            notificationData["title"].orEmpty()
        }
        val summary = renderTemplate(
            settings.summaryTemplate.ifBlank { AppSettings.DEFAULT_SUMMARY_TEMPLATE },
            notificationData + ("title" to summaryTitle)
        )

        executor.execute {
            val result = runCatching {
                WxpusherClient.sendMarkdown(
                    appToken = settings.appToken,
                    uids = uids,
                    summary = summary,
                    markdown = message,
                    verifyPayType = 0
                )
            }
            recordFromResult(settings, sbn, eventName, result, uids.size)
        }
    }

    private fun buildNotificationData(
        sbn: StatusBarNotification,
        eventName: String,
        settings: BridgeSettings
    ): Map<String, String> {
        val notification = sbn.notification
        val title = extractText(notification, Notification.EXTRA_TITLE)
            .ifBlank { getAppLabel(sbn.packageName) }
        val subtitle = extractText(notification, Notification.EXTRA_SUB_TEXT)
        val content = extractText(notification, Notification.EXTRA_TEXT)
        val bigContent = extractText(notification, Notification.EXTRA_BIG_TEXT)
        val textLines = notification.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()
        val linesBlock = buildList {
            addIfPresent(this, "**副标题**", subtitle)
            if (textLines.isNotEmpty()) {
                add("**多行内容**：")
                textLines.forEach { add("- $it") }
            }
        }.joinToString("\n")
        return mapOf(
            "device" to settings.deviceName,
            "event" to eventName,
            "app" to getAppLabel(sbn.packageName),
            "package" to sbn.packageName,
            "time" to timeFormat.format(Date(sbn.postTime)),
            "title" to title,
            "subtitle" to subtitle,
            "content" to content.ifBlank { bigContent },
            "bigContent" to bigContent,
            "summaryContent" to content.ifBlank { bigContent }.ifBlank { title },
            "lines" to linesBlock
        )
    }

    private fun buildFullSummaryTitle(data: Map<String, String>): String {
        val chunks = listOfNotNull(
            data["title"]?.takeIf { it.isNotBlank() },
            data["subtitle"]?.takeIf { it.isNotBlank() },
            data["content"]?.takeIf { it.isNotBlank() },
            data["bigContent"]?.takeIf { it.isNotBlank() }
        )
        return if (chunks.isNotEmpty()) chunks.joinToString(" ") else data["app"].orEmpty()
    }

    private fun renderTemplate(template: String, data: Map<String, String>): String {
        var output = template
        data.forEach { (key, value) ->
            output = output.replace("{$key}", value)
        }
        return output
            .replace("{lines}", data["lines"].orEmpty())
            .lineSequence()
            .filterNot { it.matches(Regex("""^\*\*.+\*\*：\s*$""")) }
            .joinToString("\n")
            .trim()
    }

    private fun recordFromResult(
        settings: BridgeSettings,
        sbn: StatusBarNotification,
        eventName: String,
        result: Result<SendResult>,
        recipientCount: Int
    ) {
        val sendResult = result.getOrNull()
        val status = when {
            result.isSuccess && sendResult?.success == true -> ForwardRecordStatus.FORWARDED
            else -> ForwardRecordStatus.FAILED
        }
        val detail = when {
            result.isSuccess && sendResult?.success == true -> "已发送到 $recipientCount 个接收者"
            result.isSuccess -> "HTTP ${sendResult?.code ?: -1} ${sendResult?.body.orEmpty()}"
            else -> result.exceptionOrNull()?.message ?: "发送异常"
        }
        record(settings, sbn, eventName, status, detail)
    }

    private fun record(
        settings: BridgeSettings,
        sbn: StatusBarNotification,
        eventName: String,
        status: ForwardRecordStatus,
        detail: String
    ) {
        val notification = sbn.notification
        val title = extractText(notification, Notification.EXTRA_TITLE)
            .ifBlank { getAppLabel(sbn.packageName) }
        val preview = extractText(notification, Notification.EXTRA_TEXT)
            .ifBlank { extractText(notification, Notification.EXTRA_BIG_TEXT) }
            .take(180)
        NotificationForwardRecordStore.append(
            context = this,
            record = NotificationForwardRecord(
                timeMillis = System.currentTimeMillis(),
                deviceName = settings.deviceName,
                appName = getAppLabel(sbn.packageName),
                packageName = sbn.packageName,
                title = "[$eventName] $title",
                contentPreview = preview,
                status = status,
                detail = detail
            ),
            retentionDays = settings.recordRetentionDays
        )
    }

    private fun isDeviceInUseAndUnlocked(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return powerManager.isInteractive && !keyguardManager.isKeyguardLocked
    }

    private fun addIfPresent(lines: MutableList<String>, label: String, value: String) {
        if (value.isNotBlank()) lines += "$label：$value"
    }

    private fun extractText(notification: Notification, key: String): String {
        return notification.extras.getCharSequence(key)?.toString()?.trim().orEmpty()
    }

    private fun isLikelyWxPusherNotification(sbn: StatusBarNotification): Boolean {
        val appLabel = getAppLabel(sbn.packageName)
        val notification = sbn.notification
        val textParts = buildList {
            add(appLabel)
            add(sbn.packageName)
            add(extractText(notification, Notification.EXTRA_TITLE))
            add(extractText(notification, Notification.EXTRA_TEXT))
            add(extractText(notification, Notification.EXTRA_BIG_TEXT))
            add(extractText(notification, Notification.EXTRA_SUB_TEXT))
            notification.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.forEach { add(it?.toString().orEmpty()) }
        }
        return textParts.any { part ->
            val text = part.lowercase(Locale.ROOT)
            text.contains("wxpusher") || text.contains("wx pusher") || text.contains("zjiecode")
        }
    }

    private fun getAppLabel(packageName: String): String {
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
    }
}
