package io.github.andreche42.solco

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import io.github.andreche42.solco.data.Collection
import io.github.andreche42.solco.data.Covers
import io.github.andreche42.solco.data.MusicBrainz
import io.github.andreche42.solco.data.Previews
import io.github.andreche42.solco.data.SolcoDatabase
import io.github.andreche42.solco.data.Updates
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class SolcoApp : Application(), SingletonImageLoader.Factory {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }

    val covers by lazy { Covers(http, File(filesDir, "covers")) }
    val archive by lazy { MusicBrainz(http) }
    val previews by lazy { Previews(http) }
    val collection by lazy {
        val database = Room.databaseBuilder(this, SolcoDatabase::class.java, "solco.db").build()
        Collection(database.discs(), covers, scope)
    }

    val changelog by lazy { Changelog(this) }
    val updateNews by lazy { UpdateNews(this, Updates(http)) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { collection.tidyCovers() }
        updateNews.forgetDailyLook()
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        .crossfade(true)
        .build()
}

val Context.solco get() = applicationContext as SolcoApp
