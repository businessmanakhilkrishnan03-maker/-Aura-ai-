package com.aura.assistant.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" | "assistant" | "tool"
    val text: String,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val dueAt: Long? = null,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY id")
    fun observe(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages ORDER BY id DESC LIMIT :n")
    suspend fun last(n: Int): List<MessageEntity>

    @Insert
    suspend fun insert(m: MessageEntity): Long

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY done, id DESC")
    fun observe(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY done, id DESC")
    suspend fun all(): List<TaskEntity>

    @Insert
    suspend fun insert(t: TaskEntity): Long

    @Query("UPDATE tasks SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean): Int

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [MessageEntity::class, TaskEntity::class], version = 1, exportSchema = false)
abstract class AuraDb : RoomDatabase() {
    abstract fun msgs(): MessageDao
    abstract fun tasks(): TaskDao

    companion object {
        @Volatile private var inst: AuraDb? = null
        fun get(ctx: Context): AuraDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AuraDb::class.java, "aura.db")
                .build().also { inst = it }
        }
    }
}
