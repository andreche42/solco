package io.github.andreche42.solco

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreche42.solco.data.Updates
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * When a newer version is out, a notification says so, once. Getting it is up to the owner; see [Updates].
 *
 * It looks only while the app is open: closed, Solco does nothing at all.
 */
class UpdateNews(private val context: Context, private val updates: Updates) {
    private val preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val current = BuildConfig.VERSION_NAME
    private var lastLook: Long? = null

    /** The Play Store looks after the apps that come from it. */
    val offered = !fromPlayStore()

    private val mutableOn = MutableStateFlow(offered && preferences.getBoolean("on", true))
    val on = mutableOn.asStateFlow()

    private val mutableAvailable = MutableStateFlow(preferences.getString("available", null)?.takeIf { Updates.isNewer(it, current) })
    val available = mutableAvailable.asStateFlow()

    private val mutableAsk = MutableStateFlow(on.value && !mayNotify() && !preferences.getBoolean("asked", false))

    /** Whether it's time to ask, once, for the permission to send notifications. */
    val ask = mutableAsk.asStateFlow()

    fun turn(on: Boolean) {
        preferences.edit { putBoolean("on", on) }
        mutableOn.value = on
    }

    fun asked() {
        preferences.edit { putBoolean("asked", true) }
        mutableAsk.value = false
    }

    fun mayNotify() = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Looks when the app is opened, but not again at every turn of the phone. */
    suspend fun opened() {
        val now = SystemClock.elapsedRealtime()
        if (!on.value || lastLook?.let { now - it < PAUSE } == true) return
        lastLook = now
        try {
            look()
        } catch (e: IOException) {
            Log.i("Solco", "No update check now: ${e.message}") // there will be another time
        }
    }

    /** Solco 0.1.0 also looked once a day while closed, and Android would remember that. */
    fun forgetDailyLook() = context.getSystemService(JobScheduler::class.java).cancelAll()

    suspend fun look() {
        val version = updates.newerThan(current)
        preferences.edit { putString("available", version) }
        mutableAvailable.value = version
        if (version != null && mayNotify() && version != preferences.getString("notified", null)) {
            notify(version)
            preferences.edit { putString("notified", version) }
        }
    }

    private fun notify(version: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.updates), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val page = PendingIntent.getActivity(
            context, 0, Intent(Intent.ACTION_VIEW, Updates.PAGE.toUri()), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_album)
                .setContentTitle(context.getString(R.string.update_title, version))
                .setContentText(context.getString(R.string.update_detail))
                .setContentIntent(page)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun fromPlayStore(): Boolean {
        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null // only in tests: an installed app always finds itself
        }
        return installer == "com.android.vending"
    }

    private companion object {
        const val NOTIFICATION = 1
        val PAUSE = TimeUnit.MINUTES.toMillis(1)
        const val CHANNEL = "updates"
    }
}
