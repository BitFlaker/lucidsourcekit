package com.bitflaker.lucidsourcekit.main.dreamjournal.views

import android.Manifest.permission
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.database.MainDatabase
import com.bitflaker.lucidsourcekit.database.dreamjournal.entities.JournalEntryHasTag
import com.bitflaker.lucidsourcekit.database.dreamjournal.entities.JournalEntryTag
import com.bitflaker.lucidsourcekit.database.dreamjournal.entities.results.DreamJournalEntry
import com.bitflaker.lucidsourcekit.databinding.ActivityJournalEditorBinding
import com.bitflaker.lucidsourcekit.databinding.SheetJournalTimestampBinding
import com.bitflaker.lucidsourcekit.utils.Tools
import com.bitflaker.lucidsourcekit.utils.attrColor
import com.bitflaker.lucidsourcekit.utils.attrColorStateList
import com.bitflaker.lucidsourcekit.utils.dpToPx
import com.bitflaker.lucidsourcekit.utils.insetDefault
import com.bitflaker.lucidsourcekit.utils.isPermissionGranted
import com.bitflaker.lucidsourcekit.utils.onBackPressed
import com.bitflaker.lucidsourcekit.utils.singleLine
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.sequences.forEach

class DreamJournalEditorView : AppCompatActivity() {
    private lateinit var binding: ActivityJournalEditorBinding
    private lateinit var db: MainDatabase
    private lateinit var entry: DreamJournalEntry
    private lateinit var allAvailableTags: List<String>
    private lateinit var sheetShape: MaterialShapeDrawable
    private lateinit var lastEditField: EditText
    private lateinit var rating: RatingPanel
    private lateinit var audio: AudioPanel
    private lateinit var entryType: DreamJournalEntry.EntryType
    private val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
    private val timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT)
    private val dateTimeFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    private var animator: ValueAnimator? = null
    private var revealed = false
    private var downY = 0f
    private var downTranslation = 0f
    private var isDragging = false
    private var panelRevealHeight = 0f
    private var panel: View? = null
    private var tracker: VelocityTracker? = null
    private var isPanelRevealed: Boolean? = null
    private var scrollOffset = 0
    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val flingThreshold by lazy { ViewConfiguration.get(this).scaledMinimumFlingVelocity * 2f }
    private val cornerRadius by lazy { 24 * resources.displayMetrics.density }
    private var journalEntryId = 0
    private var isSaved = false
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = setRevealed(false)
    }
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (panel == binding.pnlAudio.root) {
            if (allowed) audio.start()
            else Toast.makeText(this, "Microphone access is required", Toast.LENGTH_SHORT).show()
        }
    }
    private val layoutListener = View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
        val newHeight = bottom - top
        val oldHeight = oldBottom - oldTop
        if (newHeight != oldHeight && newHeight > 0) {
            isPanelRevealed?.let {
                setRevealed(it)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = MainDatabase.getInstance(this)
        binding = ActivityJournalEditorBinding.inflate(layoutInflater)
        enableEdgeToEdge()
        setContentView(binding.root)
        binding.root.insetDefault()

        binding.clDjFormDream.visibility = View.GONE
        binding.txtDjDescriptionDream.visibility = View.VISIBLE
        lastEditField = binding.txtDjTitleDream
        binding.txtDjTitleDream.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus) lastEditField = binding.txtDjTitleDream }
        binding.txtDjDescriptionDream.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus) lastEditField = binding.txtDjDescriptionDream }
        binding.btnDjDate.text = dateTimeFormat.format(Calendar.getInstance().timeInMillis)
        binding.btnDjCloseEditor.setOnClickListener { promptDiscardChanges() }
        binding.preview.setOnClickListener { setRevealed(false) }

        // Parse journal entry type from extras
        entryType = DreamJournalEntry.EntryType.PLAIN_TEXT
        val journalTypeId = intent.getIntExtra("DREAM_JOURNAL_TYPE", DreamJournalEntry.EntryType.PLAIN_TEXT.ordinal)
        if (journalTypeId >= 0 && journalTypeId < DreamJournalEntry.EntryType.entries.size) {
            entryType = DreamJournalEntry.EntryType.entries[journalTypeId]
        }
        if (entryType == DreamJournalEntry.EntryType.FORMS_TEXT) {
            binding.clDjFormDream.visibility = View.VISIBLE
            binding.txtDjDescriptionDream.visibility = View.GONE
            generateFormContent()
        }

        // Parse journal entry id from extras
        journalEntryId = intent.getIntExtra("JOURNAL_ENTRY_ID", -1)
        lifecycleScope.launch(Dispatchers.IO) {
            entry = if (journalEntryId == -1) {
                DreamJournalEntry.createDefault()
            } else {
                db.journalEntryDao.getEntryDataById(journalEntryId)
            }
            allAvailableTags = db.journalEntryTagDao.getAllTagTexts()

            runOnUiThread {
                configureTagEditor()
                configurePanelAdapters()
                configureContentFields()
            }
        }

        // Configure floating buttons with sheet actions
        binding.pnlTags.btnCloseTags.setOnClickListener { setRevealed(false) }
        binding.btnDjAddTag.setOnClickListener {
            requirePortrait {
                panel?.visibility = View.GONE
                panel = binding.pnlTags.root
                panel?.addOnLayoutChangeListener(layoutListener)
                panel?.visibility = View.VISIBLE
                isPanelRevealed = null
                binding.root.postDelayed({ panel?.removeOnLayoutChangeListener(layoutListener) }, 1000)
                panel?.doOnNextLayout {
                    setRevealed(true)
                    binding.hsvTagsScroller.scrollX = 0
                    binding.pnlTags.txtTagValue.requestFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(binding.pnlTags.txtTagValue, 0)
                }
            }
        }
        binding.pnlAudio.btnCloseAudio.setOnClickListener { setRevealed(false) }
        binding.btnDjAddRecording.setOnClickListener {
            requirePortrait(true) {
                panel?.visibility = View.GONE
                panel = binding.pnlAudio.root
                panel?.addOnLayoutChangeListener(layoutListener)
                panel?.visibility = View.VISIBLE
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(binding.root.windowToken, 0)
                lastEditField.clearFocus()
                isPanelRevealed = null
                binding.root.postDelayed({ panel?.removeOnLayoutChangeListener(layoutListener) }, 1000)
                panel?.doOnNextLayout {
                    setRevealed(true)
                }
            }
        }
        binding.btnDjContinueToRatings.setOnClickListener {
            requirePortrait {
                panel?.visibility = View.GONE
                panel = binding.pnlRatings.root
                panel?.addOnLayoutChangeListener(layoutListener)
                panel?.visibility = View.VISIBLE
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(binding.root.windowToken, 0)
                lastEditField.clearFocus()
                isPanelRevealed = null
                binding.root.postDelayed({ panel?.removeOnLayoutChangeListener(layoutListener) }, 1000)
                panel?.doOnNextLayout {
                    setRevealed(true)
                }
            }
        }
        binding.btnDjDate.setOnClickListener {
            showTimestampEditor()
        }

        // Configure card background
        sheetShape = MaterialShapeDrawable(ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, 0f)
            .build()).apply {
            fillColor = ColorStateList.valueOf(attrColor(R.attr.colorSurface))
        }
        binding.rlContent.apply {
            background = sheetShape
            clipToOutline = true
        }
        setUpDrag()

        // Set handler back pressed handlers
        onBackPressedDispatcher.addCallback(this, backCallback)
        onBackPressed {
            promptDiscardChanges()
        }
    }

    private fun configureContentFields() {
        // Set title value and add listener to update object value TODO: See note in `generateEditText()`
        binding.txtDjTitleDream.singleLine()
        binding.txtDjTitleDream.setText(entry.journalEntry.title)
        binding.txtDjTitleDream.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) { }
            override fun afterTextChanged(s: Editable) { }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                entry.journalEntry.title = s.toString()
            }
        })

        // Set description value and add listener to update object value TODO: See note in `generateEditText()`
        binding.txtDjDescriptionDream.setText(entry.journalEntry.description)
        binding.txtDjDescriptionDream.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) { }
            override fun afterTextChanged(s: Editable) { }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                entry.journalEntry.description = s.toString()
            }
        })

        // If the title is empty, focus the title on the next frame TODO: Probably should be adjustable to allow for description focus or none in preferences
        if (TextUtils.isEmpty(entry.journalEntry.title)) {
            Handler(Looper.getMainLooper()).postDelayed({
                binding.txtDjTitleDream.requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(binding.txtDjTitleDream, 0)
            }, 100)
        }
    }

    private fun configurePanelAdapters() {
        rating = RatingPanel(binding.pnlRatings, entry)
        rating.onCategoryChanged = ::resizeSheet
        rating.onClose = { setRevealed(false) }
        rating.onDone = {
            val hasMissingTitle = TextUtils.isEmpty(entry.journalEntry.title)
            val hasMissingContent = (TextUtils.isEmpty(entry.journalEntry.description) && entry.audioLocations.isEmpty())
            if (hasMissingTitle || hasMissingContent) {
                MaterialAlertDialogBuilder(this, R.style.Theme_LucidSourceKit_ThemedDialog)
                    .setTitle("Missing fields")
                    .setMessage("You have to provide a title and a description or audio recording for your dream journal entry!")
                    .setPositiveButton(resources.getString(R.string.ok), null)
                    .show()
            } else {
                lifecycleScope.launch(Dispatchers.IO) {
                    storeEntry()
                }
            }
        }

        audio = AudioPanel(binding.pnlAudio, entry.audioLocations)
        audio.onRequestStart = ::ensureRecordingPermission
        audio.onRecordingsChanged = { audioLocation, added ->
            if (added) {
                entry.addAudioLocation(audioLocation)
            } else {
                entry.deleteAudioLocation(audioLocation.audioPath)
            }
            resizeSheet()
        }
    }

    // TODO: Add alternative layout for better support on tablets, etc. (e.g. landscape split view with content on left and ratings on right)
    private fun requirePortrait(noDelay: Boolean = false, action: (() -> Unit)) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (noDelay || resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            action()
        } else {
            window.decorView.doOnNextLayout {
                action()
            }
        }
    }

    private fun resetRotation() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    private fun ensureRecordingPermission() {
        if (isPermissionGranted(permission.RECORD_AUDIO)) {
            audio.start()
        } else {
            micPermission.launch(permission.RECORD_AUDIO)
        }
    }

    private fun showTimestampEditor() {
        val bsd = BottomSheetDialog(this, R.style.BottomSheetDialogStyle)
        val sBinding = SheetJournalTimestampBinding.inflate(layoutInflater)
        bsd.setContentView(sBinding.root)

        // Default to current date time
        val date = Tools.calendarFromMillis(entry.journalEntry.timeStamp).time

        // Configure date part button
        sBinding.btnDjChangeDate.text = dateFormat.format(date)
        sBinding.btnDjChangeDate.setOnClickListener {
            val date = Tools.calendarFromMillis(entry.journalEntry.timeStamp)
            DatePickerDialog(this, { _, year, monthOfYear, dayOfMonth -> date.set(Calendar.YEAR, year)
                date.set(Calendar.MONTH, monthOfYear)
                date.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                entry.journalEntry.timeStamp = date.getTimeInMillis()
                sBinding.btnDjChangeDate.text = dateFormat.format(date.getTime())
                binding.btnDjDate.text = dateTimeFormat.format(date.getTime())
            },
                date.get(Calendar.YEAR),
                date.get(Calendar.MONTH),
                date.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        // Configure time part button
        sBinding.btnDjChangeTime.text = timeFormat.format(date)
        sBinding.btnDjChangeTime.setOnClickListener {
            val time = Tools.calendarFromMillis(entry.journalEntry.timeStamp)
            TimePickerDialog(this, { _, hourFrom, minuteFrom ->
                time.set(Calendar.HOUR_OF_DAY, hourFrom)
                time.set(Calendar.MINUTE, minuteFrom)
                entry.journalEntry.timeStamp = time.getTimeInMillis()
                sBinding.btnDjChangeTime.text = timeFormat.format(time.getTime())
                binding.btnDjDate.text = dateTimeFormat.format(time.getTime())
            },
                time.get(Calendar.HOUR_OF_DAY),
                time.get(Calendar.MINUTE),
                true
            ).show()
        }

        bsd.show()
    }

    private fun generateFormContent() {
        // TODO: make this text editable for users e.g. in preferences
        val formsTemplate = "I was in <<EDIT>> and I saw <<EDIT>>. The daytime was <<EDIT>>. Characters in my dream were <<EDIT>>. I was <<EDIT>>. The characters in my dream behaved <<EDIT>>."
            .split("<<EDIT>>")
            .filter { it.isNotEmpty() && it.isNotBlank() }
            .toTypedArray()

        for (i in formsTemplate.indices) {
            val part = formsTemplate[i]

            // Split the current part when it starts with the end of a sentence (e.g. `? Something ...`
            // would become [`?`, `Something ...`] in order to try and keep the line ending symbol close
            // to the end of the edit text field)
            var sentences = arrayOf(part)
            if (startsWithSentenceEnd(part)) {
                sentences = separateAtSentenceEnd(part)
            }

            // Generate TextViews for all sentence parts
            for (sentence in sentences) {
                binding.clDjFormDream.addView(generateTextView(sentence))
            }

            // Always append an additional EditText to the end for additional notes
            if (i < formsTemplate.size - 1) {
                binding.clDjFormDream.addView(generateEditText())
            }
        }

        binding.flTagFlow.referencedIds = binding.clDjFormDream.children.map { it.id }.toList().toIntArray()
        binding.flTagFlow.requestLayout()
        binding.flTagFlow.invalidate()
    }

    private fun generateEditText(): EditText {
        val dpm5 = (-5).dpToPx
        val editText = EditText(this).apply {
            id = View.generateViewId()
            setLayoutParams(LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                setMargins(0, dpm5, 0, dpm5)
            })
            setMinWidth(70.dpToPx)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }

        editText.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus) lastEditField = editText }

        // This will lead to a lot of events while typing the description
        // (after every character written), but it works very smoothly even for long
        // texts and therefore this implementation seems to be fine for now
        // TODO: Is it really necessary to load the description value after every text change?
        //       Wouldn't an approach of only loading whenever the preview has to be updated
        //       be better in any scenario?
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) { }
            override fun afterTextChanged(s: Editable) { }
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                entry.journalEntry.description = getFormResult()
            }
        })

        return editText
    }

    private fun generateTextView(sentence: String?): TextView = TextView(this).apply {
        id = View.generateViewId()
        setLayoutParams(LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        text = sentence
    }

    private fun separateAtSentenceEnd(sentence: String): Array<String> {
        val splitPos = getFirstSentenceEnd(sentence)

        // In case the line ending character is somewhere within the sentence part,
        // split at the first occurrence and return the parts
        if (splitPos < sentence.length) {
            return arrayOf(
                sentence.take(splitPos + 1),
                sentence.substring(splitPos + 1)
            )
        }

        return arrayOf(sentence)
    }

    private fun getFirstSentenceEnd(sentence: String): Int {
        for (i in sentence.indices) {
            if (!isSentenceEndSymbol(sentence[i])) {
                return i
            }
        }
        return sentence.length
    }

    private fun startsWithSentenceEnd(sentence: String): Boolean = sentence.isNotEmpty() && isSentenceEndSymbol(sentence[0])

    private fun isSentenceEndSymbol(c: Char): Boolean = charArrayOf('.', '!', '?').contains(c)

    fun getFormResult(): String {
        val sb = StringBuilder()
        binding.clDjFormDream.children
            .filter { it is TextView }
            .forEach { sb.append((it as TextView).text) }
        return sb.toString()
    }

    private fun configureTagEditor() {
        // Show all currently assigned tags
        for (tag in entry.stringTags) {
            insertTagChip(tag)
        }

        // Set the autosuggest values to the available tags
        binding.pnlTags.txtTagValue.singleLine()
        binding.pnlTags.txtTagValue.setAdapter(
            ArrayAdapter(
                this,
                android.R.layout.simple_list_item_1,
                allAvailableTags
            )
        )

        // Set handler to assign entered new tag to entry
        binding.pnlTags.txtTagValue.onItemClickListener = AdapterView.OnItemClickListener { _, _, _, _ ->
            tryAddTag(binding.pnlTags.txtTagValue.text.toString())
        }

        // Set handler to assign selected existing tag to entry
        binding.pnlTags.txtTagValue.setOnEditorActionListener { _, i, _ ->
            val enteredTag = binding.pnlTags.txtTagValue.getText().toString()
            if (i == EditorInfo.IME_ACTION_DONE && enteredTag.isNotEmpty()) {
                tryAddTag(enteredTag)
            }
            true
        }

        // Set handler to assign new tag
        binding.pnlTags.btnAddTag.setOnClickListener {
            val enteredTag = binding.pnlTags.txtTagValue.getText().toString()
            if (enteredTag.isNotEmpty()) {
                tryAddTag(enteredTag)
            }
        }
    }

    private fun removeTag(tag: String) {
        entry.journalEntryTags.removeIf {
            it.description.equals(tag, ignoreCase = true)
        }
    }

    private fun tryAddTag(enteredTag: String) {
        val isUnassignedTag = entry.journalEntryTags.none {
            it.description.equals(enteredTag, ignoreCase = true)
        }

        if (isUnassignedTag) {
            entry.journalEntryTags.add(JournalEntryTag(enteredTag))
            insertTagChip(enteredTag)
            binding.pnlTags.txtTagValue.setText("")
        }

        binding.hsvTagsScroller.post {
            binding.hsvTagsScroller.smoothScrollTo(binding.llTags.width, 0)
        }
    }

    private fun insertTagChip(chipText: String) {
        val tagChip = Chip(this).apply {
            id = View.generateViewId()
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                leftMargin = 3.dpToPx
                rightMargin = 3.dpToPx
            }
            text = chipText
            chipStrokeWidth = 0f
            isCheckedIconVisible = false
            isCloseIconVisible = true
            chipBackgroundColor = context.attrColorStateList(R.attr.colorSurfaceContainerHigh)
            closeIconTint = ColorStateList.valueOf(resources.getColor(R.color.white, context.theme))
            setTextColor(context.attrColorStateList(R.attr.primaryTextColor))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        // Add remove handler to remove tag from view and journal object
        tagChip.setOnCloseIconClickListener {
            removeTag(chipText)
            binding.llTags.removeView(tagChip)
        }
        binding.llTags.addView(tagChip)
    }

    private fun setRevealed(reveal: Boolean) {
        val panelHeight = panel?.height?.toFloat() ?: 0f
        if (panelHeight == 0f) return

        isPanelRevealed = reveal
        if (!reveal) {
            resetRotation()
            panel?.removeOnLayoutChangeListener(layoutListener)

            if (panel == binding.pnlAudio.root) {
                audio.release()
            }
        }
        else {
            scrollOffset = binding.scrlEditorScroll.scrollY
        }

        revealed = reveal
        backCallback.isEnabled = reveal
        binding.preview.isVisible = reveal
        binding.scrlEditorScroll.fling(0)

        val start = -panelRevealHeight
        val target = if (reveal) -panelHeight else 0f

        animator?.cancel()
        animator = ValueAnimator.ofFloat(start, target).apply {
            duration = (300L * abs(target - start) / panelHeight).toLong().coerceIn(120L, 300L)
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { a -> applyOffset(a.animatedValue as Float, panelHeight) }
            start()

            doOnEnd {
                if (!reveal) {
                    val layout = binding.rlContent.layoutParams as LinearLayout.LayoutParams
                    layout.height = LinearLayout.LayoutParams.MATCH_PARENT
                    binding.rlContent.layoutParams = layout

                    // Focus last edit text of content editor
                    lastEditField.requestFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(lastEditField, 0)
                } else if (panel == binding.pnlTags.root) {
                    binding.hsvTagsScroller.post {
                        binding.hsvTagsScroller.smoothScrollTo(binding.llTags.width, 0)
                    }
                }
            }
        }
    }

    private fun resizeSheet() {
        panel?.doOnNextLayout {
            val panelHeight = panel?.height?.toFloat() ?: 0f
            if (panelHeight == 0f) return@doOnNextLayout
            applyOffset(-panelHeight, panelHeight)
        }
    }

    private fun applyOffset(ty: Float, panelHeight: Float) {
        panelRevealHeight = -ty
        val totalProgress = panelRevealHeight / panelHeight
        val progress = totalProgress.coerceIn(0.05f, 1f)
        val transitionProgress = panelRevealHeight / 16f.dpToPx
        val inset = (16f.dpToPx * progress).roundToInt()

        val tint = ColorStateList.valueOf(lerpColor(
            attrColor(R.attr.colorSurface),
            attrColor(R.attr.colorSurfaceContainer),
            progress
        ))

        binding.btnDjAddRecording.alpha = 1f - transitionProgress
        binding.btnDjAddTag.alpha = 1f - transitionProgress
        binding.btnDjContinueToRatings.alpha = 1f - transitionProgress
        binding.hdlDragHandle.isVisible = transitionProgress > 0.01
        binding.hdlDragHandle.alpha = transitionProgress
        panel?.alpha = progress

        binding.scrlEditorScroll.scrollY = if (progress > 0.06) 0 else scrollOffset
        binding.clTagsContainer.visibility = if (panel == binding.pnlTags.root) View.VISIBLE else View.GONE

        binding.vwFadeTop.backgroundTintList = tint
        binding.vwFadeStart.backgroundTintList = tint
        binding.vwFadeEnd.backgroundTintList = tint
        binding.hsvTagsScroller.backgroundTintList = tint
        binding.llFooterOverlay.alpha = progress

        binding.btnDjAddRecording.isVisible = binding.btnDjAddRecording.alpha > 0.06f
        binding.btnDjAddTag.isVisible = binding.btnDjAddTag.alpha > 0.06f
        binding.btnDjContinueToRatings.isVisible = binding.btnDjContinueToRatings.alpha > 0.06f
        binding.llFooterOverlay.isVisible = binding.llFooterOverlay.alpha > 0.06f
        panel?.isVisible = (panel?.alpha ?: 0f) > 0.06f

        sheetShape.setCornerSize(cornerRadius * progress)
        sheetShape.fillColor = tint
        binding.hdlDragHandle.backgroundTintList = tint

        binding.rlContent.setPadding((8f.dpToPx * progress).roundToInt())
        val layout = binding.rlContent.layoutParams as LinearLayout.LayoutParams
        layout.setMargins(inset, inset, inset, panelRevealHeight.roundToInt())
        binding.rlContent.layoutParams = layout

        binding.rlContent.invalidateOutline()
    }

    fun lerpColor(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        fun mix(shift: Int) = ((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * f).roundToInt()
        return (mix(24) shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpDrag() {
        binding.hdlDragHandle.setOnTouchListener { v, event ->
            val h = panel?.height?.toFloat() ?: 0f
            if (h == 0f) return@setOnTouchListener false
            val copy = MotionEvent.obtain(event)
            copy.offsetLocation(event.rawX - event.x, event.rawY - event.y)
            tracker?.addMovement(copy)
            copy.recycle()

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animator?.cancel()
                    downY = event.rawY
                    downTranslation = panelRevealHeight
                    isDragging = false
                    tracker = VelocityTracker.obtain().apply {
                        val copy = MotionEvent.obtain(event)
                        copy.offsetLocation(event.rawX - event.x, event.rawY - event.y)
                        addMovement(copy)
                        copy.recycle()
                    }
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - downY
                    if (!isDragging && abs(dy) > touchSlop) isDragging = true
                    if (isDragging) applyOffset((-downTranslation + dy).coerceIn(-h, 0f), h)
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null

                    val reveal = if (abs(vy) > flingThreshold) vy < 0 else panelRevealHeight > h / 2f
                    setRevealed(reveal)
                    isDragging = false
                    true
                }

                else -> false
            }
        }
    }

    private fun promptDiscardChanges() {
        MaterialAlertDialogBuilder(this, R.style.Theme_LucidSourceKit_ThemedDialog)
            .setTitle("Discard changes")
            .setMessage("Do you really want to discard all changes")
            .setPositiveButton(getResources().getString(R.string.yes)) { _, _ -> finish() }
            .setNegativeButton(getResources().getString(R.string.no), null)
            .show()
    }

    private suspend fun storeEntry() {
        // For simplicity remove all previously created references if they are present
        val id = entry.journalEntry.entryId
        if (id != -1) {
            db.journalEntryHasTagDao.deleteAll(id)
            db.journalEntryIsTypeDao.deleteAll(id)
            db.audioLocationDao.deleteAll(id)
        }

        // Insert or replace current journal entry
        val entryId = db.journalEntryDao.insert(entry.journalEntry).toInt()
        db.journalEntryIsTypeDao.insertAll(entry.getDreamTypeEntries(entryId))

        // Create new tags and assign them to the entry
        db.journalEntryTagDao.insertAll(entry.journalEntryTags)
        db.journalEntryHasTagDao.insertAll(db.journalEntryTagDao.getByDescription(entry.journalEntryTags.map {
            it.description
        }).map {
            JournalEntryHasTag(entryId, it.tagId)
        })

        // Insert all added audio locations
        db.audioLocationDao.insertAll(entry.getAudioLocations(entryId))

        // Delete removed audio recordings after successfully saving everything else
        entry.deleteAllRemovedAudioLocations()

        // Finish the editor activity
        isSaved = true
        runOnUiThread {
            setResult(RESULT_OK, Intent().apply {
                putExtra("entryId", entryId)
            })
            finish()
        }
    }

    override fun onStop() {
        audio.release()
        panel?.removeOnLayoutChangeListener(layoutListener)

        // In case the entry creation was aborted and this was a new journal entry,
        // delete all created audio recordings to prevent dangling audio recordings
        if (!isSaved && journalEntryId == -1) {
            entry.audioLocations.forEach {
                File(it.audioPath).delete()
            }
        }
        // TODO: Also delete recordings from `Edit` mode when editing was aborted

        super.onStop()
    }
}