package one.coing.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * 空间（网页小程序）实体。
 * type = "url" 时 address 为 http(s) 地址；type = "local" 时 address 为
 * filesDir/spaces/<id>/ 下的入口 HTML 相对文件名。
 */
@Entity(tableName = "spaces")
internal data class SpaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val address: String,
    @ColumnInfo(defaultValue = "''") val icon: String = "",
    @ColumnInfo(name = "icon_color", defaultValue = "0") val iconColor: Int = 0,
    @ColumnInfo(name = "is_pinned", defaultValue = "0") val isPinned: Boolean = false,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Dao
internal interface SpaceDao {
    @Query("SELECT * FROM spaces ORDER BY is_pinned DESC, last_used_at DESC, created_at DESC")
    suspend fun spaces(): List<SpaceEntity>

    @Query("SELECT * FROM spaces WHERE id = :id")
    suspend fun space(id: String): SpaceEntity?

    @Upsert
    suspend fun upsert(space: SpaceEntity)

    @Query("UPDATE spaces SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE spaces SET is_pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE spaces SET last_used_at = :lastUsedAt WHERE id = :id")
    suspend fun touch(id: String, lastUsedAt: Long)

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM spaces")
    suspend fun deleteAll()
}
