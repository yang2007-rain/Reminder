package com.yang.reminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: NotificationRecord)

    /** 手动修改标题 / 正文 / 分类 / 重要度后整条写回 */
    @Update
    suspend fun update(record: NotificationRecord)

    @Query("SELECT * FROM notifications ORDER BY postedAt DESC LIMIT 300")
    fun observeRecent(): Flow<List<NotificationRecord>>

    @Query("SELECT COUNT(*) FROM notifications")
    fun observeCount(): Flow<Int>

    /** 找 20 秒内的同内容通知，用于合并而不是重复入库 */
    @Query(
        """SELECT * FROM notifications
           WHERE packageName = :pkg AND title = :title AND text = :text AND postedAt >= :since
           ORDER BY postedAt DESC LIMIT 1"""
    )
    suspend fun findSimilar(pkg: String, title: String, text: String, since: Long): NotificationRecord?

    @Query("UPDATE notifications SET postedAt = :postedAt, capturedAt = :capturedAt, importance = :importance, hitCount = hitCount + 1 WHERE id = :id")
    suspend fun bump(id: Long, postedAt: Long, capturedAt: Long, importance: Int)

    @Query("SELECT * FROM notifications WHERE category = :category")
    suspend fun byCategory(category: String): List<NotificationRecord>

    @Query("DELETE FROM notifications WHERE category = :category")
    suspend fun deleteByCategory(category: String)

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM notifications")
    suspend fun clearAll()

    @Query("DELETE FROM notifications WHERE capturedAt < :before")
    suspend fun pruneBefore(before: Long): Int
}
