package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE readAt IS NULL")
    fun observeUnreadCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM notifications
        WHERE audienceUserId IS NULL OR audienceUserId = :userId
        ORDER BY createdAt DESC, id DESC
        """,
    )
    fun observeVisible(userId: String): Flow<List<NotificationEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM notifications
        WHERE readAt IS NULL AND (audienceUserId IS NULL OR audienceUserId = :userId)
        """,
    )
    fun observeUnreadCountVisible(userId: String): Flow<Int>

    @Query("SELECT * FROM notifications WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): NotificationEntity?

    @Query("SELECT * FROM notifications WHERE eventKey = :eventKey LIMIT 1")
    suspend fun findByEventKey(eventKey: String): NotificationEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(notification: NotificationEntity): Long

    @Query("UPDATE notifications SET readAt = :at WHERE id = :id AND readAt IS NULL")
    suspend fun markRead(
        id: String,
        at: Long,
    )

    @Query("UPDATE notifications SET readAt = :at WHERE readAt IS NULL")
    suspend fun markAllRead(at: Long)

    @Query(
        """
        UPDATE notifications SET readAt = :at
        WHERE readAt IS NULL AND (audienceUserId IS NULL OR audienceUserId = :userId)
        """,
    )
    suspend fun markAllReadVisible(
        userId: String,
        at: Long,
    )

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM notifications WHERE eventKey = :eventKey")
    suspend fun deleteByEventKey(eventKey: String)

    @Query("DELETE FROM notifications")
    suspend fun clearAll()

    @Query("DELETE FROM notifications WHERE audienceUserId IS NULL OR audienceUserId = :userId")
    suspend fun clearVisible(userId: String)
}
