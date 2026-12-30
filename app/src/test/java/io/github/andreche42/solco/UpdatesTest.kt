package io.github.andreche42.solco

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import io.github.andreche42.solco.data.Updates
import java.io.IOException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class UpdatesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val server = MockWebServer()
    private lateinit var news: UpdateNews

    @Before fun start() {
        server.start()
        news = UpdateNews(app, Updates(OkHttpClient(), server.url("/latest")))
    }

    @After fun stop() = server.close()

    private fun look(body: String, code: Int = 200) {
        server.enqueue(MockResponse(code = code, body = body))
        runBlocking { news.look() }
    }

    private fun notifications() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    @Test fun versions() {
        assertTrue(Updates.isNewer("0.10.0", "0.9.9"))
        assertTrue(Updates.isNewer("1.0", "0.9.9"))
        assertFalse(Updates.isNewer("0.1.0", "0.1.0"))
        assertFalse(Updates.isNewer("0.0.9", "0.1.0"))
        assertFalse(Updates.isNewer("beta", "0.1.0"))
    }

    @Test fun saysItOnce_andOnlyOpensThePage() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        look("""{"tag_name":"v99.0.0"}""")
        look("""{"tag_name":"v99.0.0"}""")
        val intent = shadowOf(notifications().single().contentIntent).savedIntent
        assertEquals(Updates.PAGE, intent.dataString)
        assertEquals("99.0.0", news.available.value)
    }

    @Test fun nothingToSay() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        look("""{"tag_name":"v${BuildConfig.VERSION_NAME}"}""")
        look("", 404) // no release yet
        assertThrows(IOException::class.java) { look("", 403) }
        assertEquals(0, notifications().size)
        assertEquals(null, news.available.value)
    }

    @Test fun withoutPermissionItStaysInTheApp() {
        look("""{"tag_name":"v99.0.0"}""")
        assertEquals(0, notifications().size)
        assertEquals("99.0.0", news.available.value)
    }

    @Test fun looksWhenOpened_unlessTurnedOff() = runBlocking {
        news.turn(false)
        news.opened()
        assertEquals(0, server.requestCount)
        news.turn(true)
        server.enqueue(MockResponse(body = """{"tag_name":"v99.0.0"}"""))
        news.opened()
        news.opened() // the phone was only turned
        assertEquals(1, server.requestCount)
        assertEquals("99.0.0", news.available.value)
    }

    @Test fun nothingRunsWhileClosed() {
        val scheduler = app.getSystemService(JobScheduler::class.java)
        scheduler.schedule(JobInfo.Builder(1, ComponentName(app, "Old")).setPeriodic(24 * 3_600_000L).build())
        news.forgetDailyLook()
        assertEquals(0, scheduler.allPendingJobs.size)
        assertEquals(0, app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SERVICES).services.orEmpty()
            .count { it.name.startsWith("io.github.andreche42") })
    }

    /** Play Protect takes apps that can install others for harmful ones. */
    @Test fun cantInstallAnything() {
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!
        assertFalse(Manifest.permission.REQUEST_INSTALL_PACKAGES in asked)
        assertFalse("android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION" in asked)
    }
}
