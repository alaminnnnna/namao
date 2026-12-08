package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NamaoApp

class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? NamaoApp ?: return
        when (intent?.action) {
            ACTION_PAUSE_ALL -> app.container.downloadCoordinator.pauseAll()
            ACTION_RESUME_ALL -> app.container.downloadCoordinator.resumeAll()
        }
    }

    companion object {
        const val ACTION_PAUSE_ALL = "com.example.action.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.example.action.RESUME_ALL"
    }
}
