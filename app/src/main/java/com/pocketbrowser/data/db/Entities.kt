package com.pocketbrowser.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "history", indices = [Index("visitedAt"), Index("url")])
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val visitedAt: Long,
)

@Entity(tableName = "bookmarks", indices = [Index(value = ["url"], unique = true)])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val createdAt: Long,
)

/** Home-page quick access tiles. */
@Entity(tableName = "shortcuts")
data class ShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val position: Int,
)

/** A remembered per-site decision. [type] is a [com.pocketbrowser.data.repo.SitePermission] name. */
@Entity(tableName = "site_permissions", primaryKeys = ["origin", "type"])
data class SitePermissionEntity(
    val origin: String,
    val type: String,
    val allowed: Boolean,
    val updatedAt: Long,
)

/** Saved non-private tabs, for session restore. */
@Entity(tableName = "session_tabs")
data class SessionTabEntity(
    @PrimaryKey val id: String,
    val position: Int,
    val url: String,
    val title: String,
    val kind: String,
    val pinned: Boolean,
    val desktopMode: Boolean,
    val selected: Boolean,
)

@Entity(tableName = "downloads", indices = [Index("createdAt")])
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val mimeType: String,
    val sourceUrl: String,
    /** content:// URI of the saved file once known. */
    val contentUri: String?,
    /** android.app.DownloadManager id for http(s) downloads; null for blob:/data: saves. */
    val systemId: Long?,
    val status: Int,
    val totalBytes: Long,
    val createdAt: Long,
) {
    companion object {
        const val STATUS_RUNNING = 0
        const val STATUS_DONE = 1
        const val STATUS_FAILED = 2
    }
}
