package com.hideout.app.data.catalog

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.hideout.app.model.LibraryCatalog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "catalog_cache")
data class CatalogCacheEntity(
    @PrimaryKey val id: Int = 1,
    val json: String,
    val etag: String?,
    val updatedAt: Long,
)

@Dao
interface CatalogDao {
    @Query("SELECT * FROM catalog_cache WHERE id = 1")
    suspend fun get(): CatalogCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: CatalogCacheEntity)
}

@Database(entities = [CatalogCacheEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
}

class CatalogStore(
    private val dao: CatalogDao,
    private val json: Json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true },
) {
    suspend fun load(): Pair<LibraryCatalog, String?> {
        val cached = dao.get() ?: return LibraryCatalog() to null
        val catalog = runCatching { json.decodeFromString<LibraryCatalog>(cached.json) }.getOrDefault(LibraryCatalog())
        return catalog to cached.etag
    }

    suspend fun save(catalog: LibraryCatalog, etag: String?) {
        dao.put(
            CatalogCacheEntity(
                json = json.encodeToString(catalog),
                etag = etag,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun encode(catalog: LibraryCatalog): String = json.encodeToString(catalog)

    fun decode(text: String): LibraryCatalog = json.decodeFromString(text)
}
