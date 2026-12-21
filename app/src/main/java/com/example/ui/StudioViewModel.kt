package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.StudioAiRepository
import com.example.data.audio.AudioPlayerController
import com.example.data.audio.FileStorageHelper
import com.example.data.audio.WaveformExtractor
import com.example.data.local.LocalStudioRepository
import com.example.data.local.StudioDatabase
import com.example.domain.model.AiTaskState
import com.example.domain.model.AiTranscribeMode
import com.example.domain.model.AppDestination
import com.example.domain.model.AudioTrackInfo
import com.example.domain.model.GeneratedVoiceClip
import com.example.domain.model.SavedProject
import com.example.domain.model.SrtCue
import com.example.domain.model.StoryStyle
import com.example.domain.model.SyncReport
import com.example.domain.model.VoiceCatalog
import com.example.domain.model.VoicePersona
import com.example.domain.srt.SrtEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "StudioViewModel"

data class StudioUiState(
    val currentTab: AppDestination = AppDestination.SYNC_EDITOR,
    val projectId: Long = 0L,
    val projectTitle: String = "নতুন প্রজেক্ট",
    val audioTrack: AudioTrackInfo? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val isExtractingWaveform: Boolean = false,
    val cues: List<SrtCue> = emptyList(),
    val srtFileName: String = "bangla_subtitles.srt",
    val totalOffsetMs: Long = 0L,
    val autoScrollEnabled: Boolean = true,
    val loopingCueId: Long? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val syncAiState: AiTaskState = AiTaskState.Idle,
    val selectedTranscribeMode: AiTranscribeMode = AiTranscribeMode.BENGALI_TRANSCRIBE,
    val editingCue: SrtCue? = null,
    val showSyncReportDialog: Boolean = false,
    val showAiTranscribeSheet: Boolean = false,
    // Voice Studio state
    val storyTitle: String = "",
    val storyScript: String = "",
    val selectedVoice: VoicePersona = VoiceCatalog.personas.first(),
    val selectedStyle: StoryStyle = StoryStyle.WARM_STORY,
    val voiceAiState: AiTaskState = AiTaskState.Idle,
    val scriptEnhanceState: AiTaskState = AiTaskState.Idle,
    val latestGeneratedClip: GeneratedVoiceClip? = null,
    val activeClipPlaybackPath: String? = null,
    val activeClipPeaks: List<Float> = emptyList(),
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val context get() = getApplication<Application>()
    private val aiRepository = StudioAiRepository()
    private val localRepo = LocalStudioRepository(StudioDatabase.getInstance(application).studioDao())

    val syncPlayer = AudioPlayerController(viewModelScope)
    val voicePreviewPlayer = AudioPlayerController(viewModelScope)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val undoStack = ArrayDeque<List<SrtCue>>()
    private val redoStack = ArrayDeque<List<SrtCue>>()
    private var activeSyncAiJob: Job? = null

    val savedProjects: StateFlow<List<SavedProject>> = localRepo.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceClips: StateFlow<List<GeneratedVoiceClip>> = localRepo.observeVoiceClips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeCueIndex: StateFlow<Int> = combine(
        _uiState,
        syncPlayer.positionMs,
    ) { state, posMs ->
        SrtEngine.findActiveCueIndex(state.cues, posMs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)

    val syncReport: StateFlow<SyncReport> = combine(
        _uiState,
        syncPlayer.durationMs,
    ) { state, dur ->
        val effectiveDur = if (dur > 0L) dur else state.audioTrack?.durationMs ?: 0L
        SrtEngine.analyzeSync(state.cues, effectiveDur)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SyncReport(100, emptyList(), 0, 0L, 0L),
    )

    fun selectTab(tab: AppDestination) {
        if (tab != AppDestination.SYNC_EDITOR && syncPlayer.isPlaying.value) {
            syncPlayer.pause()
        }
        if (tab != AppDestination.VOICE_STUDIO && voicePreviewPlayer.isPlaying.value) {
            voicePreviewPlayer.pause()
        }
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun importAudio(uri: Uri) {
        viewModelScope.launch {
            try {
                voicePreviewPlayer.pause()
                val track = FileStorageHelper.importAudioUri(context, uri)
                val loadedDuration = syncPlayer.loadFile(track.localPath)
                val resolvedTrack = track.copy(
                    durationMs = if (loadedDuration > 0L) loadedDuration else track.durationMs
                )
                val suggestedTitle = track.displayName.substringBeforeLast('.').ifBlank { "নতুন প্রজেক্ট" }
                _uiState.update {
                    it.copy(
                        audioTrack = resolvedTrack,
                        projectTitle = if (it.cues.isEmpty() || it.projectId == 0L) suggestedTitle else it.projectTitle,
                        srtFileName = "${suggestedTitle}.srt",
                        waveformPeaks = emptyList(),
                        isExtractingWaveform = true,
                        loopingCueId = null,
                        syncAiState = AiTaskState.Idle,
                    )
                }
                emitMessage("অডিও লোড হয়েছে: ${track.displayName}")
                val peaks = WaveformExtractor.extractPeaks(resolvedTrack.localPath, bucketCount = 128)
                _uiState.update {
                    it.copy(waveformPeaks = peaks, isExtractingWaveform = false)
                }
                persistCurrentProject()
            } catch (e: Exception) {
                Log.e(TAG, "Audio import failed", e)
                _uiState.update { it.copy(isExtractingWaveform = false) }
                emitMessage("অডিও লোড করা যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}")
            }
        }
    }

    fun importSrt(uri: Uri) {
        viewModelScope.launch {
            try {
                val (fileName, rawText) = FileStorageHelper.readTextFromUri(context, uri)
                val parsed = SrtEngine.parse(rawText)
                if (parsed.isEmpty()) {
                    emitMessage("ফাইলটিতে সঠিক SRT টাইমকোড পাওয়া যায়নি।")
                    return@launch
                }
                pushUndoSnapshot()
                _uiState.update {
                    it.copy(
                        cues = parsed,
                        srtFileName = fileName,
                        totalOffsetMs = 0L,
                        loopingCueId = null,
                    )
                }
                emitMessage("${parsed.size}টি সাবটাইটেল লাইন লোড হয়েছে")
                persistCurrentProject()
            } catch (e: Exception) {
                Log.e(TAG, "SRT import failed", e)
                emitMessage("SRT পড়া যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}")
            }
        }
    }

    fun exportSrtToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val srtText = SrtEngine.format(_uiState.value.cues)
                if (srtText.isBlank()) {
                    emitMessage("সেভ করার মতো কোনো সাবটাইটেল নেই।")
                    return@launch
                }
                FileStorageHelper.writeTextToUri(context, uri, srtText)
                emitMessage("SRT ফাইল সফলভাবে সংরক্ষিত হয়েছে!")
            } catch (e: Exception) {
                Log.e(TAG, "SRT export failed", e)
                emitMessage("সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "অজানা ত্রুটি"}")
            }
        }
    }

    fun shareCurrentSrt() {
        val srtText = SrtEngine.format(_uiState.value.cues)
        if (srtText.isBlank()) {
            emitMessage("শেয়ার করার মতো কোনো সাবটাইটেল নেই।")
            return
        }
        try {
            FileStorageHelper.shareSrtContent(context, _uiState.value.srtFileName, srtText)
        } catch (e: Exception) {
            Log.e(TAG, "Share SRT failed", e)
            emitMessage("শেয়ার করা যায়নি")
        }
    }

    fun exportVoiceClipToUri(filePath: String, uri: Uri) {
        viewModelScope.launch {
            try {
                FileStorageHelper.copyFileToUri(context, filePath, uri)
                emitMessage("ভয়েস অডিও (.wav) সংরক্ষিত হয়েছে!")
            } catch (e: Exception) {
                Log.e(TAG, "Export voice failed", e)
                emitMessage("অডিও সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun shareVoiceClip(clip: GeneratedVoiceClip) {
        try {
            FileStorageHelper.shareAudioFile(context, clip.filePath, clip.title)
        } catch (e: Exception) {
            emitMessage("অডিও শেয়ার করা যায়নি")
        }
    }

    fun shiftAllCues(offsetMs: Long) {
        if (_uiState.value.cues.isEmpty()) return
        pushUndoSnapshot()
        val shifted = SrtEngine.shiftAll(_uiState.value.cues, offsetMs)
        _uiState.update {
            it.copy(
                cues = shifted,
                totalOffsetMs = it.totalOffsetMs + offsetMs,
            )
        }
        val label = if (offsetMs >= 0) "+${offsetMs}ms" else "${offsetMs}ms"
        emitMessage("সব সাবটাইটেল $label সরানো হয়েছে")
        persistCurrentProject()
    }

    fun resetOffset() {
        val delta = -_uiState.value.totalOffsetMs
        if (delta == 0L || _uiState.value.cues.isEmpty()) return
        pushUndoSnapshot()
        val shifted = SrtEngine.shiftAll(_uiState.value.cues, delta)
        _uiState.update {
            it.copy(cues = shifted, totalOffsetMs = 0L)
        }
        emitMessage("অফসেট রিসেট করা হয়েছে")
        persistCurrentProject()
    }

    fun toggleAutoScroll() {
        _uiState.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled) }
    }

    fun toggleLoopCue(cue: SrtCue) {
        if (_uiState.value.loopingCueId == cue.id) {
            syncPlayer.clearLoopRange()
            _uiState.update { it.copy(loopingCueId = null) }
            emitMessage("লুপ বন্ধ হয়েছে")
        } else {
            syncPlayer.setLoopRange(cue.startMs, cue.endMs)
            syncPlayer.seekTo(cue.startMs)
            if (!syncPlayer.isPlaying.value) {
                syncPlayer.play()
            }
            _uiState.update { it.copy(loopingCueId = cue.id) }
            emitMessage("লাইন #${cue.index} লুপ চালু হয়েছে")
        }
    }

    fun jumpToCue(cue: SrtCue) {
        syncPlayer.seekTo(cue.startMs)
        if (_uiState.value.loopingCueId != null && _uiState.value.loopingCueId != cue.id) {
            syncPlayer.clearLoopRange()
            _uiState.update { it.copy(loopingCueId = null) }
        }
    }

    fun addCueAtCurrentPosition() {
        pushUndoSnapshot()
        val now = syncPlayer.positionMs.value
        val total = syncPlayer.durationMs.value.takeIf { it > 0L } ?: (now + 3000L)
        val end = (now + 2500L).coerceAtMost(total.coerceAtLeast(now + 1000L))
        val newCue = SrtCue(
            id = SrtEngine.nextId(),
            index = _uiState.value.cues.size + 1,
            startMs = now,
            endMs = end,
            text = "নতুন সাবটাইটেল লাইন",
        )
        val updated = SrtEngine.renumber((_uiState.value.cues + newCue).sortedBy { it.startMs })
        _uiState.update { it.copy(cues = updated, editingCue = updated.firstOrNull { c -> c.id == newCue.id }) }
        persistCurrentProject()
    }

    fun openCueEditor(cue: SrtCue) {
        _uiState.update { it.copy(editingCue = cue) }
    }

    fun dismissCueEditor() {
        _uiState.update { it.copy(editingCue = null) }
    }

    fun saveEditedCue(updatedCue: SrtCue) {
        if (updatedCue.endMs <= updatedCue.startMs) {
            emitMessage("শেষ সময় অবশ্যই শুরুর সময়ের চেয়ে বড় হতে হবে")
            return
        }
        pushUndoSnapshot()
        val updatedList = SrtEngine.renumber(
            _uiState.value.cues
                .map { if (it.id == updatedCue.id) updatedCue else it }
                .sortedBy { it.startMs }
        )
        _uiState.update { it.copy(cues = updatedList, editingCue = null) }
        persistCurrentProject()
    }

    fun splitCue(cue: SrtCue) {
        pushUndoSnapshot()
        val (first, second) = SrtEngine.splitCue(cue)
        val mutable = _uiState.value.cues.toMutableList()
        val idx = mutable.indexOfFirst { it.id == cue.id }
        if (idx >= 0) {
            mutable.removeAt(idx)
            mutable.add(idx, second)
            mutable.add(idx, first)
        }
        _uiState.update { it.copy(cues = SrtEngine.renumber(mutable), editingCue = null) }
        emitMessage("লাইন #${cue.index} দুই ভাগে ভাগ করা হয়েছে")
        persistCurrentProject()
    }

    fun mergeCueWithNext(cue: SrtCue) {
        val current = _uiState.value.cues
        val idx = current.indexOfFirst { it.id == cue.id }
        if (idx < 0 || idx >= current.lastIndex) {
            emitMessage("পরবর্তী কোনো লাইন নেই মার্জ করার জন্য")
            return
        }
        pushUndoSnapshot()
        val merged = SrtEngine.mergeCues(current[idx], current[idx + 1])
        val mutable = current.toMutableList()
        mutable.removeAt(idx + 1)
        mutable[idx] = merged
        _uiState.update { it.copy(cues = SrtEngine.renumber(mutable), editingCue = null) }
        emitMessage("দুটি লাইন একসাথে মার্জ করা হয়েছে")
        persistCurrentProject()
    }

    fun deleteCue(cue: SrtCue) {
        pushUndoSnapshot()
        val updated = SrtEngine.renumber(_uiState.value.cues.filterNot { it.id == cue.id })
        _uiState.update {
            it.copy(
                cues = updated,
                editingCue = null,
                loopingCueId = if (it.loopingCueId == cue.id) {
                    syncPlayer.clearLoopRange()
                    null
                } else {
                    it.loopingCueId
                },
            )
        }
        emitMessage("সাবটাইটেল লাইন মুছে ফেলা হয়েছে")
        persistCurrentProject()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.cues)
        _uiState.update {
            it.copy(
                cues = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        persistCurrentProject()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.cues)
        _uiState.update {
            it.copy(
                cues = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        persistCurrentProject()
    }

    fun setTranscribeMode(mode: AiTranscribeMode) {
        _uiState.update { it.copy(selectedTranscribeMode = mode) }
    }

    fun setShowAiTranscribeSheet(show: Boolean) {
        _uiState.update { it.copy(showAiTranscribeSheet = show) }
    }

    fun setShowSyncReportDialog(show: Boolean) {
        _uiState.update { it.copy(showSyncReportDialog = show) }
    }

    fun generateBengaliSrtWithAi() {
        val track = _uiState.value.audioTrack
        if (track == null) {
            emitMessage("আগে একটি অডিও ফাইল ইমপোর্ট করুন।")
            return
        }
        activeSyncAiJob?.cancel()
        val mode = _uiState.value.selectedTranscribeMode
        _uiState.update {
            it.copy(
                showAiTranscribeSheet = false,
                syncAiState = AiTaskState.Loading("অডিও খণ্ডে ভাগ করে প্রস্তুত করা হচ্ছে..."),
            )
        }
        pushUndoSnapshot()
        activeSyncAiJob = viewModelScope.launch {
            try {
                val cues = aiRepository.generateBengaliSrtFromAudio(
                    context = context,
                    track = track,
                    mode = mode,
                    onProgress = { status ->
                        _uiState.update { it.copy(syncAiState = AiTaskState.Streaming(status)) }
                    },
                    onPartialCues = { partial ->
                        _uiState.update {
                            it.copy(
                                cues = partial,
                                totalOffsetMs = 0L,
                                loopingCueId = null,
                            )
                        }
                    },
                )
                _uiState.update {
                    it.copy(
                        cues = cues,
                        totalOffsetMs = 0L,
                        loopingCueId = null,
                        syncAiState = AiTaskState.Success("${cues.size}টি বাংলা সাবটাইটেল তৈরি হয়েছে!"),
                    )
                }
                emitMessage("AI ${cues.size}টি বাংলা সাবটাইটেল তৈরি করেছে!")
                persistCurrentProject()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI SRT generation timed out", e)
                val savedCount = _uiState.value.cues.size
                _uiState.update {
                    it.copy(
                        syncAiState = AiTaskState.Error(
                            if (savedCount > 0) {
                                "একটি অংশে সময় শেষ হয়েছে। এখন পর্যন্ত তৈরি ${savedCount}টি লাইন সংরক্ষিত আছে—আবার চেষ্টা করুন।"
                            } else {
                                "নেটওয়ার্ক ধীর বা সময় বেশি লেগেছে। ইন্টারনেট সংযোগ দেখে আবার চেষ্টা করুন।"
                            }
                        )
                    )
                }
                if (savedCount > 0) persistCurrentProject()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI SRT generation failed", e)
                _uiState.update {
                    it.copy(
                        syncAiState = AiTaskState.Error(e.localizedMessage ?: "বাংলা SRT তৈরি করতে সমস্যা হয়েছে।")
                    )
                }
            } finally {
                activeSyncAiJob = null
            }
        }
    }

    fun polishExistingSrtWithAi() {
        val cues = _uiState.value.cues
        if (cues.isEmpty()) {
            emitMessage("পরিমার্জন করার জন্য আগে SRT আনুন বা তৈরি করুন।")
            return
        }
        activeSyncAiJob?.cancel()
        val duration = syncPlayer.durationMs.value.takeIf { it > 0L }
            ?: _uiState.value.audioTrack?.durationMs ?: 0L
        _uiState.update {
            it.copy(syncAiState = AiTaskState.Loading("বাংলা বানান ও সিঙ্ক পরীক্ষা হচ্ছে..."))
        }
        activeSyncAiJob = viewModelScope.launch {
            try {
                val polished = aiRepository.polishBengaliSrt(
                    cues = cues,
                    audioDurationMs = duration,
                    onProgress = { status ->
                        _uiState.update { it.copy(syncAiState = AiTaskState.Streaming(status)) }
                    },
                )
                pushUndoSnapshot()
                _uiState.update {
                    it.copy(
                        cues = polished,
                        syncAiState = AiTaskState.Success("বাংলা বানান ও টাইমিং পরিমার্জিত হয়েছে!"),
                    )
                }
                emitMessage("সাবটাইটেল পরিমার্জিত হয়েছে!")
                persistCurrentProject()
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(syncAiState = AiTaskState.Error("পরিমার্জন করতে সময় বেশি লেগেছে। আবার চেষ্টা করুন।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI polish failed", e)
                _uiState.update {
                    it.copy(syncAiState = AiTaskState.Error(e.localizedMessage ?: "পরিমার্জন ব্যর্থ হয়েছে।"))
                }
            } finally {
                activeSyncAiJob = null
            }
        }
    }

    fun dismissSyncAiBanner() {
        activeSyncAiJob?.cancel()
        activeSyncAiJob = null
        _uiState.update { it.copy(syncAiState = AiTaskState.Idle) }
    }

    fun dismissVoiceAiBanner() {
        _uiState.update { it.copy(voiceAiState = AiTaskState.Idle) }
    }

    fun dismissScriptEnhanceBanner() {
        _uiState.update { it.copy(scriptEnhanceState = AiTaskState.Idle) }
    }

    // --- Voice Studio Actions ---

    fun updateStoryTitle(title: String) {
        _uiState.update { it.copy(storyTitle = title) }
    }

    fun updateStoryScript(script: String) {
        _uiState.update { it.copy(storyScript = script) }
    }

    fun selectVoicePersona(persona: VoicePersona) {
        _uiState.update { it.copy(selectedVoice = persona) }
    }

    fun selectStoryStyle(style: StoryStyle) {
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun importScriptFromCurrentSrt() {
        val text = _uiState.value.cues.joinToString("\n") { it.text.trim() }.trim()
        if (text.isEmpty()) {
            emitMessage("সিঙ্ক এডিটরে কোনো সাবটাইটেল নেই।")
            return
        }
        _uiState.update {
            it.copy(
                storyScript = text,
                storyTitle = it.storyTitle.ifBlank { it.projectTitle },
            )
        }
        emitMessage("SRT টেক্সট ভয়েস স্টুডিওতে আনা হয়েছে")
    }

    fun enhanceScriptWithAi() {
        val script = _uiState.value.storyScript.trim()
        if (script.isEmpty()) {
            emitMessage("আগে গল্প বা টেক্সট লিখুন।")
            return
        }
        val style = _uiState.value.selectedStyle
        _uiState.update {
            it.copy(scriptEnhanceState = AiTaskState.Loading("গল্পের ছন্দ ও আবেগ সাজানো হচ্ছে..."))
        }
        viewModelScope.launch {
            try {
                val enhanced = aiRepository.enhanceStoryScript(script, style) { partial ->
                    _uiState.update {
                        it.copy(scriptEnhanceState = AiTaskState.Streaming("স্ক্রিপ্ট লেখা হচ্ছে...", partial))
                    }
                }
                _uiState.update {
                    it.copy(
                        storyScript = enhanced,
                        scriptEnhanceState = AiTaskState.Success("স্টোরিটেলিং স্ক্রিপ্ট প্রস্তুত!"),
                    )
                }
                emitMessage("AI স্ক্রিপ্টটিকে আরও প্রাণবন্ত করেছে!")
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(scriptEnhanceState = AiTaskState.Error("সময় শেষ হয়েছে। আবার চেষ্টা করুন।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Script enhancement failed", e)
                _uiState.update {
                    it.copy(scriptEnhanceState = AiTaskState.Error(e.localizedMessage ?: "স্ক্রিপ্ট উন্নত করা যায়নি।"))
                }
            }
        }
    }

    fun generateStoryVoice() {
        val state = _uiState.value
        val script = state.storyScript.trim()
        if (script.isEmpty()) {
            emitMessage("ভয়েস তৈরির জন্য আগে টেক্সট লিখুন।")
            return
        }
        val title = state.storyTitle.trim().ifBlank {
            script.take(24).replace("\n", " ")
        }

        _uiState.update {
            it.copy(voiceAiState = AiTaskState.Loading("${state.selectedVoice.nameBn} কণ্ঠে ভয়েস তৈরি হচ্ছে..."))
        }

        viewModelScope.launch {
            try {
                val wavBytes = aiRepository.generateStoryVoiceWav(
                    scriptText = script,
                    voice = state.selectedVoice,
                    style = state.selectedStyle,
                )
                val (filePath, durationMs) = FileStorageHelper.saveVoiceBytes(context, title, wavBytes)
                val clip = GeneratedVoiceClip(
                    id = 0L,
                    title = title,
                    scriptText = script,
                    voiceId = state.selectedVoice.id,
                    voiceLabelBn = state.selectedVoice.nameBn,
                    styleLabelBn = state.selectedStyle.labelBn,
                    filePath = filePath,
                    durationMs = durationMs,
                    createdAtMs = System.currentTimeMillis(),
                )
                val savedId = localRepo.saveVoiceClip(clip)
                val savedClip = clip.copy(id = savedId)

                syncPlayer.pause()
                voicePreviewPlayer.loadFile(filePath)
                val peaks = WaveformExtractor.extractPeaks(filePath, bucketCount = 64)

                _uiState.update {
                    it.copy(
                        latestGeneratedClip = savedClip,
                        activeClipPlaybackPath = filePath,
                        activeClipPeaks = peaks,
                        voiceAiState = AiTaskState.Success("ন্যাচারাল ভয়েস তৈরি হয়েছে!"),
                    )
                }
                emitMessage("স্টোরিটেলিং ভয়েস প্রস্তুত!")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice TTS timed out", e)
                _uiState.update {
                    it.copy(voiceAiState = AiTaskState.Error("ভয়েস তৈরি করতে সময় বেশি লেগেছে। ছোট অনুচ্ছেদ দিয়ে চেষ্টা করুন।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice TTS generation failed", e)
                _uiState.update {
                    it.copy(voiceAiState = AiTaskState.Error(e.localizedMessage ?: "ভয়েস তৈরি ব্যর্থ হয়েছে।"))
                }
            }
        }
    }

    fun playVoiceClip(clip: GeneratedVoiceClip) {
        viewModelScope.launch {
            syncPlayer.pause()
            if (_uiState.value.activeClipPlaybackPath == clip.filePath) {
                voicePreviewPlayer.togglePlayPause()
            } else {
                voicePreviewPlayer.loadFile(clip.filePath)
                val peaks = WaveformExtractor.extractPeaks(clip.filePath, bucketCount = 64)
                _uiState.update {
                    it.copy(
                        latestGeneratedClip = clip,
                        activeClipPlaybackPath = clip.filePath,
                        activeClipPeaks = peaks,
                    )
                }
                voicePreviewPlayer.play()
            }
        }
    }

    fun openVoiceClipInSyncEditor(clip: GeneratedVoiceClip, createDraftSrt: Boolean = true) {
        viewModelScope.launch {
            voicePreviewPlayer.pause()
            val file = File(clip.filePath)
            if (!file.exists()) {
                emitMessage("অডিও ফাইলটি খুঁজে পাওয়া যায়নি")
                return@launch
            }
            val duration = syncPlayer.loadFile(clip.filePath).takeIf { it > 0L } ?: clip.durationMs
            val draftCues = if (createDraftSrt) {
                SrtEngine.createTimedDraftFromScript(clip.scriptText, duration)
            } else {
                emptyList()
            }
            val track = AudioTrackInfo(
                localPath = clip.filePath,
                displayName = "${clip.title}.wav",
                mimeType = "audio/wav",
                sizeBytes = file.length(),
                durationMs = duration,
            )
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    currentTab = AppDestination.SYNC_EDITOR,
                    projectId = 0L,
                    projectTitle = clip.title,
                    audioTrack = track,
                    cues = draftCues,
                    srtFileName = "${clip.title}.srt",
                    totalOffsetMs = 0L,
                    loopingCueId = null,
                    canUndo = false,
                    canRedo = false,
                    isExtractingWaveform = true,
                    waveformPeaks = emptyList(),
                )
            }
            val peaks = WaveformExtractor.extractPeaks(clip.filePath, bucketCount = 128)
            _uiState.update { it.copy(waveformPeaks = peaks, isExtractingWaveform = false) }
            persistCurrentProject()
            emitMessage("ভয়েস অডিও ও খসড়া SRT এডিটরে খোলা হয়েছে!")
        }
    }

    fun deleteVoiceClip(clip: GeneratedVoiceClip) {
        viewModelScope.launch {
            if (_uiState.value.activeClipPlaybackPath == clip.filePath) {
                voicePreviewPlayer.releasePlayer()
                _uiState.update {
                    it.copy(
                        latestGeneratedClip = if (it.latestGeneratedClip?.id == clip.id) null else it.latestGeneratedClip,
                        activeClipPlaybackPath = null,
                        activeClipPeaks = emptyList(),
                    )
                }
            }
            try {
                File(clip.filePath).delete()
            } catch (_: Exception) {
            }
            localRepo.deleteVoiceClip(clip.id)
            emitMessage("ভয়েস ক্লিপ মুছে ফেলা হয়েছে")
        }
    }

    // --- Saved Projects ---

    fun openSavedProject(project: SavedProject) {
        viewModelScope.launch {
            voicePreviewPlayer.pause()
            val cues = SrtEngine.fromJson(project.cuesJson)
            val audioFile = project.audioPath?.let { File(it) }?.takeIf { it.exists() }
            val loadedDuration = audioFile?.let { syncPlayer.loadFile(it.absolutePath) } ?: 0L
            val track = audioFile?.let {
                AudioTrackInfo(
                    localPath = it.absolutePath,
                    displayName = project.audioName ?: it.name,
                    mimeType = project.audioMimeType ?: "audio/mpeg",
                    sizeBytes = it.length(),
                    durationMs = if (loadedDuration > 0L) loadedDuration else project.audioDurationMs,
                )
            }
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    currentTab = AppDestination.SYNC_EDITOR,
                    projectId = project.id,
                    projectTitle = project.title,
                    audioTrack = track,
                    cues = cues,
                    srtFileName = "${project.title}.srt",
                    totalOffsetMs = 0L,
                    loopingCueId = null,
                    canUndo = false,
                    canRedo = false,
                    waveformPeaks = emptyList(),
                    isExtractingWaveform = track != null,
                )
            }
            if (track != null) {
                val peaks = WaveformExtractor.extractPeaks(track.localPath, bucketCount = 128)
                _uiState.update { it.copy(waveformPeaks = peaks, isExtractingWaveform = false) }
            }
            emitMessage("প্রজেক্ট খোলা হয়েছে: ${project.title}")
        }
    }

    fun deleteSavedProject(project: SavedProject) {
        viewModelScope.launch {
            localRepo.deleteProject(project.id)
            if (_uiState.value.projectId == project.id) {
                _uiState.update { it.copy(projectId = 0L) }
            }
            emitMessage("প্রজেক্ট মুছে ফেলা হয়েছে")
        }
    }

    fun startNewProject() {
        syncPlayer.releasePlayer()
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                currentTab = AppDestination.SYNC_EDITOR,
                projectId = 0L,
                projectTitle = "নতুন প্রজেক্ট",
                audioTrack = null,
                waveformPeaks = emptyList(),
                isExtractingWaveform = false,
                cues = emptyList(),
                srtFileName = "bangla_subtitles.srt",
                totalOffsetMs = 0L,
                loopingCueId = null,
                canUndo = false,
                canRedo = false,
                syncAiState = AiTaskState.Idle,
            )
        }
    }

    private fun pushUndoSnapshot() {
        undoStack.addLast(_uiState.value.cues)
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
        }
    }

    private fun persistCurrentProject() {
        val state = _uiState.value
        if (state.audioTrack == null && state.cues.isEmpty()) return
        viewModelScope.launch {
            try {
                val project = SavedProject(
                    id = state.projectId,
                    title = state.projectTitle,
                    audioPath = state.audioTrack?.localPath,
                    audioName = state.audioTrack?.displayName,
                    audioMimeType = state.audioTrack?.mimeType,
                    audioDurationMs = state.audioTrack?.durationMs ?: 0L,
                    cueCount = state.cues.size,
                    cuesJson = SrtEngine.toJson(state.cues),
                    updatedAtMs = System.currentTimeMillis(),
                )
                val newId = localRepo.saveProject(project)
                if (state.projectId == 0L) {
                    _uiState.update { it.copy(projectId = newId) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Auto-save project failed", e)
            }
        }
    }

    private fun emitMessage(msg: String) {
        viewModelScope.launch { _snackbarEvents.emit(msg) }
    }

    override fun onCleared() {
        syncPlayer.releasePlayer()
        voicePreviewPlayer.releasePlayer()
        super.onCleared()
    }
}
