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

    @Query(
        """SELECT * FROM notifications
           WHERE deletedAt IS NULL AND archivedAt IS NULL
           ORDER BY postedAt DESC LIMIT 300"""
    )
    fun observeRecent(): Flow<List<NotificationRecord>>

    /** 已归档：不参与收件箱列表与计数，但可以随时翻回来 */
    @Query(
        """SELECT * FROM notifications
           WHERE deletedAt IS NULL AND archivedAt IS NOT NULL
           ORDER BY archivedAt DESC LIMIT 300"""
    )
    fun observeArchived(): Flow<List<NotificationRecord>>

    @Query(
        """SELECT COUNT(*) FROM notifications
           WHERE deletedAt IS NULL AND archivedAt IS NOT NULL"""
    )
    fun observeArchivedCount(): Flow<Int>

    /** 搜索：标题、正文、大文本任一命中即可，空串返回全部；只搜收件箱里的 */
    @Query(
        """SELECT * FROM notifications
           WHERE deletedAt IS NULL AND archivedAt IS NULL
             AND (title LIKE '%' || :q || '%'
              OR text LIKE '%' || :q || '%'
              OR IFNULL(bigText, '') LIKE '%' || :q || '%')
           ORDER BY postedAt DESC LIMIT 300"""
    )
    fun observeSearch(q: String): Flow<List<NotificationRecord>>

    @Query("SELECT * FROM notifications ORDER BY postedAt DESC")
    suspend fun all(): List<NotificationRecord>

    @Query("SELECT COUNT(*) FROM notifications")
    fun observeCount(): Flow<Int>

    /** 找 20 秒内的同内容通知，用于合并而不是重复入库 */
    @Query(
        """SELECT * FROM notifications
           WHERE packageName = :pkg AND title = :title AND text = :text AND postedAt >= :since
             AND deletedAt IS NULL AND archivedAt IS NULL
           ORDER BY postedAt DESC LIMIT 1"""
    )
    suspend fun findSimilar(pkg: String, title: String, text: String, since: Long): NotificationRecord?

    /** 同会话最新一条：聊天类来源「只折叠不逐条」时用它做合并目标，不受时间窗限制 */
    @Query(
        """SELECT * FROM notifications
           WHERE packageName = :pkg AND title = :title
             AND deletedAt IS NULL AND archivedAt IS NULL
           ORDER BY postedAt DESC LIMIT 1"""
    )
    suspend fun findLatestBySession(pkg: String, title: String): NotificationRecord?

    @Query("UPDATE notifications SET postedAt = :postedAt, capturedAt = :capturedAt, importance = :importance, hitCount = hitCount + 1 WHERE id = :id")
    suspend fun bump(id: Long, postedAt: Long, capturedAt: Long, importance: Int)

    /** 会话折叠：正文会变，所以整条覆盖并累加计数 */
    @Query(
        """UPDATE notifications
           SET postedAt = :postedAt, capturedAt = :capturedAt, importance = :importance,
               text = :text, bigText = :bigText, sbnKey = :sbnKey, hitCount = hitCount + 1
           WHERE id = :id"""
    )
    suspend fun mergeInto(
        id: Long,
        postedAt: Long,
        capturedAt: Long,
        importance: Int,
        text: String,
        bigText: String?,
        sbnKey: String?
    )

    @Query("SELECT * FROM notifications WHERE category = :category")
    suspend fun byCategory(category: String): List<NotificationRecord>

    @Query("DELETE FROM notifications WHERE category = :category")
    suspend fun deleteByCategory(category: String)

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** 归档：只改状态，数据仍在，可随时移出 */
    @Query("UPDATE notifications SET archivedAt = :at WHERE id IN (:ids)")
    suspend fun archive(ids: List<Long>, at: Long)

    @Query("UPDATE notifications SET archivedAt = NULL WHERE id IN (:ids)")
    suspend fun unarchive(ids: List<Long>)

    /** 软删除：先隐藏，撤销期内可恢复 */
    @Query("UPDATE notifications SET deletedAt = :at WHERE id IN (:ids)")
    suspend fun softDelete(ids: List<Long>, at: Long)

    @Query("UPDATE notifications SET deletedAt = NULL WHERE id IN (:ids)")
    suspend fun undelete(ids: List<Long>)

    /** 撤销期结束后真正落库删除 */
    @Query("DELETE FROM notifications WHERE deletedAt IS NOT NULL AND deletedAt <= :at")
    suspend fun purgeDeleted(at: Long): Int


    @Query("DELETE FROM notifications")
    suspend fun clearAll()

    @Query("DELETE FROM notifications WHERE capturedAt < :before")
    suspend fun pruneBefore(before: Long): Int

    /** 按分类差异化清理：营销 3 天、验证码 1 天、其余 30 天 */
    @Query("DELETE FROM notifications WHERE category = :category AND capturedAt < :before")
    suspend fun pruneCategoryBefore(category: String, before: Long): Int
}
