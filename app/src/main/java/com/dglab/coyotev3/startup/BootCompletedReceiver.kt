package com.dglab.coyotev3.startup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dglab.coyotev3.MainActivity
import com.dglab.coyotev3.data.AppSettingsStore

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }

        val settingsStore = AppSettingsStore(context)
        if (!settingsStore.isAutoStartEnabled()) {
            return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(launchIntent)
    }
}
