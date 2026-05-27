package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// --- Room Entities ---

@Entity(tableName = "siri_history")
data class SiriMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" or "siri"
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val cardType: String = "general", // "general", "note", "reminder", "alarm", "weather"
    val cardMetadata: String? = null // Optional JSON or serialized string of card data
)

@Entity(tableName = "siri_notes")
data class SiriNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "siri_reminders")
data class SiriReminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val isCompleted: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "siri_alarms")
data class SiriAlarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "Alarm",
    val isEnabled: Boolean = true,
    val timestamp: Long = System.currentTimeMillis()
)

// --- Room DAOs ---

@Dao
interface SiriDao {
    // History
    @Query("SELECT * FROM siri_history ORDER BY timestamp ASC")
    fun getChatHistory(): Flow<List<SiriMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: SiriMessage)

    @Query("DELETE FROM siri_history")
    suspend fun clearHistory()

    // Notes
    @Query("SELECT * FROM siri_notes ORDER BY timestamp DESC")
    fun getAllNotes(): Flow<List<SiriNote>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: SiriNote): Long

    @Query("DELETE FROM siri_notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long)

    // Reminders
    @Query("SELECT * FROM siri_reminders ORDER BY timestamp DESC")
    fun getAllReminders(): Flow<List<SiriReminder>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: SiriReminder): Long

    @Query("UPDATE siri_reminders SET isCompleted = :isCompleted WHERE id = :id")
    suspend fun updateReminderStatus(id: Long, isCompleted: Boolean)

    @Query("DELETE FROM siri_reminders WHERE id = :id")
    suspend fun deleteReminderById(id: Long)

    // Alarms
    @Query("SELECT * FROM siri_alarms ORDER BY timestamp DESC")
    fun getAllAlarms(): Flow<List<SiriAlarm>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: SiriAlarm): Long

    @Query("UPDATE siri_alarms SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun updateAlarmStatus(id: Long, isEnabled: Boolean)

    @Query("DELETE FROM siri_alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: Long)
}

// --- App Database ---

@Database(
    entities = [SiriMessage::class, SiriNote::class, SiriReminder::class, SiriAlarm::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun siriDao(): SiriDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "siri_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

// --- Repository Block ---

class SiriRepository(private val siriDao: SiriDao) {
    val chatHistory: Flow<List<SiriMessage>> = siriDao.getChatHistory()
    val allNotes: Flow<List<SiriNote>> = siriDao.getAllNotes()
    val allReminders: Flow<List<SiriReminder>> = siriDao.getAllReminders()
    val allAlarms: Flow<List<SiriAlarm>> = siriDao.getAllAlarms()

    suspend fun insertMessage(message: SiriMessage) = siriDao.insertMessage(message)
    suspend fun clearHistory() = siriDao.clearHistory()

    suspend fun insertNote(note: SiriNote) = siriDao.insertNote(note)
    suspend fun deleteNoteById(id: Long) = siriDao.deleteNoteById(id)

    suspend fun insertReminder(reminder: SiriReminder) = siriDao.insertReminder(reminder)
    suspend fun updateReminderStatus(id: Long, isCompleted: Boolean) = siriDao.updateReminderStatus(id, isCompleted)
    suspend fun deleteReminderById(id: Long) = siriDao.deleteReminderById(id)

    suspend fun insertAlarm(alarm: SiriAlarm) = siriDao.insertAlarm(alarm)
    suspend fun updateAlarmStatus(id: Long, isEnabled: Boolean) = siriDao.updateAlarmStatus(id, isEnabled)
    suspend fun deleteAlarmById(id: Long) = siriDao.deleteAlarmById(id)
}
