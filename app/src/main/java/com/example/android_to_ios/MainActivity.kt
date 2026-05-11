package com.example.android_to_ios

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.android_to_ios.ui.theme.Android_to_iosTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.OutputStream
import java.net.URL

private data class RetentionOption(val days: Int, val label: String)

private val RETENTION_OPTIONS = listOf(
    RetentionOption(0, "永久"),
    RetentionOption(7, "7 天"),
    RetentionOption(30, "30 天"),
    RetentionOption(90, "90 天")
)

@Composable
private fun glassCardColors() = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
)

private enum class ScreenSection {
    SETTINGS,
    RECORDS,
    APP_TOKEN
}

class MainActivity : ComponentActivity() {
    private var notificationAccessGranted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        updateNotificationAccessState()
        setContent {
            Android_to_iosTheme {
                BridgeScreen(
                    notificationAccessGranted = notificationAccessGranted,
                    openNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    refreshNotificationAccess = ::updateNotificationAccessState
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateNotificationAccessState()
        syncKeepAliveService(this, AppSettings.read(this))
    }

    private fun updateNotificationAccessState() {
        notificationAccessGranted = AppSettings.isNotificationListenerEnabled(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BridgeScreen(
    notificationAccessGranted: Boolean,
    openNotificationSettings: () -> Unit,
    refreshNotificationAccess: () -> Unit
) {
    val context = LocalContext.current
    val savedSettings = remember { AppSettings.read(context) }
    var section by remember { mutableStateOf(ScreenSection.SETTINGS) }
    var enabled by remember { mutableStateOf(savedSettings.enabled) }
    var appTokenMode by remember { mutableStateOf(savedSettings.appTokenMode) }
    var customAppToken by remember { mutableStateOf(savedSettings.customAppToken) }
    var uid by remember { mutableStateOf(savedSettings.uid) }
    var deviceName by remember { mutableStateOf(savedSettings.deviceName) }
    var summaryStyle by remember { mutableStateOf(savedSettings.summaryStyle) }
    var messageDetailLevel by remember { mutableStateOf(savedSettings.messageDetailLevel) }
    var showDeviceInMessage by remember { mutableStateOf(savedSettings.showDeviceInMessage) }
    var showEventInMessage by remember { mutableStateOf(savedSettings.showEventInMessage) }
    var showPackageInMessage by remember { mutableStateOf(savedSettings.showPackageInMessage) }
    var showTimeInMessage by remember { mutableStateOf(savedSettings.showTimeInMessage) }
    var includeOngoing by remember { mutableStateOf(savedSettings.includeOngoing) }
    var forwardExisting by remember { mutableStateOf(savedSettings.forwardExistingOnConnect) }
    var forwardOnlyWhenLocked by remember { mutableStateOf(savedSettings.forwardOnlyWhenLocked) }
    var keepAliveEnabled by remember { mutableStateOf(savedSettings.keepAliveEnabled) }
    var recordRetentionDays by remember { mutableStateOf(savedSettings.recordRetentionDays) }
    var records by remember {
        mutableStateOf(NotificationForwardRecordStore.load(context, recordRetentionDays))
    }
    var retentionMenuExpanded by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("等待保存配置并开启通知监听权限") }
    var sending by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    fun refreshRecords() {
        records = NotificationForwardRecordStore.load(context, recordRetentionDays)
    }

    LaunchedEffect(Unit) {
        NotificationRecordEvents.updates.collect {
            refreshRecords()
        }
    }

    LaunchedEffect(recordRetentionDays) {
        refreshRecords()
    }

    LaunchedEffect(section) {
        scrollState.scrollTo(0)
    }

    fun currentSettings() = BridgeSettings(
        enabled = enabled,
        appToken = if (appTokenMode == AppSettings.APP_TOKEN_MODE_DEFAULT) {
            AppSettings.DEFAULT_APP_TOKEN
        } else {
            customAppToken.ifBlank { AppSettings.DEFAULT_APP_TOKEN }
        },
        appTokenMode = appTokenMode,
        customAppToken = customAppToken,
        uid = uid,
        deviceName = deviceName.ifBlank { AppSettings.defaultDeviceName() },
        summaryShowsFullContent = summaryStyle == AppSettings.SUMMARY_STYLE_FULL,
        summaryStyle = summaryStyle,
        messageDetailLevel = messageDetailLevel,
        showDeviceInMessage = showDeviceInMessage,
        showEventInMessage = showEventInMessage,
        showPackageInMessage = showPackageInMessage,
        showTimeInMessage = showTimeInMessage,
        summaryTemplate = buildSummaryTemplate(summaryStyle),
        markdownTemplate = buildMarkdownTemplate(
            detailLevel = messageDetailLevel,
            showDevice = showDeviceInMessage,
            showEvent = showEventInMessage,
            showPackage = showPackageInMessage,
            showTime = showTimeInMessage
        ),
        includeOngoing = includeOngoing,
        forwardExistingOnConnect = forwardExisting,
        forwardOnlyWhenLocked = forwardOnlyWhenLocked,
        keepAliveEnabled = keepAliveEnabled,
        recordRetentionDays = recordRetentionDays
    )

    fun saveSettings(showToast: Boolean = true) {
        val settings = currentSettings()
        AppSettings.save(context, settings)
        syncKeepAliveService(context, settings)
        refreshRecords()
        statusText = "配置已保存"
        if (showToast) Toast.makeText(context, "配置已保存", Toast.LENGTH_SHORT).show()
    }

    BackHandler(enabled = section != ScreenSection.SETTINGS) {
        section = ScreenSection.SETTINGS
    }

    val usesDefaultAppToken = appTokenMode == AppSettings.APP_TOKEN_MODE_DEFAULT

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF9FBFF),
                        Color(0xFFF2F7FF),
                        Color(0xFFF8F5FF)
                    )
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = "安卓通知转发",
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "安卓通知转发",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            if (!notificationAccessGranted) {
                StatusCard(
                    enabled = enabled,
                    openNotificationSettings = openNotificationSettings,
                    refreshNotificationAccess = refreshNotificationAccess
                )
            }

            when (section) {
                ScreenSection.SETTINGS -> {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = glassCardColors()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Smartphone, contentDescription = null)
                                Text(
                                    text = "转发设置",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "填写自己的 UID 和设备名字；App Token 可以在下拉里切换默认或自定义。",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedTextField(
                                value = uid,
                                onValueChange = { uid = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("你的 UID") },
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = deviceName,
                                onValueChange = { deviceName = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("设备名字") },
                                singleLine = true
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = openNotificationSettings,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = null)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("通知权限")
                                }
                                OutlinedButton(
                                    onClick = { section = ScreenSection.APP_TOKEN },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Link, contentDescription = null)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("App Token")
                                }
                            }
                            MessageFormatCard(
                                summaryStyle = summaryStyle,
                                onSummaryStyleChange = { summaryStyle = it },
                                detailLevel = messageDetailLevel,
                                onDetailLevelChange = { messageDetailLevel = it },
                                showDevice = showDeviceInMessage,
                                onShowDeviceChange = { showDeviceInMessage = it },
                                showEvent = showEventInMessage,
                                onShowEventChange = { showEventInMessage = it },
                                showPackage = showPackageInMessage,
                                onShowPackageChange = { showPackageInMessage = it },
                                showTime = showTimeInMessage,
                                onShowTimeChange = { showTimeInMessage = it }
                            )
                            HorizontalDivider()
                            SettingSwitch(
                                title = "转发通知",
                                description = "关闭后服务仍保留权限，但不会发送到 WxPusher",
                                checked = enabled,
                                onCheckedChange = { enabled = it }
                            )
                            SettingSwitch(
                                title = "仅锁屏时转发",
                                description = "手机正在使用且未锁屏时，通知不会转发",
                                checked = forwardOnlyWhenLocked,
                                onCheckedChange = { forwardOnlyWhenLocked = it }
                            )
                            SettingSwitch(
                                title = "转发常驻通知",
                                description = "会包含下载、播放、前台服务等常驻通知",
                                checked = includeOngoing,
                                onCheckedChange = { includeOngoing = it }
                            )
                            SettingSwitch(
                                title = "连接时转发现有通知",
                                description = "授权或系统重连服务时，把当前通知栏里还存在的通知发送一次",
                                checked = forwardExisting,
                                onCheckedChange = { forwardExisting = it }
                            )
                            SettingSwitch(
                                title = "锁屏保活",
                                description = "保持一个前台服务，提升锁屏后持续工作的稳定性",
                                checked = keepAliveEnabled,
                                onCheckedChange = { keepAliveEnabled = it }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { saveSettings() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("保存")
                                }
                                OutlinedButton(
                                    onClick = {
                                        saveSettings(showToast = false)
                                        sending = true
                                        statusText = "正在发送测试消息..."
                                        Thread {
                                            val now = SimpleDateFormat(
                                                "yyyy-MM-dd HH:mm:ss",
                                                Locale.getDefault()
                                            ).format(Date())
                                            val result = runCatching {
                                                WxpusherClient.sendMarkdown(
                                                    appToken = currentSettings().appToken.trim(),
                                                    uids = uid
                                                        .split(',', '\n', ';')
                                                        .map { it.trim() }
                                                        .filter { it.isNotEmpty() },
                                                    summary = "测试消息",
                                                    markdown = buildString {
                                                        appendLine("测试消息发送成功")
                                                        appendLine()
                                                        appendLine("设备：${currentSettings().deviceName}")
                                                        appendLine("时间：$now")
                                                    }
                                                )
                                            }
                                            (context as? ComponentActivity)?.runOnUiThread {
                                                sending = false
                                                statusText = result.fold(
                                                    onSuccess = {
                                                        if (it.success) {
                                                            "测试消息已提交：HTTP ${it.code}"
                                                        } else {
                                                            "测试消息失败：HTTP ${it.code} ${it.body}"
                                                        }
                                                    },
                                                    onFailure = { "测试消息异常：${it.message}" }
                                                )
                                            }
                                        }.start()
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = !sending
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(if (sending) "发送中" else "测试发送")
                                }
                            }
                            OutlinedButton(
                                onClick = { section = ScreenSection.RECORDS },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.History, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("查看通知记录")
                            }
                        }
                    }

                    if (usesDefaultAppToken) {
                        FollowEntryCard(onOpenLink = { openUrl(context, WXPUSHER_FOLLOW_URL) })
                        QrEntryCard(
                            onSaveImage = {
                                saveQrImage(
                                    context = context,
                                    imageUrl = WXPUSHER_QR_URL,
                                    onResult = { statusText = it }
                                )
                            }
                        )
                    }

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ScreenSection.RECORDS -> RecordsScreen(
                    records = records,
                    retentionDays = recordRetentionDays,
                    retentionMenuExpanded = retentionMenuExpanded,
                    onRetentionMenuToggle = { retentionMenuExpanded = it },
                    onRetentionSelected = {
                        recordRetentionDays = it
                        retentionMenuExpanded = false
                        saveSettings(showToast = false)
                        statusText = "已更新保留周期"
                    },
                    onClear = {
                        NotificationForwardRecordStore.clear(context)
                        refreshRecords()
                        statusText = "记录已清理"
                    },
                    onRefresh = { refreshRecords() },
                    onBack = { section = ScreenSection.SETTINGS }
                )

                ScreenSection.APP_TOKEN -> AppTokenScreen(
                    appTokenMode = appTokenMode,
                    customAppToken = customAppToken,
                    onAppTokenModeChange = { appTokenMode = it },
                    onCustomAppTokenChange = { customAppToken = it },
                    onResetToken = {
                        appTokenMode = AppSettings.APP_TOKEN_MODE_DEFAULT
                        saveSettings(showToast = false)
                        statusText = "已恢复测试 App Token"
                    },
                    onOpenOfficialSite = { openUrl(context, WXPUSHER_HOME_URL) },
                    onOpenFollowLink = { openUrl(context, WXPUSHER_FOLLOW_URL) },
                    onSaveQrImage = {
                        saveQrImage(
                            context = context,
                            imageUrl = WXPUSHER_QR_URL,
                            onResult = { statusText = it }
                        )
                    },
                    onSave = { saveSettings() },
                    onBack = { section = ScreenSection.SETTINGS }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
        }
    }
}

private const val WXPUSHER_QR_URL =
    ""
private const val WXPUSHER_FOLLOW_URL =
    ""
private const val WXPUSHER_HOME_URL = "https://wxpusher.zjiecode.com/"

private fun buildSummaryTemplate(summaryStyle: Int): String {
    return when (summaryStyle) {
        AppSettings.SUMMARY_STYLE_APP_TITLE -> "{app}：{title}"
        AppSettings.SUMMARY_STYLE_TITLE_ONLY -> "{title}"
        AppSettings.SUMMARY_STYLE_FULL -> "{device}：{title}"
        AppSettings.SUMMARY_STYLE_APP_CONTENT -> "{app}：{summaryContent}"
        else -> "{device}：{title}"
    }
}

private fun buildMarkdownTemplate(
    detailLevel: Int,
    showDevice: Boolean,
    showEvent: Boolean,
    showPackage: Boolean,
    showTime: Boolean
): String {
    val lines = mutableListOf<String>()
    if (showDevice) lines += "**设备**：{device}"
    if (showEvent) lines += "**事件**：{event}"
    lines += "**应用**：{app}"
    if (showPackage) lines += "**包名**：{package}"
    if (showTime) lines += "**时间**：{time}"
    lines += "**标题**：{title}"
    lines += "**内容**：{content}"
    if (detailLevel >= AppSettings.MESSAGE_DETAIL_STANDARD) {
        lines += "{lines}"
    }
    if (detailLevel >= AppSettings.MESSAGE_DETAIL_FULL) {
        lines += "**长内容**：{bigContent}"
    }
    return lines.joinToString("\n")
}

private fun syncKeepAliveService(context: Context, settings: BridgeSettings) {
    if (settings.enabled && settings.keepAliveEnabled) {
        KeepAliveService.start(context)
    } else {
        KeepAliveService.stop(context)
    }
}

@Composable
private fun StatusCard(
    enabled: Boolean,
    openNotificationSettings: () -> Unit,
    refreshNotificationAccess: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "通知监听权限未开启",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "需要在系统设置中允许安卓通知转发读取通知。",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = openNotificationSettings) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("打开授权设置")
                }
                OutlinedButton(onClick = refreshNotificationAccess) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("刷新状态")
                }
            }
        }
    }
}

@Composable
private fun AppTokenScreen(
    appTokenMode: Int,
    customAppToken: String,
    onAppTokenModeChange: (Int) -> Unit,
    onCustomAppTokenChange: (String) -> Unit,
    onResetToken: () -> Unit,
    onOpenOfficialSite: () -> Unit,
    onOpenFollowLink: () -> Unit,
    onSaveQrImage: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    var modeMenuExpanded by remember { mutableStateOf(false) }
    val modeLabel = when (appTokenMode) {
        AppSettings.APP_TOKEN_MODE_CUSTOM -> "自定义"
        else -> "默认"
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text("返回")
        }
        Card(
            shape = RoundedCornerShape(8.dp),
            colors = glassCardColors()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null)
                    Text(
                        text = "App Token",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "选择 WxPusher 发送凭证来源。默认 token 用于快速测试，正式使用建议到 WxPusher 官网创建自己的应用。",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = if (appTokenMode == AppSettings.APP_TOKEN_MODE_DEFAULT) {
                        "当前是默认测试应用，用户需要先通过下面的二维码或链接关注应用。"
                    } else {
                        "官网标准接入流程：创建应用获取 appToken，用户关注应用后取得 UID，再用 appToken + UID 发送消息。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box {
                    OutlinedButton(
                        onClick = { modeMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("当前模式：$modeLabel")
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = modeMenuExpanded,
                        onDismissRequest = { modeMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("默认（内置测试 token）") },
                            onClick = {
                                modeMenuExpanded = false
                                onAppTokenModeChange(AppSettings.APP_TOKEN_MODE_DEFAULT)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("自定义") },
                            onClick = {
                                modeMenuExpanded = false
                                onAppTokenModeChange(AppSettings.APP_TOKEN_MODE_CUSTOM)
                            }
                        )
                    }
                }
                if (appTokenMode == AppSettings.APP_TOKEN_MODE_CUSTOM) {
                    OutlinedTextField(
                        value = customAppToken,
                        onValueChange = onCustomAppTokenChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("你的 WxPusher App Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                } else {
                    Text(
                        text = "当前使用内置测试 token。下面会显示这个测试应用对应的关注入口。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DefaultTokenBindingGuideContent(
                        onOpenFollowLink = onOpenFollowLink,
                        onSaveQrImage = onSaveQrImage
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(onClick = onSave, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("保存")
                    }
                    OutlinedButton(onClick = onResetToken, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("使用测试")
                    }
                }
                OutlinedButton(onClick = onOpenOfficialSite, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Link, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("打开 WxPusher 官网")
                }
            }
        }
    }
}

@Composable
private fun DefaultTokenBindingGuideContent(
    onOpenFollowLink: () -> Unit,
    onSaveQrImage: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider()
        Text(
            text = "默认应用绑定说明",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "需要用户先关注这个测试应用，应用才能把消息推送给对应 UID。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "动态二维码",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "二维码链接固定，但图片内容会动态变化；打印或截图一段时间后会过期，建议保存最新图片。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        QrPreview(onSaveImage = onSaveQrImage)
        HorizontalDivider()
        Text(
            text = "链接关注",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "也可以打开永久有效的关注链接，转发给用户完成关注。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onOpenFollowLink, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Link, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text("打开关注链接")
        }
    }
}

@Composable
private fun QrPreview(onSaveImage: () -> Unit) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(WXPUSHER_QR_URL)
            .crossfade(true)
            .build(),
        contentDescription = "WxPusher 动态二维码",
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
        contentScale = ContentScale.Fit
    )
    Button(onClick = onSaveImage, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Save, contentDescription = null)
        Spacer(modifier = Modifier.size(8.dp))
        Text("保存二维码图片")
    }
}

@Composable
private fun MessageFormatCard(
    summaryStyle: Int,
    onSummaryStyleChange: (Int) -> Unit,
    detailLevel: Int,
    onDetailLevelChange: (Int) -> Unit,
    showDevice: Boolean,
    onShowDeviceChange: (Boolean) -> Unit,
    showEvent: Boolean,
    onShowEventChange: (Boolean) -> Unit,
    showPackage: Boolean,
    onShowPackageChange: (Boolean) -> Unit,
    showTime: Boolean,
    onShowTimeChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = glassCardColors()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Text(
                    text = "消息样式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "选择推送到微信里的标题和正文展示方式，不需要填写代码。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChoiceGroup(
                title = "标题样式",
                selected = summaryStyle,
                options = listOf(
                    ChoiceOption(AppSettings.SUMMARY_STYLE_DEVICE_TITLE, "设备+标题"),
                    ChoiceOption(AppSettings.SUMMARY_STYLE_APP_TITLE, "应用+标题"),
                    ChoiceOption(AppSettings.SUMMARY_STYLE_APP_CONTENT, "应用+内容"),
                    ChoiceOption(AppSettings.SUMMARY_STYLE_TITLE_ONLY, "只显示标题"),
                    ChoiceOption(AppSettings.SUMMARY_STYLE_FULL, "显示完整内容")
                ),
                onSelected = onSummaryStyleChange
            )
            ChoiceGroup(
                title = "正文详细程度",
                selected = detailLevel,
                options = listOf(
                    ChoiceOption(AppSettings.MESSAGE_DETAIL_COMPACT, "简洁"),
                    ChoiceOption(AppSettings.MESSAGE_DETAIL_STANDARD, "标准"),
                    ChoiceOption(AppSettings.MESSAGE_DETAIL_FULL, "完整")
                ),
                onSelected = onDetailLevelChange
            )
            SettingSwitch(
                title = "正文显示设备名",
                description = "多台手机转发时更容易区分来源",
                checked = showDevice,
                onCheckedChange = onShowDeviceChange
            )
            SettingSwitch(
                title = "正文显示事件类型",
                description = "例如新通知、当前活跃通知",
                checked = showEvent,
                onCheckedChange = onShowEventChange
            )
            SettingSwitch(
                title = "正文显示包名",
                description = "排查通知来源时有用，不需要可关闭",
                checked = showPackage,
                onCheckedChange = onShowPackageChange
            )
            SettingSwitch(
                title = "正文显示时间",
                description = "显示这条通知在手机上的产生时间",
                checked = showTime,
                onCheckedChange = onShowTimeChange
            )
        }
    }
}

private data class ChoiceOption(val value: Int, val label: String)

@Composable
private fun ChoiceGroup(
    title: String,
    selected: Int,
    options: List<ChoiceOption>,
    onSelected: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        options.chunked(2).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowOptions.forEach { option ->
                    val selectedOption = selected == option.value
                    val modifier = Modifier.weight(1f)
                    if (selectedOption) {
                        Button(
                            onClick = { onSelected(option.value) },
                            modifier = modifier
                        ) {
                            Text(option.label)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelected(option.value) },
                            modifier = modifier
                        ) {
                            Text(option.label)
                        }
                    }
                }
                if (rowOptions.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RecordManagementCard(
    records: List<NotificationForwardRecord>,
    retentionDays: Int,
    onRetentionMenuToggle: (Boolean) -> Unit,
    retentionMenuExpanded: Boolean,
    onRetentionSelected: (Int) -> Unit,
    onClear: () -> Unit,
    onRefresh: () -> Unit
) {
    val retentionLabel = RETENTION_OPTIONS.firstOrNull { it.days == retentionDays }?.label
        ?: "${retentionDays} 天"
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = glassCardColors()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "通知转发记录",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "会记录每次转发、跳过和失败的结果。当前保留周期：$retentionLabel。",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    OutlinedButton(onClick = { onRetentionMenuToggle(true) }) {
                        Icon(Icons.Default.History, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("保留周期")
                    }
                    DropdownMenu(
                        expanded = retentionMenuExpanded,
                        onDismissRequest = { onRetentionMenuToggle(false) }
                    ) {
                        RETENTION_OPTIONS.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = { onRetentionSelected(option.days) }
                            )
                        }
                    }
                }
                OutlinedButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("刷新")
                }
                Button(onClick = onClear) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("清理")
                }
            }
            if (records.isEmpty()) {
                Text(
                    text = "暂无记录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                records.take(10).forEach { record ->
                    RecordItemCard(record = record)
                }
                if (records.size > 10) {
                    Text(
                        text = "仅展示最新 10 条，共 ${records.size} 条",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordItemCard(record: NotificationForwardRecord) {
    val statusText = when (record.status) {
        ForwardRecordStatus.FORWARDED -> "已转发"
        ForwardRecordStatus.SKIPPED -> "已跳过"
        ForwardRecordStatus.FAILED -> "失败"
    }
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = glassCardColors()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = record.deviceName.ifBlank { "未命名设备" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = record.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (record.contentPreview.isNotBlank()) {
                Text(
                    text = record.contentPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = record.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecordsScreen(
    records: List<NotificationForwardRecord>,
    retentionDays: Int,
    retentionMenuExpanded: Boolean,
    onRetentionMenuToggle: (Boolean) -> Unit,
    onRetentionSelected: (Int) -> Unit,
    onClear: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("返回")
            }
        }
        RecordManagementCard(
            records = records,
            retentionDays = retentionDays,
            onRetentionMenuToggle = onRetentionMenuToggle,
            retentionMenuExpanded = retentionMenuExpanded,
            onRetentionSelected = onRetentionSelected,
            onClear = onClear,
            onRefresh = onRefresh
        )
    }
}

@Composable
private fun QrEntryCard(onSaveImage: () -> Unit) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = glassCardColors()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "关注二维码",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "需要用户通过下面的方式关注你的应用，你才可以给他发消息。这个二维码是动态的，截图和打印一段时间后会过期。",
                style = MaterialTheme.typography.bodyMedium
            )
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(WXPUSHER_QR_URL)
                    .crossfade(true)
                    .build(),
                contentDescription = "WxPusher 动态二维码",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentScale = ContentScale.Fit
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onSaveImage) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("保存二维码图片")
                }
            }
        }
    }
}

@Composable
private fun FollowEntryCard(onOpenLink: () -> Unit) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = glassCardColors()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "链接关注",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "你也可以直接转发下面这个永久有效的链接给用户。用户点开后可以查看应用介绍并直接关注应用；如果用户没关注 WxPusher，会先引导他关注官方微信。",
                style = MaterialTheme.typography.bodyMedium
            )
            SelectionContainer {
                Text(
                    text = WXPUSHER_FOLLOW_URL,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOpenLink) {
                    Icon(Icons.Default.Link, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("打开链接")
                }
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

private fun saveQrImage(
    context: Context,
    imageUrl: String,
    onResult: (String) -> Unit
) {
    Thread {
        val result = runCatching {
            val fileName = "wxpusher_qr_${System.currentTimeMillis()}.jpg"
            val values = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${android.os.Environment.DIRECTORY_PICTURES}/AndroidNotifyBridge"
                )
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: error("无法创建图片保存位置")
            context.contentResolver.openOutputStream(uri)?.use { output ->
                URL(imageUrl).openStream().use { input ->
                    input.copyTo(output)
                }
            } ?: error("无法写入图片文件")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val completeValues = android.content.ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, completeValues, null, null)
            }
            "二维码已保存到相册"
        }.getOrElse { "保存失败：${it.message}" }
        (context as? ComponentActivity)?.runOnUiThread {
            onResult(result)
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }.start()
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
