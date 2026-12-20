package com.spzgroup.spz.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Book::class,
        Reflection::class,
        DailyProgress::class,
        Milestone::class,
        Reminder::class,
        Note::class,
        Chapter::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao
    abstract fun reflectionDao(): ReflectionDao
    abstract fun dailyProgressDao(): DailyProgressDao
    abstract fun milestoneDao(): MilestoneDao
    abstract fun reminderDao(): ReminderDao
    abstract fun noteDao(): NoteDao
    abstract fun chapterDao(): ChapterDao

    companion object {
        // No destructive fallback: a missing migration must crash during testing,
        // instead of silently deleting the user's books, notes and statistics.
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "spz.db")
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(seedCallback)
                .build()

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `milestones` (" +
                            "`type` TEXT NOT NULL, `dailyGoalMinutes` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`type`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`label` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                            "`hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, " +
                            "`days` INTEGER NOT NULL, `enabled` INTEGER NOT NULL)"
                )
                insertDefaultGoals(db)
            }
        }

        // Version 4 adds the notes table for learning mode. Books and progress are kept.
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notes` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`bookId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                            "`text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                            "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_bookId` ON `notes` (`bookId`)")
            }
        }

        // Version 5 remembers which files are missing and removes the two sample books,
        // which never had a file.
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `missing` INTEGER NOT NULL DEFAULT 0")

                // The sample books are the only rows without a file and without a format
                val samples = "SELECT id FROM books WHERE filePath = '' AND format = ''"
                db.execSQL("DELETE FROM reflections WHERE bookId IN ($samples)")
                db.execSQL("DELETE FROM notes WHERE bookId IN ($samples)")
                db.execSQL("DELETE FROM books WHERE filePath = '' AND format = ''")
            }
        }

        // Version 6 adds free books and audiobooks from Discover: where a title comes from,
        // its download, and the chapters of audiobooks. Everything already saved is kept.
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `source` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `sourceId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `remoteUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `downloadId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapters` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` INTEGER NOT NULL, `number` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, `remoteUrl` TEXT NOT NULL, " +
                        "`filePath` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, " +
                        "`downloadId` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_bookId` ON `chapters` (`bookId`)")
            }
        }

        // A new install starts with an empty library and two daily goals
        private val seedCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                insertDefaultGoals(db)
            }
        }

        private fun insertDefaultGoals(db: SupportSQLiteDatabase) {
            db.execSQL("INSERT OR IGNORE INTO milestones (type, dailyGoalMinutes) VALUES ('READING', 20)")
            db.execSQL("INSERT OR IGNORE INTO milestones (type, dailyGoalMinutes) VALUES ('LISTENING', 20)")
        }
    }
}