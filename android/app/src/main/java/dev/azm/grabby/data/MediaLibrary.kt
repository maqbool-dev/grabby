package dev.azm.grabby.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File

/**
 * Moves finished downloads into the user's shared folders.
 *
 * Files written to the app's own directory under Android/data are deliberately
 * excluded from media scanning, so anything left there is invisible to the
 * gallery and to every other app. Publishing through MediaStore is the only way
 * a download shows up where people expect to find it.
 */
object MediaLibrary {

    /**
     * MediaStore only accepts some top-level folders per collection: video may go
     * under Movies or DCIM, audio under Music or Podcasts. Download/ belongs to a
     * different collection the gallery does not index, so it is not offered.
     */
    val VIDEO_FOLDERS = listOf("Movies/Grabby", "DCIM/Grabby")
    val AUDIO_FOLDERS = listOf("Music/Grabby", "Podcasts/Grabby")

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

    private fun collection(audio: Boolean): Uri =
        if (audio) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /**
     * Copies [source] into [folder] in shared storage and removes the original.
     * Returns the content URI, or the original path on platforms too old for this.
     */
    fun publish(context: Context, source: File, folder: String): String {
        if (!supported || !source.exists()) return source.absolutePath

        val audio = isAudio(source.name)
        val allowed = if (audio) AUDIO_FOLDERS else VIDEO_FOLDERS
        val relative = folder.takeIf { it in allowed } ?: allowed.first()

        val resolver = context.contentResolver
        val pending = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeFor(source.name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        return runCatching {
            val uri = resolver.insert(collection(audio), pending)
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

    data class Entry(
        val uri: String,
        val name: String,
        val size: Long,
        val mime: String,
        val addedAt: Long,
        val durationMs: Long,
        val audio: Boolean,
    )

    /** Everything this app has published, newest first. */
    fun query(context: Context): List<Entry> {
        if (!supported) return emptyList()
        return listOf(true, false).flatMap { queryOne(context, it) }.sortedByDescending { it.addedAt }
    }

    private fun queryOne(context: Context, audio: Boolean): List<Entry> = runCatching {
        val collection = collection(audio)
        val columns = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DURATION,
        )
        val out = mutableListOf<Entry>()
        context.contentResolver.query(
            collection, columns,
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("%Grabby%"),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val size = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mime = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val date = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val dur = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            while (c.moveToNext()) {
                val display = c.getString(name) ?: continue
                out += Entry(
                    uri = Uri.withAppendedPath(collection, c.getString(id)).toString(),
                    name = display,
                    size = c.getLong(size),
                    mime = c.getString(mime) ?: mimeFor(display),
                    addedAt = c.getLong(date),
                    durationMs = c.getLong(dur),
                    audio = audio,
                )
            }
        }
        out
    }.getOrDefault(emptyList())
}
