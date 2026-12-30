package io.github.andreche42.solco

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ChangelogTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun installed(first: Long, last: Long) {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply { firstInstallTime = first; lastUpdateTime = last }
    }

    private fun seen(version: String) = app.getSharedPreferences("changelog", Context.MODE_PRIVATE).edit().putString("seen", version).commit()
    private fun news() = Changelog(app).news.value.map { it.version }

    @Test fun newOwnersAreNotTold() {
        installed(5, 5)
        assertEquals(emptyList<String>(), news())
        installed(5, 9)
        assertEquals(emptyList<String>(), news())
    }

    @Test fun toldOnceAfterAnUpdate() {
        installed(5, 9)
        val changelog = Changelog(app)
        assertEquals(Changelog.ALL, changelog.news.value)
        assertEquals(Changelog.ALL, Changelog(app).news.value) // closed before reading
        changelog.told()
        assertTrue(changelog.news.value.isEmpty())
        assertTrue(news().isEmpty())
    }

    @Test fun onlyWhatWasMissed() {
        installed(5, 9)
        seen("0.2.0")
        assertEquals(Changelog.ALL.map { it.version }.takeWhile { it != "0.2.0" }, news())
    }

    /** Easy to forget when a version is made. */
    @Test fun thisVersionIsThere_inBothLanguages() {
        assertEquals(BuildConfig.VERSION_NAME, Changelog.ALL.first().version)
        for (change in Changelog.ALL) {
            val (english, italian) = listOf("en", "it").map {
                val there = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(it)) }
                app.createConfigurationContext(there).resources.getStringArray(change.lines).toList()
            }
            assertEquals(english.size, italian.size)
            assertTrue((english + italian).all { ": " in it })
            assertTrue(english != italian)
        }
    }
}
