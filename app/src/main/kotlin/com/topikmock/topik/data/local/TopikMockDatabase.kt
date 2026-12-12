package com.topikmock.topik.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** TOPIK 模試セッションと学習履歴を保存するローカル DB。 */
@Database(
    entities = [ExamSessionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TopikMockDatabase : RoomDatabase() {
    abstract fun examSessionDao(): ExamSessionDao

    companion object {
        fun build(context: Context): TopikMockDatabase = Room.databaseBuilder(
            context.applicationContext,
            TopikMockDatabase::class.java,
            "topikmock.db"
        ).build()
    }
}
