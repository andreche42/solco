package io.github.andreche42.solco

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreche42.solco.data.Updates
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** When a newer version is out, a notification says so, once. Getting it is up to the owner; see [Updates]. */
class UpdateNews(private val context: Context, private val updates: Updates) {
    private val preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val current = BuildConfig.VERSION_NAME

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
        schedule()
    }

    fun asked() {
        preferences.edit { putBoolean("asked", true) }
        mutableAsk.value = false
    }

    fun mayNotify() = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Looks once a day, at a time that Android chooses. */
    fun schedule() {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (!on.value) {
            scheduler.cancel(JOB)
        } else if (scheduler.getPendingJob(JOB) == null) {
            scheduler.schedule(
                JobInfo.Builder(JOB, ComponentName(context, UpdateJob::class.java))
                    .setPeriodic(TimeUnit.DAYS.toMillis(1))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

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
            JOB,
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
        const val JOB = 1
        const val CHANNEL = "updates"
    }
}

class UpdateJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(parameters: JobParameters): Boolean {
        work = CoroutineScope(Dispatchers.Main).launch {
            try {
                solco.updateNews.look()
            } catch (e: IOException) {
                Log.i("Solco", "No update check now: ${e.message}") // tomorrow is another day
            }
            jobFinished(parameters, false)
        }
        return true
    }

    override fun onStopJob(parameters: JobParameters): Boolean {
        work?.cancel()
        return false
    }
}
