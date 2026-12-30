package io.github.andreche42.solco

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.core.content.edit
import io.github.andreche42.solco.data.Updates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What a version brought. Each line is a few words, a colon and the rest. */
data class Change(val version: String, @param:ArrayRes val lines: Int)

/** Tells what's new, once, the first time that the app is opened after an update. */
class Changelog(private val context: Context) {
    private val preferences = context.getSharedPreferences("changelog", Context.MODE_PRIVATE)

    private val mutableNews = MutableStateFlow(news())

    /** The versions to tell about, newest first. Empty most of the time. */
    val news = mutableNews.asStateFlow()

    private fun news(): List<Change> {
        val seen = preferences.getString("seen", null)
        val news = when {
            seen != null -> ALL.filter { Updates.isNewer(it.version, seen) }
            // Up to 0.3.0 nothing was written down.
            updated() -> ALL
            else -> emptyList()
        }
        if (news.isEmpty() && seen != BuildConfig.VERSION_NAME) remember()
        return news
    }

    fun told() {
        remember()
        mutableNews.value = emptyList()
    }

    private fun remember() = preferences.edit { putString("seen", BuildConfig.VERSION_NAME) }

    private fun updated() = context.packageManager.getPackageInfo(context.packageName, 0).run { lastUpdateTime > firstInstallTime }

    companion object {
        /** Every version goes on top, with its lines in both languages. */
        val ALL = listOf(
            Change("0.4.0", R.array.news_0_4_0),
            Change("0.3.0", R.array.news_0_3_0),
            Change("0.2.0", R.array.news_0_2_0),
        )
    }
}
