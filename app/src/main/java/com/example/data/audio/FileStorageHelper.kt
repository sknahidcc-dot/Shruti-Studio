package com.example.data.audio

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.domain.model.AudioTrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object FileStorageHelper {

    fun audioDir(context: Context): File = File(context.filesDir, "studio_audio").apply { mkdirs() }

    fun voicesDir(context: Context): File = File(context.filesDir, "studio_voices").apply { mkdirs() }

    private fun exportsCacheDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun importAudioUri(context: Context, uri: Uri): AudioTrackInfo =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(context, uri) ?: "audio_${System.currentTimeMillis()}.mp3"
            val mimeType = resolver.getType(uri) ?: guessAudioMime(displayName)
            val ext = displayName.substringAfterLast('.', "").takeIf { it.length in 2..5 }
                ?: mimeToExtension(mimeType)

            val safeFile = File(audioDir(context), "track_${UUID.randomUUID().toString().take(8)}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                safeFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("অডিও ফাইল পড়া যায়নি")

            val durationMs = readDurationMs(safeFile.absolutePath)
            AudioTrackInfo(
                localPath = safeFile.absolutePath,
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = safeFile.length(),
                durationMs = durationMs,
            )
        }

    /**
     * Saves combined storytelling WAV bytes and encodes them to a real 128kbps MP3 file.
     * Falls back cleanly to WAV only if the MP3 encoder unexpectedly fails.
     */
    suspend fun saveVoiceAsMp3(
        context: Context,
        title: String,
        wavBytes: ByteArray,
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val safeBase = title
            .replace(Regex("""[^\p{L}\p{N}_-]+"""), "_")
            .trim('_')
            .take(24)
            .ifBlank { "story_voice" }
        val stamp = System.currentTimeMillis()
        val tempWav = File(exportsCacheDir(context), "${safeBase}_$stamp.wav")
        val targetMp3 = File(voicesDir(context), "${safeBase}_$stamp.mp3")

        tempWav.writeBytes(wavBytes)
        val encoded = Mp3Converter.encodeWavToMp3(tempWav, targetMp3, bitrateKbps = 128)
        if (encoded) {
            tempWav.delete()
            val durationMs = readDurationMs(targetMp3.absolutePath)
            targetMp3.absolutePath to durationMs
        } else {
            val fallbackWav = File(voicesDir(context), "${safeBase}_$stamp.wav")
            tempWav.copyTo(fallbackWav, overwrite = true)
            tempWav.delete()
            val durationMs = readDurationMs(fallbackWav.absolutePath)
            fallbackWav.absolutePath to durationMs
        }
    }

    suspend fun readTextFromUri(context: Context, uri: Uri): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val name = queryDisplayName(context, uri) ?: "subtitles.srt"
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("SRT ফাইল পড়া যায়নি")
            name to content
        }

    suspend fun writeTextToUri(context: Context, uri: Uri, text: String) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(text)
                }
            } ?: error("ফাইল সংরক্ষণ করা যায়নি")
        }

    suspend fun copyFileToUri(context: Context, sourcePath: String, targetUri: Uri) =
        withContext(Dispatchers.IO) {
            val source = File(sourcePath)
            if (!source.exists()) error("অডিও ফাইলটি পাওয়া যায়নি")
            context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                source.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: error("অডিও সংরক্ষণ করা যায়নি")
        }

    fun shareSrtContent(context: Context, fileName: String, srtText: String) {
        val cleanName = if (fileName.endsWith(".srt", ignoreCase = true)) fileName else "$fileName.srt"
        val file = File(exportsCacheDir(context), cleanName)
        file.writeText(srtText, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/x-subrip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, cleanName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "SRT ফাইল শেয়ার করুন"))
    }

    fun shareAudioFile(context: Context, filePath: String, title: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val mime = if (file.extension.equals("mp3", ignoreCase = true)) "audio/mpeg" else "audio/wav"
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "ভয়েস অডিও শেয়ার করুন"))
    }

    fun videosDir(context: Context): File = File(context.filesDir, "studio_videos").apply { mkdirs() }

    fun shareVideoFile(context: Context, filePath: String, title: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "MP4 ভিডিও শেয়ার করুন"))
    }

    fun readDurationMs(filePath: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    fun shareTextFile(context: Context, fileName: String, text: String, mimeType: String, chooserTitle: String) {
        val file = File(exportsCacheDir(context), fileName)
        file.writeText(text, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun guessAudioMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a", "mp4" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        else -> "audio/mpeg"
    }

    private fun mimeToExtension(mime: String): String = when (mime.lowercase()) {
        "audio/mpeg" -> "mp3"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
        "audio/aac" -> "aac"
        "audio/ogg" -> "ogg"
        "audio/flac" -> "flac"
        else -> "mp3"
    }
}
