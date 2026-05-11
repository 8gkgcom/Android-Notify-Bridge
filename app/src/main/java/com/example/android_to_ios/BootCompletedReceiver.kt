package com.example.android_to_ios

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val settings = AppSettings.read(context)
        if (settings.enabled && settings.keepAliveEnabled) {
            KeepAliveService.start(context)
        }
    }
}
