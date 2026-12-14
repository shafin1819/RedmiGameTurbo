package com.redmi.gameturbo

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

object Sh {
    @Volatile var svc: IShellService? = null
    val bound = MutableStateFlow(false)
    private var binding = false

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName, b: IBinder) {
            svc = IShellService.Stub.asInterface(b); binding = false; bound.value = svc != null
        }

        override fun onServiceDisconnected(n: ComponentName) {
            svc = null; binding = false; bound.value = false
        }
    }

    fun available(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun granted(): Boolean = try {
        available() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    fun request() { try { Shizuku.requestPermission(7) } catch (_: Throwable) {} }

    fun bind(ctx: Context) {
        if (svc != null || binding || !granted()) return
        try {
            binding = true
            val a = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShellService::class.java.name))
                .daemon(false).processNameSuffix("shell").version(BuildConfig.VERSION_CODE)
            Shizuku.bindUserService(a, conn)
        } catch (_: Throwable) { binding = false }
    }

    fun sh(cmd: String): String = try { svc?.exec(cmd) ?: "" } catch (_: Throwable) { "" }

    fun touch(action: Int, x: Float, y: Float, down: Long) {
        try { svc?.inject(action, x, y, down, 9) } catch (_: Throwable) {}
    }

    suspend fun grantAll(ctx: Context) {
        withTimeoutOrNull(6000) { bound.first { it } } ?: return
        val p = ctx.packageName
        withContext(Dispatchers.IO) {
            sh(
                "pm grant $p android.permission.RECORD_AUDIO; pm grant $p android.permission.POST_NOTIFICATIONS; " +
                    "appops set $p WRITE_SETTINGS allow; appops set $p SYSTEM_ALERT_WINDOW allow; appops set $p GET_USAGE_STATS allow; " +
                    "cmd notification allow_listener $p/com.redmi.gameturbo.BulletListener; dumpsys deviceidle whitelist +$p"
            )
        }
    }
}
