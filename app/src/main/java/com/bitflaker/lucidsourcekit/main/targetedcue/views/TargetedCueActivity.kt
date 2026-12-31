package com.bitflaker.lucidsourcekit.main.targetedcue.views

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.databinding.ActivityJournalEditorBinding
import com.bitflaker.lucidsourcekit.databinding.ActivityTargetedCueBinding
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
    }
}