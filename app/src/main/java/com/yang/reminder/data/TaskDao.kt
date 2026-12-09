package com.yang.reminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    /** 手动改标题 / 截止时间后整条写回 */
    @Update
    suspend fun update(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE status = 0 ORDER BY dueAt ASC")
    fun observeOpen(): Flow<List<TaskEntity>>

    /** 最近完成的待办，用于「撤销」入口 */
    @Query("SELECT * FROM tasks WHERE status = 1 AND IFNULL(doneAt, 0) >= :since ORDER BY doneAt DESC LIMIT 20")
    fun observeDone(since: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE status = 0 AND dueAt >= :fromMillis")
    suspend fun openFrom(fromMillis: Long): List<TaskEntity>

    @Query("SELECT * FROM tasks ORDER BY dueAt ASC")
    suspend fun all(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE title = :title AND dueAt = :dueAt AND status = 0 LIMIT 1")
    suspend fun findDuplicate(title: String, dueAt: Long): TaskEntity?

    @Query("UPDATE tasks SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: Int)

    /** 勾选完成：记录完成时刻 */
    @Query("UPDATE tasks SET status = 1, doneAt = :at WHERE id = :id")
    suspend fun complete(id: Long, at: Long)

    /** 撤销完成：回到待办，doneAt 清空，之后需要重新排提醒 */
    @Query("UPDATE tasks SET status = 0, doneAt = NULL WHERE id = :id")
    suspend fun reopen(id: Long)

    @Query("UPDATE tasks SET remindedAt = :at, leadMinutes = :lead WHERE id = :id")
    suspend fun markReminded(id: Long, at: Long, lead: Int)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM tasks WHERE status = 0")
    fun observeOpenCount(): Flow<Int>

    /** 已完成的待办同样只留 30 天，避免台账无限膨胀 */
    @Query("DELETE FROM tasks WHERE status = 1 AND dueAt < :before")
    suspend fun pruneDoneBefore(before: Long): Int
}
