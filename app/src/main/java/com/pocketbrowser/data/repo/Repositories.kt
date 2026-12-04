package com.pocketbrowser.data.repo

import com.pocketbrowser.data.db.AppDatabase
import com.pocketbrowser.data.db.BookmarkEntity
import com.pocketbrowser.data.db.HistoryEntity
import com.pocketbrowser.data.db.ShortcutEntity
import com.pocketbrowser.data.db.SitePermissionEntity
import kotlinx.coroutines.flow.Flow

enum class SitePermission(val label: String) {
    CAMERA("Camera"),
    MICROPHONE("Microphone"),
    LOCATION("Location"),
    PROTECTED_MEDIA("Protected content"),
}

class HistoryRepository(private val db: AppDatabase) {
    fun recent(limit: Int = 500): Flow<List<HistoryEntity>> = db.history().recent(limit)
    fun search(q: String): Flow<List<HistoryEntity>> = db.history().search("%$q%", 500)
    fun recentDistinct(limit: Int): Flow<List<HistoryEntity>> = db.history().recentDistinct(limit)

    /** Records a visit; reloads and quick repeats of the newest entry update it instead. */
    suspend fun record(url: String, title: String) {
        val now = System.currentTimeMillis()
        val last = db.history().latest()
        if (last != null && last.url == url && now - last.visitedAt < 30 * 60_000L) {
            db.history().touch(last.id, title.ifBlank { last.title }, now)
        } else {
            db.history().insert(HistoryEntity(url = url, title = title, visitedAt = now))
        }
    }

    suspend fun updateTitle(url: String, title: String) {
        val last = db.history().latest() ?: return
        if (last.url == url && title.isNotBlank()) db.history().touch(last.id, title, last.visitedAt)
    }

    suspend fun delete(id: Long) = db.history().delete(id)
    suspend fun clear() = db.history().clear()
}

class BookmarkRepository(private val db: AppDatabase) {
    fun all(): Flow<List<BookmarkEntity>> = db.bookmarks().all()
    fun isBookmarked(url: String): Flow<Boolean> = db.bookmarks().isBookmarked(url)
    suspend fun add(url: String, title: String) =
        db.bookmarks().insert(BookmarkEntity(url = url, title = title.ifBlank { url }, createdAt = System.currentTimeMillis()))
    suspend fun remove(url: String) = db.bookmarks().deleteByUrl(url)
    suspend fun delete(id: Long) = db.bookmarks().delete(id)
    suspend fun update(id: Long, title: String, url: String) = db.bookmarks().update(id, title, url)
}

class ShortcutRepository(private val db: AppDatabase) {
    fun all(): Flow<List<ShortcutEntity>> = db.shortcuts().all()

    suspend fun add(title: String, url: String) {
        val pos = db.shortcuts().maxPosition() + 1
        db.shortcuts().insert(ShortcutEntity(title = title, url = url, position = pos))
    }

    suspend fun delete(id: Long) = db.shortcuts().delete(id)

    /** Seeds a few neutral defaults the first time the app runs. */
    suspend fun seedIfEmpty() {
        if (db.shortcuts().count() > 0) return
        listOf(
            "Google" to "https://www.google.com/",
            "YouTube" to "https://m.youtube.com/",
            "Wikipedia" to "https://www.wikipedia.org/",
            "News" to "https://news.google.com/",
        ).forEach { (t, u) -> add(t, u) }
    }
}

class SitePermissionRepository(private val db: AppDatabase) {
    fun all(): Flow<List<SitePermissionEntity>> = db.sitePermissions().all()

    /** true = allowed, false = blocked, null = ask. */
    suspend fun decision(origin: String, type: SitePermission): Boolean? =
        db.sitePermissions().get(origin, type.name)?.allowed

    suspend fun set(origin: String, type: SitePermission, allowed: Boolean) =
        db.sitePermissions().upsert(SitePermissionEntity(origin, type.name, allowed, System.currentTimeMillis()))

    suspend fun reset(origin: String, type: String) = db.sitePermissions().delete(origin, type)
    suspend fun resetOrigin(origin: String) = db.sitePermissions().deleteOrigin(origin)
    suspend fun clear() = db.sitePermissions().clear()
}
