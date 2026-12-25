package com.guitarpractice.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.guitarpractice.app.domain.Score
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Plays a [Score] in a loop. */
interface Player {
    /** The step being heard right now, or null when stopped. */
    val step: StateFlow<Int?>

    fun start(score: Score, bpm: Int, click: Boolean, notes: Boolean)
    fun update(bpm: Int, click: Boolean, notes: Boolean)
    fun stop()
}

class AudioTrackPlayer : Player {
    private val _step = MutableStateFlow<Int?>(null)
    override val step: StateFlow<Int?> = _step.asStateFlow()

    private class Session(val sequencer: StepSequencer) {
        @Volatile var running = true
    }

    private var session: Session? = null

    override fun start(score: Score, bpm: Int, click: Boolean, notes: Boolean) {
        stop()
        val sequencer = StepSequencer(SAMPLE_RATE, score, bpm).apply {
            clickOn = click
            notesOn = notes
        }
        val session = Session(sequencer).also { this.session = it }
        thread(name = "guitar-player", priority = Thread.MAX_PRIORITY) { play(session) }
    }

    override fun update(bpm: Int, click: Boolean, notes: Boolean) {
        session?.sequencer?.let {
            it.bpm = bpm
            it.clickOn = click
            it.notesOn = notes
        }
    }

    override fun stop() {
        session?.running = false
        session = null
        _step.value = null
    }

    private fun play(session: Session) {
        val track = createTrack()
        val chunk = FloatArray(CHUNK_FRAMES)
        val upcoming = ArrayDeque<Pair<Long, Int>>()
        try {
            track.play()
            while (session.running) {
                session.sequencer.render(chunk) { step, frame -> upcoming += frame to step }
                if (track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING) < 0) break
                // Sound is written ahead of time, so wait until a step is actually heard before showing it.
                val heard = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                while (upcoming.isNotEmpty() && upcoming.first().first <= heard) {
                    val (_, step) = upcoming.removeFirst()
                    if (session.running) _step.value = step
                }
            }
        } finally {
            track.pause()
            track.flush()
            track.release()
            if (this.session == null) _step.value = null
        }
    }

    private fun createTrack(): AudioTrack {
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val minimum = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
        )
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, CHUNK_FRAMES * 4 * Float.SIZE_BYTES))
            .build()
    }

    private companion object {
        const val SAMPLE_RATE = 44_100
        const val CHUNK_FRAMES = 512
    }
}
