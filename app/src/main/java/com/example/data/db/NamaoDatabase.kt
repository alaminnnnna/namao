package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DownloadEntity::class,
        SegmentEntity::class,
        AccountCookieEntity::class,
        RecentLinkEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class NamaoDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun segmentDao(): SegmentDao
    abstract fun accountCookieDao(): AccountCookieDao
    abstract fun recentLinkDao(): RecentLinkDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN alwaysUseCookies INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): NamaoDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                NamaoDatabase::class.java,
                "namao_downloads.db",
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
        }
    }
}
