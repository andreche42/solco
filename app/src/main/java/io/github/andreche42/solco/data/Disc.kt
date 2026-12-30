package io.github.andreche42.solco.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class Format { VINYL, CD }

/**
 * A disc in the collection.
 *
 * @param releaseId the edition on MusicBrainz, or null when it was entered by hand
 * @param groupId the album on MusicBrainz, whatever the edition
 * @param formatName the exact kind, such as 12" Vinyl
 * @param photo a cover of the owner's, instead of the archive's; see [Covers.photo]
 */
@Entity(tableName = "discs", indices = [Index("barcode"), Index("releaseId")])
data class Disc(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val format: Format,
    val formatName: String? = null,
    val year: Int? = null,
    val country: String? = null,
    val label: String? = null,
    val catalogNumber: String? = null,
    val barcode: String? = null,
    val releaseId: String? = null,
    val groupId: String? = null,
    val addedAt: Long = 0,
    val photo: String? = null,
)

/**
 * @param medium which of the discs in the box, from 1
 * @param number as printed, such as B2 on a vinyl
 */
@Entity(
    tableName = "tracks",
    foreignKeys = [ForeignKey(Disc::class, ["id"], ["discId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("discId")],
)
data class Track(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val discId: Long = 0,
    val medium: Int,
    val position: Int,
    val number: String,
    val title: String,
    val lengthMs: Long? = null,
)

data class Album(
    @Embedded val disc: Disc,
    @Relation(parentColumn = "id", entityColumn = "discId") val tracks: List<Track>,
)

@Dao
abstract class DiscDao {
    @Query("SELECT * FROM discs ORDER BY addedAt DESC, id DESC")
    abstract fun all(): Flow<List<Disc>>

    @Transaction
    @Query("SELECT * FROM discs WHERE id = :id")
    abstract fun album(id: Long): Flow<Album?>

    @Transaction
    @Query("SELECT * FROM discs ORDER BY addedAt, id")
    abstract suspend fun albums(): List<Album>

    @Query("SELECT * FROM discs WHERE releaseId = :releaseId LIMIT 1")
    abstract suspend fun byRelease(releaseId: String): Disc?

    @Query("SELECT * FROM discs WHERE barcode IN (:barcodes) LIMIT 1")
    abstract suspend fun byBarcode(barcodes: List<String>): Disc?

    @Query("UPDATE discs SET format = :format, formatName = NULL WHERE id = :id")
    abstract suspend fun setFormat(id: Long, format: Format)

    @Query("DELETE FROM discs WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Insert
    protected abstract suspend fun insert(disc: Disc): Long

    @Insert
    protected abstract suspend fun insert(tracks: List<Track>)

    @Transaction
    open suspend fun add(album: Album): Long {
        val id = insert(album.disc)
        insert(album.tracks.map { it.copy(id = 0, discId = id) })
        return id
    }

    @Update
    protected abstract suspend fun change(disc: Disc)

    @Query("DELETE FROM tracks WHERE discId = :id")
    protected abstract suspend fun deleteTracks(id: Long)

    @Transaction
    open suspend fun update(album: Album) {
        change(album.disc)
        deleteTracks(album.disc.id)
        insert(album.tracks.map { it.copy(id = 0, discId = album.disc.id) })
    }

    /** All of them or, if something goes wrong, none. */
    @Transaction
    open suspend fun addAll(albums: List<Album>) = albums.forEach { add(it) }
}

@Database(entities = [Disc::class, Track::class], version = 2, autoMigrations = [AutoMigration(1, 2)])
abstract class SolcoDatabase : RoomDatabase() {
    abstract fun discs(): DiscDao
}
