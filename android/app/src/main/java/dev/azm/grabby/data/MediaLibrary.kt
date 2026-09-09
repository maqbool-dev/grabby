package dev.azm.grabby.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dev.azm.grabby.model.LibraryItem
import java.io.File

/**
 * Moves finished downloads into the user's shared Movies/Music folders.
 *
 * Files written to the app's own directory under Android/data are deliberately
 * excluded from media scanning, so anything left there is invisible to the
 * gallery and to every other app. Publishing through MediaStore is the only way
 * a download shows up where people expect to find it.
 */
object MediaLibrary {

    private const val FOLDER = "Grabby"

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus", "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        else -> "application/octet-stream"
    }

    fun isAudio(name: String): Boolean = mimeFor(name).startsWith("audio/")

    /**
     * Copies [source] into shared storage and removes the original. Returns the
     * content URI, or the original path when the platform is too old for this.
     */
    fun publish(context: Context, source: File): String {
        if (!supported || !source.exists()) return source.absolutePath

        val audio = isAudio(source.name)
        val collection =
            if (audio) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relative =
            (if (audio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES) + "/" + FOLDER

        val resolver = context.contentResolver
        val pending = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeFor(source.name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        return runCatching {
            val uri = resolver.insert(collection, pending)
                ?: return@runCatching source.absolutePath
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { it.copyTo(out) }
            } ?: return@runCatching source.absolutePath

            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null, null,
            )
            source.delete()
            uri.toString()
        }.getOrDefault(source.absolutePath)
    }

    /** Everything this app has published, newest first. */
    fun query(context: Context): List<LibraryItem> {
        if (!supported) return emptyList()
        return listOf(true, false).flatMap { audio -> queryOne(context, audio) }
            .sortedByDescending { it.addedAt }
    }

    private fun queryOne(context: Context, audio: Boolean): List<LibraryItem> = runCatching {
        val collection =
            if (audio) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val columns = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        val items = mutableListOf<LibraryItem>()
        context.contentResolver.query(
            collection, columns,
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("%$FOLDER%"),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameCol) ?: continue
                val size = cursor.getLong(sizeCol)
                items += LibraryItem(
                    uri = Uri.withAppendedPath(collection, cursor.getString(idCol)).toString(),
                    title = name.substringBeforeLast('.').substringBeforeLast(" [").ifBlank { name },
                    meta = "${name.substringAfterLast('.').uppercase()} · ${Fmt.bytes(size)}",
                    isAudio = audio,
                    sizeBytes = size,
                    mimeType = cursor.getString(mimeCol) ?: mimeFor(name),
                    addedAt = cursor.getLong(dateCol),
                )
            }
        }
        items
    }.getOrDefault(emptyList())
}
