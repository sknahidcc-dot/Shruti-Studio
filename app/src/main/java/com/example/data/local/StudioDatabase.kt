package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.GeneratedVoiceClip
import com.example.domain.model.SavedProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val audioPath: String?,
    val audioName: String?,
    val audioMimeType: String?,
    val audioDurationMs: Long,
    val cueCount: Int,
    val cuesJson: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "voice_clips")
data class VoiceClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val scriptText: String,
    val voiceId: String,
    val voiceLabelBn: String,
    val styleLabelBn: String,
    val filePath: String,
    val durationMs: Long,
    val createdAtMs: Long,
)

@Dao
interface StudioDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    @Query("SELECT * FROM voice_clips ORDER BY createdAtMs DESC")
    fun observeVoiceClips(): Flow<List<VoiceClipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoiceClip(clip: VoiceClipEntity): Long

    @Query("DELETE FROM voice_clips WHERE id = :id")
    suspend fun deleteVoiceClip(id: Long)
}

@Database(
    entities = [ProjectEntity::class, VoiceClipEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "shroti_studio.db",
                ).build().also { INSTANCE = it }
            }
    }
}

class LocalStudioRepository(private val dao: StudioDao) {
    fun observeProjects(): Flow<List<SavedProject>> =
        dao.observeProjects().map { list ->
            list.map {
                SavedProject(
                    id = it.id,
                    title = it.title,
                    audioPath = it.audioPath,
                    audioName = it.audioName,
                    audioMimeType = it.audioMimeType,
                    audioDurationMs = it.audioDurationMs,
                    cueCount = it.cueCount,
                    cuesJson = it.cuesJson,
                    updatedAtMs = it.updatedAtMs,
                )
            }
        }

    suspend fun saveProject(project: SavedProject): Long =
        dao.upsertProject(
            ProjectEntity(
                id = project.id,
                title = project.title,
                audioPath = project.audioPath,
                audioName = project.audioName,
                audioMimeType = project.audioMimeType,
                audioDurationMs = project.audioDurationMs,
                cueCount = project.cueCount,
                cuesJson = project.cuesJson,
                updatedAtMs = project.updatedAtMs,
            )
        )

    suspend fun deleteProject(id: Long) = dao.deleteProject(id)

    fun observeVoiceClips(): Flow<List<GeneratedVoiceClip>> =
        dao.observeVoiceClips().map { list ->
            list.map {
                GeneratedVoiceClip(
                    id = it.id,
                    title = it.title,
                    scriptText = it.scriptText,
                    voiceId = it.voiceId,
                    voiceLabelBn = it.voiceLabelBn,
                    styleLabelBn = it.styleLabelBn,
                    filePath = it.filePath,
                    durationMs = it.durationMs,
                    createdAtMs = it.createdAtMs,
                )
            }
        }

    suspend fun saveVoiceClip(clip: GeneratedVoiceClip): Long =
        dao.insertVoiceClip(
            VoiceClipEntity(
                id = clip.id,
                title = clip.title,
                scriptText = clip.scriptText,
                voiceId = clip.voiceId,
                voiceLabelBn = clip.voiceLabelBn,
                styleLabelBn = clip.styleLabelBn,
                filePath = clip.filePath,
                durationMs = clip.durationMs,
                createdAtMs = clip.createdAtMs,
            )
        )

    suspend fun deleteVoiceClip(id: Long) = dao.deleteVoiceClip(id)
}
