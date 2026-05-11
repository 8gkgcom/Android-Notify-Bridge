# Android Notify Bridge

这个 Android App 通过 `NotificationListenerService` 读取本机通知，并调用 WxPusher 发送接口转发给指定 UID。

主要用途是给“双机党”把 Android 设备上的通知转发到 iPhone / iPad / Android 等其他设备上。接收端需要安装 iOS WxPusher客户端或者绑定微信 ClawBot。

如果你需要把 iOS 设备通知转发到 Android，推荐参考 [CatConnect](https://github.com/kmod-midori/CatConnect)。

## App 功能

- 监听 Android 通知栏的新通知，并通过 WxPusher 转发到指定 UID。
- 支持填写一个或多个 UID，方便转发给多个接收端。
- 支持默认 `appToken`，也支持在 App 内切换为自定义 `appToken`。
- 支持自定义设备名称，转发内容里可以显示通知来源设备。
- 支持测试发送，方便确认 WxPusher 配置是否可用。
- 支持打开系统通知监听授权页，并显示当前授权状态。
- 支持开关通知转发；关闭后保留权限，但不会发送消息。
- 支持“连接时转发现有通知”，在通知监听服务连接时转发当前仍活跃的通知。
- 支持过滤常驻通知、仅锁屏时转发、锁屏保活等行为设置。
- 支持调整推送标题和正文格式，包括设备名、事件类型、应用名、包名、时间、标题和内容等字段。
- 支持记录转发历史，并可设置记录保留周期或手动清理。

## 使用说明

- 默认不内置真实 `appToken` 和 `UID`；可以在源码里填入默认值，也可以首次安装后在 App 里修改。
- 点击“打开授权设置”，在系统通知监听设置里允许 `Android Notify Bridge`。
- 开关“转发通知”控制是否发送；关闭后权限仍保留，但服务不会提交消息。
- “连接时转发现有通知”会在通知监听服务连接时，把当前通知栏里还存在的通知发送一次。
- Android 不能读取授权之前已经消失的历史通知，只能读取授权后的新通知和当前活跃通知。

## 编译前配置

为了避免公开仓库泄露个人 WxPusher 凭证，源码里的默认配置已经留空。需要内置默认值时，修改下面几个位置：

```kotlin
// app/src/main/java/com/example/android_to_ios/AppSettings.kt
const val DEFAULT_APP_TOKEN = "AT_xxx"
const val DEFAULT_UID = "UID_xxx"
```

- `DEFAULT_APP_TOKEN`：WxPusher 应用的 `appToken`，格式通常是 `AT_...`。
- `DEFAULT_UID`：接收消息用户的 UID，格式通常是 `UID_...`。
- 不想把凭证写进源码时，可以保持为空，安装后在 App 的设置页手动填写。

如果要显示默认测试应用的关注二维码或关注链接，还需要修改：

```kotlin
// app/src/main/java/com/example/android_to_ios/MainActivity.kt
private const val WXPUSHER_QR_URL = "https://wxpusher.zjiecode.com/api/qrcode/xxx.jpg"
private const val WXPUSHER_FOLLOW_URL = "https://wxpusher.zjiecode.com/wxuser/?type=1&id=xxx#/follow"
```

这些值会绑定到你的 WxPusher 应用，公开发布前请确认没有填入私人账号的真实值。

## Wxpusher 发送接口

当前使用标准发送接口：

```http
POST https://wxpusher.zjiecode.com/api/send/message
Content-Type: application/json
```

请求体：

```json
{
  "appToken": "AT_xxx",
  "content": "通知内容",
  "contentType": 1,
  "summary": "Android通知：标题",
  "uids": ["UID_xxx"]
}
```
