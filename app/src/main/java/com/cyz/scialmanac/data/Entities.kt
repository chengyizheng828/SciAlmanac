package com.cyz.scialmanac.data

import androidx.room.Dao
import kotlinx.serialization.Serializable
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Database

@Serializable
@Entity(tableName = "fortunes")
data class FortuneEntity(
    @PrimaryKey val date: String, // yyyy-MM-dd
    val luckLevel: String,
    val themeColor: String,
    val yi: String,   // JSON array string
    val ji: String,   // JSON array string
    val aiComment: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "diaries")
data class DiaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // yyyy-MM-dd
    val content: String,
    val tag: String,
    // Legacy JSON may omit timestamps. New notes supply both explicitly.
    // A stable unknown value keeps repeated imports independent of the clock.
    val createdAt: Long = 0L,
    val updatedAt: Long = createdAt,
)

data class BackupCounts(val days: Int, val notes: Int) {
    val isEmpty get() = days == 0 && notes == 0
    fun summary() = "运势 $days 天 · 日记 $notes 篇"
}

@Dao
interface FortuneDao {
    @Query("SELECT (SELECT COUNT(*) FROM fortunes) AS days, (SELECT COUNT(*) FROM diaries) AS notes")
    fun observeBackupCounts(): kotlinx.coroutines.flow.Flow<BackupCounts>

    @Query("SELECT * FROM fortunes WHERE date = :date")
    suspend fun get(date: String): FortuneEntity?

    @Query("SELECT * FROM fortunes WHERE date BETWEEN :start AND :end")
    suspend fun getBetween(start: String, end: String): List<FortuneEntity>

    @Query("SELECT date FROM fortunes")
    suspend fun dates(): List<String>

    @Query("SELECT * FROM fortunes ORDER BY date DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<FortuneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FortuneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreBatch(entries: List<FortuneEntity>)

    @Query("DELETE FROM fortunes WHERE date = :date")
    suspend fun delete(date: String)
}

@Dao
interface DiaryDao {
    @Query("SELECT * FROM diaries ORDER BY date DESC, id DESC")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<DiaryEntity>>

    // An import may have reused this ID during the undo window.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun restoreIfAbsent(entity: DiaryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restoreBatch(entries: List<DiaryEntity>)

    @Query("SELECT * FROM diaries ORDER BY date DESC, id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<DiaryEntity>

    @Query("SELECT * FROM diaries WHERE date = :date ORDER BY id DESC")
    suspend fun getByDate(date: String): List<DiaryEntity>

    @Query("SELECT * FROM diaries WHERE date BETWEEN :start AND :end")
    suspend fun getBetween(start: String, end: String): List<DiaryEntity>

    @Query("SELECT * FROM diaries WHERE id = :id")
    suspend fun get(id: Long): DiaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DiaryEntity): Long

    @Query("DELETE FROM diaries WHERE id = :id")
    suspend fun delete(id: Long): Int
}

@Database(entities = [FortuneEntity::class, DiaryEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun fortuneDao(): FortuneDao
    abstract fun diaryDao(): DiaryDao
}
