package com.bitflaker.lucidsourcekit.main.dreamjournal.views

import android.media.MediaPlayer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.BaseAdapter
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.database.dreamjournal.entities.AudioLocation
import com.bitflaker.lucidsourcekit.databinding.PanelAudioBinding
import com.bitflaker.lucidsourcekit.databinding.RecordingRowBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

internal class RecordingHistory(private val binding: PanelAudioBinding, recordings: List<AudioLocation>) : AdapterView.OnItemClickListener, AdapterView.OnItemLongClickListener {
    private data class Clip(val audioLocation: AudioLocation, val duration: Long, val id: Long)

    private val context = binding.root.context
    private var playingClip: Clip? = null
    private var mPlayer: MediaPlayer? = null
    private var clipCounter = 0L
    private val clips: MutableList<Clip> = recordings.map {
        Clip(it, it.recordingLength, clipCounter++)
    }.toMutableList()
    var recording = false
    var onRemoveRecording: ((AudioLocation) -> Unit)? = null

    private val rows = object : BaseAdapter() {
        override fun getItem(position: Int) = clips[clips.lastIndex - position]
        override fun getItemId(position: Int) = getItem(position).id
        override fun hasStableIds() = true
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = !recording
        override fun getCount() = clips.size

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView?.tag as? RecordingRowBinding ?: RecordingRowBinding.inflate(LayoutInflater.from(context), parent, false).also { it.root.tag = it }
            val clip = getItem(position)

            val seconds = clip.duration / 1000
            val isPlaying = clip == playingClip
            row.root.alpha = if (recording) .55f else 1f
            row.txtRecordingName.text = "Recording ${clip.id + 1}"
            row.txtRecordingDuration.text = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
            row.imgPlay.setImageResource(if (isPlaying) R.drawable.ic_baseline_stop_24 else R.drawable.ic_baseline_play_arrow_24)

            return row.root
        }
    }

    init {
        binding.historyList.adapter = rows
        binding.historyList.onItemClickListener = this
        binding.historyList.onItemLongClickListener = this
        updateRecordingCount()
    }

    fun add(audioLocation: AudioLocation, duration: Long) {
        clips.add(Clip(audioLocation, duration, clipCounter++))
        rows.notifyDataSetChanged()
        binding.historyList.setSelection(0)
        updateRecordingCount()
    }

    fun remove(audioLocation: AudioLocation) {
        clips.removeAt(clips.indexOfFirst {
            it.audioLocation == audioLocation
        })
        rows.notifyDataSetChanged()
        updateRecordingCount()
    }

    private fun updateRecordingCount() {
        binding.txtRecordingsCount.text = when(clips.size) {
            0 -> "No recordings"
            1 -> "1 recording"
            else -> "${clips.size} recordings"
        }
    }

    private fun togglePlayback(clip: Clip) {
        val wasPlaying = playingClip == clip
        stopPlayback()
        if (wasPlaying) return

        playingClip = clip
        mPlayer = MediaPlayer().apply {
            setOnPreparedListener { if (mPlayer === it) it.start() }
            setOnCompletionListener { if (mPlayer === it) stopPlayback() }
            setDataSource(clip.audioLocation.file.absolutePath)
            prepareAsync()
        }

        rows.notifyDataSetChanged()
    }

    private fun stopPlayback() {
        mPlayer?.release()
        mPlayer = null
        playingClip = null
        rows.notifyDataSetChanged()
    }

    fun release() {
        stopPlayback()
    }

    override fun onItemClick(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        if (!recording) togglePlayback(rows.getItem(position))
    }

    override fun onItemLongClick(parent: AdapterView<*>?, view: View?, position: Int, id: Long): Boolean {
        MaterialAlertDialogBuilder(context, R.style.Theme_LucidSourceKit_ThemedDialog)
            .setTitle(context.resources.getString(R.string.recording_delete_header))
            .setMessage(context.resources.getString(R.string.recording_delete_message))
            .setPositiveButton(context.resources.getString(R.string.yes)) { _, _ ->
                val clip = rows.getItem(position)
                if (playingClip == clip) {
                    stopPlayback()
                }
                remove(clip.audioLocation)
                onRemoveRecording?.invoke(clip.audioLocation)
            }
            .setNegativeButton(context.resources.getString(R.string.no), null)
            .show()
        return true
    }
}
