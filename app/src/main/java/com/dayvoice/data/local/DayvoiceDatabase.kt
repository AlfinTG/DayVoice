package com.dayvoice.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DiaryEntryEntity::class, DraftEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DayvoiceDatabase : RoomDatabase() {
    abstract fun entryDao(): DiaryEntryDao
    abstract fun draftDao(): DraftDao

    companion object {
        const val NAME = "dayvoice.db"
    }
}
