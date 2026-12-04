package com.pocketbrowser.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE url LIKE :q OR title LIKE :q ORDER BY visitedAt DESC LIMIT :limit")
    fun search(q: String, limit: Int): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 1")
    suspend fun latest(): HistoryEntity?

    /** Distinct recently visited sites for the home page. */
    @Query(
        "SELECT * FROM history WHERE id IN (SELECT MAX(id) FROM history GROUP BY url) " +
            "ORDER BY visitedAt DESC LIMIT :limit"
    )
    fun recentDistinct(limit: Int): Flow<List<HistoryEntity>>

    @Query(
        "SELECT * FROM history WHERE id IN (SELECT MAX(id) FROM history WHERE url LIKE :q OR title LIKE :q GROUP BY url) " +
            "ORDER BY visitedAt DESC LIMIT :limit"
    )
    suspend fun suggest(q: String, limit: Int): List<HistoryEntity>

    @Insert
    suspend fun insert(entity: HistoryEntity): Long

    @Query("UPDATE history SET title = :title, visitedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, title: String, time: Long)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun all(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun isBookmarked(url: String): Flow<Boolean>

    @Query("SELECT * FROM bookmarks WHERE url LIKE :q OR title LIKE :q ORDER BY createdAt DESC LIMIT :limit")
    suspend fun suggest(q: String, limit: Int): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BookmarkEntity)

    @Query("UPDATE bookmarks SET title = :title, url = :url WHERE id = :id")
    suspend fun update(id: Long, title: String, url: String)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM shortcuts ORDER BY position")
    fun all(): Flow<List<ShortcutEntity>>

    @Query("SELECT COUNT(*) FROM shortcuts")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM shortcuts")
    suspend fun maxPosition(): Int

    @Insert
    suspend fun insert(entity: ShortcutEntity)

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SitePermissionDao {
    @Query("SELECT * FROM site_permissions ORDER BY origin, type")
    fun all(): Flow<List<SitePermissionEntity>>

    @Query("SELECT * FROM site_permissions WHERE origin = :origin AND type = :type")
    suspend fun get(origin: String, type: String): SitePermissionEntity?

    @Upsert
    suspend fun upsert(entity: SitePermissionEntity)

    @Query("DELETE FROM site_permissions WHERE origin = :origin AND type = :type")
    suspend fun delete(origin: String, type: String)

    @Query("DELETE FROM site_permissions WHERE origin = :origin")
    suspend fun deleteOrigin(origin: String)

    @Query("DELETE FROM site_permissions")
    suspend fun clear()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM session_tabs ORDER BY position")
    suspend fun all(): List<SessionTabEntity>

    @Query("DELETE FROM session_tabs")
    suspend fun clear()

    @Insert
    suspend fun insertAll(items: List<SessionTabEntity>)

    @Transaction
    suspend fun replace(items: List<SessionTabEntity>) {
        clear()
        insertAll(items)
    }
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun all(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 0 AND systemId IS NOT NULL")
    suspend fun runningSystem(): List<DownloadEntity>

    @Insert
    suspend fun insert(entity: DownloadEntity): Long

    @Query("UPDATE downloads SET status = :status, contentUri = :uri, totalBytes = :bytes WHERE id = :id")
    suspend fun finish(id: Long, status: Int, uri: String?, bytes: Long)

    @Query("UPDATE downloads SET status = :status, contentUri = :uri, totalBytes = :bytes WHERE systemId = :systemId")
    suspend fun finishSystem(systemId: Long, status: Int, uri: String?, bytes: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun clear()
}
