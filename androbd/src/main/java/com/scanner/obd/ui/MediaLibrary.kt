package com.scanner.obd.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class LocalMedia(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val albumId: Long = 0L,
)

object MediaLibrary {
    val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    val videoPermission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

    fun has(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun songs(context: Context): List<LocalMedia> = query(
        context,
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
        ),
        "${MediaStore.Audio.Media.IS_MUSIC} != 0",
        "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
    )

    fun videos(context: Context): List<LocalMedia> = query(
        context,
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.ARTIST,
            MediaStore.Video.Media.DURATION,
        ),
        null,
        "${MediaStore.Video.Media.DATE_ADDED} DESC",
    )

    private fun query(
        context: Context,
        collection: Uri,
        projection: Array<String>,
        selection: String?,
        order: String,
    ): List<LocalMedia> = runCatching {
        context.contentResolver.query(collection, projection, selection, null, order)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    add(
                        LocalMedia(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            title = cursor.getString(1).orEmpty(),
                            artist = cursor.getString(2).orEmpty().takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty(),
                            durationMs = cursor.getLong(3),
                            albumId = if (cursor.columnCount > 4) cursor.getLong(4) else 0L,
                        ),
                    )
                }
            }
        }
    }.getOrNull().orEmpty()

    /** Cover art or video frame; Android only offers this from version 10 on. */
    fun thumbnail(context: Context, uri: Uri, px: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(px, px), null) }.getOrNull()
        } else {
            null
        }
}
