package com.rawi.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.rawi.core.LoadedBook
import com.rawi.core.SyncMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PState(
    val playing: Boolean = false, val globalMs: Long = 0L, val speed: Float = 1f,
    val bookId: String? = null, val sleepEndAt: Long = 0L
)

object Audio {
    lateinit var exo: ExoPlayer
    private lateinit var app: Context
    var bookId: String? = null; private set
    var sync: SyncMap? = null; private set
    private var book: LoadedBook? = null
    private var sleepEnd = 0L
    private var lastSave = 0L
    val state = MutableStateFlow(PState())
    /** يصدر id الكتاب عند انتهاء آخر جزء صوتيًا */
    val ended = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sleepJob: Job? = null

    fun init(c: Context) {
        app = c.applicationContext
        exo = ExoPlayer.Builder(app)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { publish(force = !isPlaying) }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) bookId?.let { ended.tryEmit(it) }
                publish(force = true)
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { publish() }
        })
        scope.launch { while (true) { delay(250); if (bookId != null) publish() } }
    }

    fun globalMs(): Long = sync?.globalMs(exo.currentMediaItemIndex, exo.currentPosition.coerceAtLeast(0)) ?: 0L

    private fun publish(force: Boolean = false) {
        val id = bookId
        val gm = globalMs()
        state.value = PState(exo.isPlaying, gm, exo.playbackParameters.speed, id, sleepEnd)
        val now = System.currentTimeMillis()
        if (id != null && (force || (exo.isPlaying && now - lastSave > 5000))) {
            lastSave = now
            val pg = sync?.pageAt(gm)
            Repo.update(id) { it.copy(lastMs = gm, lastPage = pg ?: it.lastPage) }
        }
    }

    fun load(b: LoadedBook, startMs: Long, play: Boolean) {
        if (bookId != b.meta.id) {
            val cover = File(b.dir, b.meta.cover).takeIf { it.isFile }?.let { Uri.fromFile(it) }
            val items = b.meta.parts.map { p ->
                MediaItem.Builder()
                    .setUri(Uri.fromFile(File(b.dir, p.path)))
                    .setMediaMetadata(
                        MediaMetadata.Builder().setTitle(b.meta.title).setArtist(b.meta.author).setArtworkUri(cover).build()
                    ).build()
            }
            book = b; bookId = b.meta.id
            sync = SyncMap(b.meta.parts, b.durations, b.meta.marks)
            val (i, l) = sync!!.locate(startMs)
            exo.setMediaItems(items, i, l)
            exo.prepare()
        } else seek(startMs)
        exo.playWhenReady = play
        app.startService(Intent(app, PlaybackService::class.java))
        publish(force = true)
    }

    fun seek(globalMs: Long) {
        val s = sync ?: return
        val (i, l) = s.locate(globalMs.coerceIn(0, s.total))
        exo.seekTo(i, l)
        publish(force = true)
    }

    fun skip(deltaMs: Long) = seek(globalMs() + deltaMs)

    fun toggle() {
        if (exo.isPlaying) exo.pause() else {
            if (exo.playbackState == Player.STATE_ENDED) seek(0)
            exo.play()
        }
    }

    fun setSpeed(f: Float) { exo.setPlaybackSpeed(f); publish() }

    fun setSleep(minutes: Int) {
        sleepJob?.cancel(); sleepEnd = 0
        if (minutes > 0) {
            sleepEnd = System.currentTimeMillis() + minutes * 60_000L
            sleepJob = scope.launch { delay(minutes * 60_000L); exo.pause(); sleepEnd = 0; publish(force = true) }
        }
        publish()
    }

    fun stop() {
        exo.stop(); exo.clearMediaItems()
        bookId = null; sync = null; book = null
        state.value = PState()
    }
}

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    override fun onCreate() { super.onCreate(); session = MediaSession.Builder(this, Audio.exo).build() }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session
    override fun onTaskRemoved(rootIntent: Intent?) { if (!Audio.exo.playWhenReady) stopSelf() }
    override fun onDestroy() { session?.release(); session = null; super.onDestroy() }
}
