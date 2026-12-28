package com.bitflaker.lucidsourcekit.main.dreamjournal.views

import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.database.dreamjournal.entities.results.DreamJournalEntry
import com.bitflaker.lucidsourcekit.databinding.PanelRatingBinding
import com.bitflaker.lucidsourcekit.databinding.RatingsScoreStepBinding
import com.bitflaker.lucidsourcekit.databinding.RatingsSpecialDreamOptionBinding
import com.bitflaker.lucidsourcekit.databinding.RatingsTabBinding
import com.bitflaker.lucidsourcekit.main.dreamjournal.rating.DreamClarity
import com.bitflaker.lucidsourcekit.main.dreamjournal.rating.DreamMoods
import com.bitflaker.lucidsourcekit.main.dreamjournal.rating.DreamTypes
import com.bitflaker.lucidsourcekit.main.dreamjournal.rating.DreamTypes.Companion.resolveName
import com.bitflaker.lucidsourcekit.main.dreamjournal.rating.SleepQuality
import com.bitflaker.lucidsourcekit.utils.ColorPickerManager
import com.bitflaker.lucidsourcekit.utils.attrColorStateList
import com.bitflaker.lucidsourcekit.utils.dpToPx
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip

internal class RatingPanel(
    private val binding: PanelRatingBinding,
    private val entry: DreamJournalEntry,
) {
    private val categories = listOf(
        R.drawable.ic_baseline_sentiment_satisfied_24 to "Dream Mood",
        R.drawable.ic_baseline_star_24 to "Sleep Quality",
        R.drawable.ic_baseline_brightness_7_24 to "Dream Clarity",
        R.drawable.ic_baseline_airline_seat_individual_suite_24 to "Special Dream",
        R.drawable.ic_baseline_bookmark_added_24 to "Bookmark",
    )
    private val ratings = listOf(
        listOf(
            R.drawable.ic_baseline_sentiment_very_dissatisfied_24 to "Terrible",
            R.drawable.ic_baseline_sentiment_dissatisfied_24 to "Poor",
            R.drawable.ic_baseline_sentiment_neutral_24 to "Okay",
            R.drawable.ic_baseline_sentiment_satisfied_24 to "Great",
            R.drawable.ic_baseline_sentiment_very_satisfied_24 to "Outstanding",
        ),
        listOf(
            R.drawable.ic_baseline_star_border_24 to "Terrible",
            R.drawable.ic_baseline_star_half_24 to "Poor",
            R.drawable.ic_baseline_star_24 to "Great",
            R.drawable.ic_baseline_stars_24 to "Outstanding",
        ),
        listOf(
            R.drawable.ic_baseline_brightness_4_24 to "Very Cloudy",
            R.drawable.ic_baseline_brightness_5_24 to "Cloudy",
            R.drawable.ic_baseline_brightness_6_24 to "Clear",
            R.drawable.ic_baseline_brightness_7_24 to "Crystal Clear",
        )
    )
    private val specialDreams = listOf(
        R.drawable.rounded_sentiment_stressed_24 to DreamTypes.Nightmare,
        R.drawable.ic_baseline_accessibility_new_24 to DreamTypes.SleepParalysis,
        R.drawable.ic_round_loop_24 to DreamTypes.Recurring,
        R.drawable.rounded_cinematic_blur_24 to DreamTypes.FalseAwakening,
        R.drawable.rounded_award_star_24 to DreamTypes.Lucid
    )

    private val context = binding.root.context
    private val colorPickerManager = ColorPickerManager(context, binding.llSelections, entry.journalEntry.bookmarkColor)
    private val tabs: List<RatingsTabBinding>
    private var ratingScoreSteps = emptyList<ImageView>()
    private var selectedCategoryIndex = 0
    var onCategoryChanged: (() -> Unit)? = null
    var onClose: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null

    init {
        binding.btnCloseRatings.setOnClickListener { if (selectedCategoryIndex == 0) onClose?.invoke() else selectCategory(selectedCategoryIndex - 1) }
        binding.btnNextRating.setOnClickListener { if (selectedCategoryIndex == categories.lastIndex) onDone?.invoke() else selectCategory(selectedCategoryIndex + 1) }

        // Generate and attach special dreams
        specialDreams.forEach { specialDream ->
            RatingsSpecialDreamOptionBinding.inflate(LayoutInflater.from(context), binding.glSpecialDream, true).root.apply {
                setChipIconResource(specialDream.first)
                text = specialDream.second.resolveName()
                isChecked = entry.hasSpecialType(specialDream.second.id)
                setOnClickListener {
                    if ((it as Chip).isChecked) {
                        entry.addDreamType(specialDream.second.id)
                    } else {
                        entry.removeDreamType(specialDream.second.id)
                    }
                }
            }
        }

        // Generate and attach tabs
        tabs = categories.mapIndexed { index, category ->
            RatingsTabBinding.inflate(LayoutInflater.from(context), binding.llCategories, false).apply {
                imgIcon.setImageResource(category.first)
                txtLabel.text = category.second
                root.setOnClickListener { selectCategory(index) }
                root.updateLayoutParams<LinearLayout.LayoutParams> {
                    if (index > 0) marginStart = 6.dpToPx
                }
                binding.llCategories.addView(root)
            }
        }

        // Configure ratings SeekBar with label
        binding.txtRatingLabel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionRatingLabel() }
        binding.sbRatingScore.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionRatingLabel() }
        binding.sbRatingScore.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser && selectedCategoryIndex < ratings.size) {
                    when (selectedCategoryIndex) {
                        0 -> entry.journalEntry.moodId = DreamMoods.entries[progress].id
                        1 -> entry.journalEntry.qualityId = SleepQuality.entries[progress].id
                        2 -> entry.journalEntry.clarityId = DreamClarity.entries[progress].id
                    }
                    updateRatingLabel()
                }
            }
        })

        // Configure ratings bookmark color selection change
        colorPickerManager.onColorSelectionChanged = { color ->
            entry.journalEntry.bookmarkColor = if (color == -1) null else String.format("#%06X", (0xFFFFFF and color))
        }

        // Show first category by default
        selectCategory(0, false)
    }

    private fun selectCategory(index: Int, animate: Boolean = true) {
        // Animate selection change
        if (animate && index != selectedCategoryIndex) {
            val resize = ChangeBounds().setDuration(180)
            tabs.forEach { resize.addTarget(it.root) }
            TransitionManager.beginDelayedTransition(binding.llCategories, resize)
        }
        selectedCategoryIndex = index

        // Update style of every category tabs
        tabs.forEachIndexed { i, tab ->
            val selected = i == index
            tab.root.updateLayoutParams<LinearLayout.LayoutParams> {
                width = if (selected) 0 else height - 10.dpToPx     // 10dp is top+bottom inset
                weight = if (selected) 1f else 0f
            }
            tab.root.isSelected = selected
            tab.txtLabel.isVisible = selected
            tab.imgIcon.setImageTintList(context.attrColorStateList(if (selected) R.attr.colorOnPrimary else R.attr.secondaryTextColor))
        }

        // Update next button content
        binding.btnNextRating.text = if (index == categories.lastIndex) "Done" else "Next"
        binding.btnNextRating.iconGravity = if (index == categories.lastIndex) MaterialButton.ICON_GRAVITY_TEXT_START else MaterialButton.ICON_GRAVITY_TEXT_END
        binding.btnNextRating.setIconResource(if (index == categories.lastIndex) R.drawable.rounded_check_18 else R.drawable.rounded_chevron_right_24)

        // Show correct category content container
        binding.llRatingScore.isVisible = index < 3
        binding.cgSpecialDream.isVisible = index == 3
        binding.hsvSelectionScroller.isVisible = index == 4

        if (binding.llRatingScore.isVisible) {
            binding.llRatingScoreSteps.removeAllViews()
            ratingScoreSteps = ratings[index].map { level ->
                RatingsScoreStepBinding.inflate(LayoutInflater.from(context), binding.llRatingScoreSteps, true).imgIcon.apply {
                    setImageResource(level.first)
                }
            }
            binding.llRatingScoreSteps.getChildAt(0).addOnLayoutChangeListener { step, _, _, _, _, _, _, _, _ ->
                val inset = step.width / 2
                binding.sbRatingScore.setPadding(inset, 0, inset, 0)
                positionRatingLabel()
            }

            binding.sbRatingScore.max = ratings[index].lastIndex
            binding.sbRatingScore.progress = ratingsToIndex(index)

            updateRatingLabel()
        }

        onCategoryChanged?.invoke()
    }

    private fun ratingsToIndex(index: Int): Int = when (index) {
        0 -> DreamMoods.entries.indexOf(DreamMoods.getEnum(entry.journalEntry.moodId))
        1 -> SleepQuality.entries.indexOf(SleepQuality.getEnum(entry.journalEntry.qualityId))
        2 -> DreamClarity.entries.indexOf(DreamClarity.getEnum(entry.journalEntry.clarityId))
        else -> throw ArrayIndexOutOfBoundsException()
    }

    private fun updateRatingLabel() {
        ratingScoreSteps.forEachIndexed { i, icon -> icon.isSelected = i == ratingsToIndex(selectedCategoryIndex) }
        binding.txtRatingLabel.text = ratings[selectedCategoryIndex][ratingsToIndex(selectedCategoryIndex)].second
        positionRatingLabel()
    }

    private fun positionRatingLabel() {
        val available = binding.sbRatingScore.width - binding.sbRatingScore.paddingLeft - binding.sbRatingScore.paddingRight
        if (available <= 0 || binding.txtRatingLabel.width == 0) return

        val margin = 8f.dpToPx
        val progress = binding.sbRatingScore.progress.toFloat() / binding.sbRatingScore.max.coerceAtLeast(1)
        val center = binding.sbRatingScore.left + binding.sbRatingScore.paddingLeft + progress * available
        val maxX = (binding.sbRatingScore.width - binding.txtRatingLabel.width - margin).coerceAtLeast(margin)

        binding.txtRatingLabel.x = (center - binding.txtRatingLabel.width / 2f).coerceIn(margin, maxX)
    }
}