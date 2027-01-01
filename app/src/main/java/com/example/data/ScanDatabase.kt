package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.io.File

@Entity(tableName = "scanned_docs")
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAtLabel: String,
    val createdAtMillis: Long,
    val modeName: String,
    val pagePathsJson: String,
    val extractedText: String? = null,
    val sharpnessScore: Double? = null
)

@Dao
interface ScanDao {
    @Query("SELECT * FROM scanned_docs ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<ScanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScanEntity): Long

    @Update
    suspend fun update(entity: ScanEntity)

    @Query("DELETE FROM scanned_docs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM scanned_docs")
    suspend fun deleteAll()

    @Query("SELECT * FROM scanned_docs WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ScanEntity?
}

@Database(entities = [ScanEntity::class], version = 1, exportSchema = false)
abstract class ScanDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao

    companion object {
        @Volatile
        private var INSTANCE: ScanDatabase? = null

        fun getInstance(context: Context): ScanDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScanDatabase::class.java,
                    "orbitscan.db"
                ).build().also { INSTANCE = it }
            }
    }
}

class ScanRepository(private val dao: ScanDao) {
    val documents: Flow<List<SavedDocument>> = dao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun saveDocument(doc: SavedDocument): Long {
        return dao.insert(doc.toEntity())
    }

    suspend fun updateDocument(doc: SavedDocument) {
        dao.update(doc.toEntity())
    }

    suspend fun deleteDocuments(docs: List<SavedDocument>) {
        if (docs.isEmpty()) return
        dao.deleteByIds(docs.map { it.id })
        docs.flatMap { it.pagePaths }.forEach { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) f.delete()
            }
        }
    }

    suspend fun deleteAllDocuments() {
        dao.deleteAll()
    }

    private fun ScanEntity.toDomain(): SavedDocument {
        val paths = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(pagePathsJson)
            for (i in 0 until arr.length()) {
                paths.add(arr.getString(i))
            }
        }
        val mode = runCatching { CameraMode.valueOf(modeName) }.getOrDefault(CameraMode.DOCS)
        return SavedDocument(
            id = id,
            title = title,
            createdAtLabel = createdAtLabel,
            createdAtMillis = createdAtMillis,
            mode = mode,
            pagePaths = paths,
            extractedText = extractedText,
            sharpnessScore = sharpnessScore
        )
    }

    private fun SavedDocument.toEntity(): ScanEntity {
        val arr = JSONArray()
        pagePaths.forEach { arr.put(it) }
        return ScanEntity(
            id = id,
            title = title,
            createdAtLabel = createdAtLabel,
            createdAtMillis = createdAtMillis,
            modeName = mode.name,
            pagePathsJson = arr.toString(),
            extractedText = extractedText,
            sharpnessScore = sharpnessScore
        )
    }
}
