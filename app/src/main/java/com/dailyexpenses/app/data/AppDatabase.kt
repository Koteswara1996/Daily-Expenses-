package com.dailyexpenses.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface TxnDao {
    @Query("SELECT * FROM txns ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<Txn>>

    /** Returns row ids; -1 for rows skipped because the SMS was already stored. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<Txn>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: Txn): Long

    @Query("UPDATE txns SET category = :category WHERE id = :id")
    suspend fun setCategory(id: Long, category: String)

    @Query("UPDATE txns SET markedPaid = :paid WHERE id = :id")
    suspend fun setMarkedPaid(id: Long, paid: Boolean)

    @Query("DELETE FROM txns WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM txns")
    suspend fun clear()
}

/** SMS the user removed, so a re-scan does not bring them back. */
@androidx.room.Entity(tableName = "ignored")
data class IgnoredSms(@androidx.room.PrimaryKey val dedupKey: String)

@Dao
interface IgnoredDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(item: IgnoredSms)

    @Query("SELECT dedupKey FROM ignored")
    suspend fun all(): List<String>

    @Query("DELETE FROM ignored")
    suspend fun clear()
}

@Database(entities = [Txn::class, IgnoredSms::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun txnDao(): TxnDao
    abstract fun ignoredDao(): IgnoredDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "daily-expenses.db").build()
    }
}
