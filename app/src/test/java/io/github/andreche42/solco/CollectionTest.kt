package io.github.andreche42.solco

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Backup
import io.github.andreche42.solco.data.Collection
import io.github.andreche42.solco.data.Covers
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Draft
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.SolcoDatabase
import io.github.andreche42.solco.data.Track
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class CollectionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = Room.inMemoryDatabaseBuilder(context, SolcoDatabase::class.java).build()
    private var time = 0L
    private val covers = Covers(OkHttpClient(), File(context.filesDir, "c"))
    private val collection =
        Collection(database.discs(), covers, CoroutineScope(Dispatchers.IO)) { ++time }

    private fun album(title: String, barcode: String? = null) = Album(
        Disc(title = title, artist = "Someone", format = Format.VINYL, formatName = "12\" Vinyl", barcode = barcode),
        listOf(Track(medium = 1, position = 1, number = "A1", title = "One"), Track(medium = 1, position = 2, number = "B1", title = "Two")),
    )

    @Test fun newestFirst_andFoundByEitherSpellingOfItsCode() = runBlocking {
        collection.add(album("First", "602537154234"))
        collection.add(album("Second"))
        assertEquals(listOf("Second", "First"), collection.discs.first().map { it.title })
        assertEquals("First", collection.withBarcode("0602537154234")?.title)
    }

    @Test fun removedAndBack() = runBlocking {
        val disc = collection.add(album("First"))
        val gone = collection.remove(disc.id)!!
        assertNull(collection.album(disc.id).first())
        collection.restore(gone)
        val back = collection.album(disc.id).first()!!
        assertEquals(disc, back.disc)
        assertEquals(listOf("One", "Two"), back.tracks.map { it.title })
    }

    @Test fun exportedAndImported_withoutDoubles() = runBlocking {
        collection.add(album("First", "602537154234"))
        collection.add(album("Second"))
        val before = collection.albums()
        val file = Backup.write(before) { null }
        assertEquals(0 to 2, collection.addAll(Backup.read(file)))
        before.forEach { collection.remove(it.disc.id) }
        collection.add(album("Second"))
        assertEquals(1 to 1, collection.addAll(Backup.read(file)))
        val back = collection.albums().first { it.disc.title == "First" }
        assertEquals(before[0].disc, back.disc.copy(id = before[0].disc.id))
        assertEquals(listOf("A1", "B1"), back.tracks.map { it.number })
    }

    @Test fun ownPhotosTravelWithTheFile() = runBlocking {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
        val disc = collection.add(album("First").let { it.copy(disc = it.disc.copy(photo = covers.savePhoto(jpeg))) })
        val file = Backup.write(collection.albums(), covers::readPhoto)
        collection.remove(disc.id)
        collection.addAll(Backup.read(file))
        val back = collection.albums().single().disc
        assertArrayEquals(jpeg, covers.readPhoto(back.photo!!))
        assertEquals(1, covers.of(back).size)
    }

    @Test fun changed_keepsItsPlaceAndOtherFacts() = runBlocking {
        val disc = collection.add(album("First", "602537154234"))
        val old = collection.album(disc.id).first()!!
        assertEquals(old, Draft.of(old).album(old))
        val draft = Draft.of(old).copy(title = "Better", label = " Mine ").paste(0, 1, "One\nMore 4:05")
        collection.update(draft.album(old))
        val new = collection.album(disc.id).first()!!
        assertEquals(disc.copy(title = "Better", label = "Mine"), new.disc)
        assertEquals(listOf("A1 One", "A2 More", "B1 Two"), new.tracks.map { "${it.number} ${it.title}" })
        assertEquals(245_000L, new.tracks[1].lengthMs)
    }

    /** Whoever updates from Solco 0.2.0 has a database without photos. */
    @Test fun collectionsOfTheFirstVersionsAreKept() = runBlocking {
        val schema = Json.parseToJsonElement(File("schemas/${SolcoDatabase::class.java.name}/1.json").readText())
            .jsonObject["database"]!!.jsonObject
        fun JsonObject.sql(name: String) = this[name]!!.jsonPrimitive.content
        context.openOrCreateDatabase("old.db", 0, null).use { old ->
            schema["entities"]!!.jsonArray.map { it.jsonObject }.forEach { table ->
                val name = table.sql("tableName")
                (listOf(table) + table["indices"]!!.jsonArray.map { it.jsonObject }).forEach {
                    old.execSQL(it.sql("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            schema["setupQueries"]!!.jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO discs (id, title, artist, format, addedAt) VALUES (5, 'Kept', 'Someone', 'CD', 9)")
            old.execSQL("INSERT INTO tracks (discId, medium, position, number, title) VALUES (5, 1, 1, '1', 'Song')")
            old.version = 1
        }
        val database = Room.databaseBuilder(context, SolcoDatabase::class.java, "old.db").build()
        val album = database.discs().albums().single()
        assertEquals("Kept", album.disc.title)
        assertNull(album.disc.photo)
        assertEquals("Song", album.tracks.single().title)
        database.close()
    }

    @Test fun strangeFilesAreRefused() {
        for (text in listOf("", "hello", "{}", "[]", """{"app":"other","version":1,"discs":[]}""", """{"app":"solco","version":2,"discs":[]}""")) {
            assertThrows(text, IOException::class.java) { Backup.read(text) }
        }
        val album = Backup.read("""{"app":"solco","version":1,"discs":[{"title":"T","artist":"A","format":"CD","releaseId":"../../databases/solco"}]}""")
        assertNull(album.single().album.disc.releaseId)
    }

    @Test fun formatCanBeCorrected() = runBlocking {
        val disc = collection.add(album("First"))
        collection.setFormat(disc.id, Format.CD)
        assertEquals(Format.CD, collection.album(disc.id).first()!!.disc.format)
    }
}
