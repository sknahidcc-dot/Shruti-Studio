package com.example.data.local

import android.content.Context
import com.example.data.audio.FileStorageHelper
import java.io.File

enum class ManagedFileCategory(val labelBn: String) {
    VIDEO("MP4 ভিডিও"),
    AUDIO("MP3/WAV অডিও"),
    CODE("কোড / YAML / JSON"),
}

data class ManagedOutputFile(
    val filePath: String,
    val fileName: String,
    val category: ManagedFileCategory,
    val sizeBytes: Long,
    val modifiedAtMs: Long,
) {
    val sizeLabel: String
        get() = when {
            sizeBytes >= 1024 * 1024 -> "%.1f MB".format(sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024 -> "${sizeBytes / 1024} KB"
            else -> "$sizeBytes B"
        }
}

/**
 * Lightweight on-device output & download manager so users on weak phones
 * can inspect, export, share, or clean up generated MP4, audio, code, and JSON files.
 */
object StudioFileManager {

    fun cloudExportsDir(context: Context): File =
        File(context.filesDir, "studio_cloud_exports").apply { mkdirs() }

    fun saveCloudFile(context: Context, fileName: String, content: String): File {
        val safeName = fileName.replace(Regex("""[^\p{L}\p{N}._-]+"""), "_").take(64).ifBlank { "export.txt" }
        val file = File(cloudExportsDir(context), safeName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun listAllOutputFiles(context: Context): List<ManagedOutputFile> {
        val result = mutableListOf<ManagedOutputFile>()
        val scanTargets = listOf(
            FileStorageHelper.videosDir(context) to ManagedFileCategory.VIDEO,
            FileStorageHelper.voicesDir(context) to ManagedFileCategory.AUDIO,
            cloudExportsDir(context) to ManagedFileCategory.CODE,
        )
        scanTargets.forEach { (dir, category) ->
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0L) {
                    result.add(
                        ManagedOutputFile(
                            filePath = f.absolutePath,
                            fileName = f.name,
                            category = category,
                            sizeBytes = f.length(),
                            modifiedAtMs = f.lastModified(),
                        )
                    )
                }
            }
        }
        return result.sortedByDescending { it.modifiedAtMs }
    }
}
