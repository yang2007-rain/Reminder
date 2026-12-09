package com.yang.reminder.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NotificationRecord::class,
        TaskEntity::class,
        CategoryRule::class,
        SourceConfig::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun notificationDao(): NotificationDao

    abstract fun taskDao(): TaskDao

    abstract fun ruleDao(): RuleDao

    abstract fun sourceDao(): SourceDao

    companion object {
        /** v3 → v4：新增分类规则表、来源策略表，待办补完成时刻与分类字段（保留原数据） */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `category_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `keyword` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `hits` INTEGER NOT NULL)"""
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_category_rules_packageName` ON `category_rules` (`packageName`)"
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `source_configs` (
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `mode` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`packageName`))"""
                )
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `doneAt` INTEGER")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `category` TEXT")
            }
        }

        /** v4 → v5：通知加归档时刻与软删除时刻（保留原数据） */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `archivedAt` INTEGER")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `deletedAt` INTEGER")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(context.applicationContext, AppDatabase::class.java, "reminder.db")
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
    }
}
