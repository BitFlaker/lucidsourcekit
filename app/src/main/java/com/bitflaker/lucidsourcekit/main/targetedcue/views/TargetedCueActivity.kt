package com.bitflaker.lucidsourcekit.main.targetedcue.views

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.bitflaker.lucidsourcekit.databinding.ActivityTargetedCueBinding
import com.bitflaker.lucidsourcekit.main.targetedcue.sound.SoundEffect
import com.bitflaker.lucidsourcekit.utils.insetDefault

class TargetedCueActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTargetedCueBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityTargetedCueBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.insetDefault()

        binding.btnTargetedCueClose.setOnClickListener { finish() }

        // TODO: Replace placeholder sound effect test with actual add logic
        binding.btnAddTargetedCue.setOnClickListener {
            SoundEffect.random().play()
        }
    }
}