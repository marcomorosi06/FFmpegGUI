package com.cuscus.ffmpeggui.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Copies of finished exports in the phone's shared folders, where galleries,
 * music players and file managers find them: videos in Movies, sounds in
 * Music, pictures (and GIFs) in Pictures, anything else (a zip of parts) in
 * Download, each in an FFmpegGUI folder. Through MediaStore: the app adds
 * its own files there, which needs no permission (Android 10 and later, all
 * the app runs on).
 */
object PublicCopies {

    /**
     * The MIME type of [file] by its extension, or null. Older Android versions
     * do not know every format the app writes (AVIF came with Android 12): those
     * are named here, so the copy still lands with the pictures or the videos.
     */
    fun mimeTypeOf(file: File): String? {
        val extension = file.extension.lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: KNOWN_TYPES[extension]
    }

    private val KNOWN_TYPES = mapOf("avif" to "image/avif", "webm" to "video/webm")

    /** Whether copies can be made: always, kept for the settings that ask. */
    const val available: Boolean = true

    /**
     * Copies [file]; the folder it went to ("Movies/FFmpegGUI"), or null when it
     * could not be copied (nothing is left half written). [subfolder] goes inside
     * the FFmpegGUI folder ("Pictures/FFmpegGUI/Stickers"). Call it off the main thread.
     */
    fun save(context: Context, file: File, subfolder: String? = null): String? {
        if (!file.isFile) return null
        val mime = mimeTypeOf(file) ?: "application/octet-stream"
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val (collection: Uri, directory: String) = when {
            mime.startsWith("video/") -> MediaStore.Video.Media.getContentUri(volume) to Environment.DIRECTORY_MOVIES
            mime.startsWith("audio/") -> MediaStore.Audio.Media.getContentUri(volume) to Environment.DIRECTORY_MUSIC
            // (Not every gallery takes an SVG: it goes with the downloads.)
            mime.startsWith("image/") && mime != "image/svg+xml" -> MediaStore.Images.Media.getContentUri(volume) to Environment.DIRECTORY_PICTURES
            else -> MediaStore.Downloads.getContentUri(volume) to Environment.DIRECTORY_DOWNLOADS
        }
        val folder = if (subfolder == null) "$directory/$FOLDER" else "$directory/$FOLDER/$subfolder"
        return insert(context, collection, folder, file, mime)
    }

    /**
     * Copies [file], the subtitles (.srt) of an export, beside the copy of its
     * video: into [videoFolder] ("Movies/FFmpegGUI", what [save] returned for the
     * video) where Android takes a subtitle file there, else into
     * Download/FFmpegGUI. The folder it went to, or null when it could not be
     * copied (nothing is left half written). Call it off the main thread.
     */
    fun saveSubtitles(context: Context, file: File, videoFolder: String?): String? {
        if (!file.isFile) return null
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        if (videoFolder != null) {
            insert(context, MediaStore.Files.getContentUri(volume), videoFolder, file, SUBRIP)?.let { return it }
        }
        return insert(context, MediaStore.Downloads.getContentUri(volume), "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER", file, SUBRIP)
    }

    /** Adds [file] to [collection] in [folder] as [mime]; the folder, or null (any half-written entry removed). */
    private fun insert(context: Context, collection: Uri, folder: String, file: File, mime: String): String? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(collection, values)
        } catch (e: RuntimeException) {
            // A folder that does not take this kind of file (a subtitle file in Movies, on some versions).
            null
        } ?: return null
        return try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("No stream for $uri")
            out.use { stream -> file.inputStream().use { it.copyTo(stream) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            folder
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    /** The MIME type of a SubRip file. */
    private const val SUBRIP = "application/x-subrip"

    /** The folder the copies go to, inside each shared folder. */
    private const val FOLDER = "FFmpegGUI"
}
