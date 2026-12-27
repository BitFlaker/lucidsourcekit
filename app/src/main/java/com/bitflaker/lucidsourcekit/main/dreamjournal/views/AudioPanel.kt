package com.bitflaker.lucidsourcekit.main.dreamjournal.views

import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.database.dreamjournal.entities.AudioLocation
import com.bitflaker.lucidsourcekit.databinding.PanelAudioBinding
import com.bitflaker.lucidsourcekit.utils.resolveDrawable
import com.bitflaker.lucidsourcekit.views.WaveformView
import java.util.Calendar
import java.util.Locale
import java.util.UUID

internal class AudioPanel(private val binding: PanelAudioBinding, recordings: List<AudioLocation>) {
    private val context = binding.root.context
    private val history = RecordingHistory(binding, recordings)
    private var mRecorder: MediaRecorder? = null
    private var currentRecording: AudioLocation? = null
    private var segmentTimestamp = 0L
    private var elapsed = 0L
    private var paused = false
    var onRecordingsChanged: ((AudioLocation, Boolean) -> Unit)? = null
    var onRequestStart: (() -> Unit)? = null

    private val sample = object : Runnable {
        override fun run() {
            if (paused) return
            mRecorder?.let {
                binding.wfWaveform.sample(it.maxAmplitude)
                binding.root.postDelayed(this, WaveformView.SAMPLE_INTERVAL_MS)
                showTime(getCurrentDuration())
            }
        }
    }

    init {
        binding.btnStopRecording.setOnClickListener { finishRecording() }
        binding.btnStartRecording.setOnClickListener {
            if (mRecorder == null) onRequestStart?.invoke() else togglePause()
        }
        history.onRemoveRecording = {
            onRecordingsChanged?.invoke(it, false)
        }
    }

    fun start() {
        if (mRecorder != null) return
        (context as FragmentActivity).window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val audioPath = context.filesDir.absolutePath + "/Recordings/recording_" + UUID.randomUUID() + ".aac"
        currentRecording = AudioLocation(audioPath, Calendar.getInstance().timeInMillis)
        mRecorder = newMediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128000)
            setAudioSamplingRate(44100)
            setOutputFile(audioPath)
            prepare()
            start()
        }

        segmentTimestamp = SystemClock.elapsedRealtime()
        elapsed = 0L
        paused = false

        binding.wfWaveform.clear()
        sample.run()
        updateState()
    }

    private fun togglePause() {
        if (paused) {
            try { mRecorder?.resume() } catch (_: Exception) { }
            segmentTimestamp = SystemClock.elapsedRealtime()
        } else {
            try { mRecorder?.pause() } catch (_: Exception) { }
            elapsed += SystemClock.elapsedRealtime() - segmentTimestamp
            binding.root.removeCallbacks(sample)
            showTime(elapsed)
        }
        paused = !paused
        sample.run()
        updateState()
    }

    private fun finishRecording() {
        mRecorder?.let {
            binding.root.removeCallbacks(sample)
            try { it.stop() } catch (_: Exception) { }
            it.release()
        }

        currentRecording?.let {
            history.add(it, getCurrentDuration())
        }

        currentRecording?.let {
            onRecordingsChanged?.invoke(it, true)
        }
        currentRecording = null
        mRecorder = null
        paused = false
        updateState()
        (context as FragmentActivity).window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun newMediaRecorder() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
    }

    private fun getCurrentDuration() = if (paused) {
        elapsed
    } else {
        elapsed + SystemClock.elapsedRealtime() - segmentTimestamp
    }

    fun release() {
        finishRecording()
        history.release()
    }

    private fun updateState() {
        val isRecordingRunning = mRecorder != null
        history.recording = isRecordingRunning
        binding.wfWaveform.isVisible = isRecordingRunning
        binding.btnStopRecording.isVisible = isRecordingRunning
        binding.txtRecordingElapsed.isVisible = isRecordingRunning
        binding.txtRecordingsCount.isVisible = !isRecordingRunning
        binding.btnCloseAudio.isVisible = !isRecordingRunning
        binding.btnStartRecording.icon = context.resolveDrawable(when {
            !isRecordingRunning -> R.drawable.ic_baseline_mic_24
            paused -> R.drawable.ic_baseline_play_arrow_24
            else -> R.drawable.ic_baseline_pause_24
        })
    }

    private fun showTime(ms: Long) {
        val seconds = ms / 1000
        val time = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
        if (binding.txtRecordingElapsed.text.toString() != time) binding.txtRecordingElapsed.text = time
    }
}
