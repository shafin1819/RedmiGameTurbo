package com.redmi.gameturbo

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try { c.startForegroundService(Intent(c, GameService::class.java)) } catch (_: Throwable) {}
    }
}

class CaptureActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val m = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(m.createScreenCaptureIntent(), 77)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(r: Int, res: Int, d: Intent?) {
        super.onActivityResult(r, res, d)
        if (res == RESULT_OK && d != null) GameService.inst?.startLens(res, d) else Core.edit { it.copy(zoom = 0) }
        finish()
    }
}

class BulletListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Core.inGame.value || !Core.profile.value.bullet || sbn.packageName == packageName) return
        val e = sbn.notification.extras
        val t = (e.getCharSequence("android.title") ?: "").toString()
        val x = (e.getCharSequence("android.text") ?: "").toString()
        if (t.isNotBlank() || x.isNotBlank()) Bullets.flow.tryEmit("$t  $x".trim())
    }
}
