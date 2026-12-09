package com.yang.reminder.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 用户手动纠正分类后学到的一条规则。
 *
 * keyword 为空表示「这个 App 以后默认就是这一类」；非空表示只有正文含该词时才生效。
 * 规则优先级高于关键词启发式，低于……什么都没有：用户说了算。
 */
@Entity(tableName = "category_rules", indices = [Index("packageName")])
data class CategoryRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val keyword: String = "",
    val category: String,
    val createdAt: Long,
    val hits: Int = 0
)

@Dao
interface RuleDao {

    @Query("SELECT * FROM category_rules WHERE packageName = :pkg")
    suspend fun forPackage(pkg: String): List<CategoryRule>

    @Query("SELECT * FROM category_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CategoryRule>>

    @Query("SELECT * FROM category_rules")
    suspend fun all(): List<CategoryRule>

    @Query("SELECT * FROM category_rules WHERE packageName = :pkg AND keyword = :keyword LIMIT 1")
    suspend fun find(pkg: String, keyword: String): CategoryRule?

    @Insert
    suspend fun insert(rule: CategoryRule): Long

    @Query("UPDATE category_rules SET category = :category, hits = hits + 1 WHERE id = :id")
    suspend fun update(id: Long, category: String)

    @Query("DELETE FROM category_rules WHERE packageName = :pkg AND keyword = :keyword")
    suspend fun delete(pkg: String, keyword: String)

    @Query("DELETE FROM category_rules WHERE packageName = :pkg")
    suspend fun resetPackage(pkg: String)

    @Query("DELETE FROM category_rules")
    suspend fun clear()
}

/**
 * 来源 App 的采集策略。
 * mode: 0 = 全部入库（默认）；1 = 同会话折叠，只留一条；2 = 完全不采集。
 */
@Entity(tableName = "source_configs")
data class SourceConfig(
    @PrimaryKey val packageName: String,
    val appName: String,
    val mode: Int = 0,
    val updatedAt: Long
) {
    companion object {
        const val MODE_ALL = 0
        const val MODE_FOLD = 1
        const val MODE_OFF = 2
    }
}

@Dao
interface SourceDao {

    @Query("SELECT * FROM source_configs")
    fun observeAll(): Flow<List<SourceConfig>>

    @Query("SELECT * FROM source_configs WHERE packageName = :pkg LIMIT 1")
    suspend fun byPackage(pkg: String): SourceConfig?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(config: SourceConfig)

    @Query("DELETE FROM source_configs WHERE packageName = :pkg")
    suspend fun delete(pkg: String)
}
