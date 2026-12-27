package com.bitflaker.lucidsourcekit.main.questionnaire.views

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.database.MainDatabase
import com.bitflaker.lucidsourcekit.database.questionnaire.entities.CompletedQuestionnaire
import com.bitflaker.lucidsourcekit.database.questionnaire.entities.Question
import com.bitflaker.lucidsourcekit.database.questionnaire.entities.QuestionOptions
import com.bitflaker.lucidsourcekit.database.questionnaire.entities.Questionnaire
import com.bitflaker.lucidsourcekit.databinding.ActivityQuestionnaireEditorBinding
import com.bitflaker.lucidsourcekit.databinding.SheetColorPickerBinding
import com.bitflaker.lucidsourcekit.databinding.SheetQuestionEditorBinding
import com.bitflaker.lucidsourcekit.main.questionnaire.QuestionnaireControlType
import com.bitflaker.lucidsourcekit.utils.ColorPickerManager
import com.bitflaker.lucidsourcekit.utils.attrColor
import com.bitflaker.lucidsourcekit.utils.attrColorStateList
import com.bitflaker.lucidsourcekit.utils.dpToPx
import com.bitflaker.lucidsourcekit.utils.singleLine
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// TODO: Prompt to discard changes on phone back navigation press
// TODO: Make suspend and replace blocking actions for all questionnaire related db interactions

class QuestionnaireEditorActivity : AppCompatActivity() {
    private lateinit var binding: ActivityQuestionnaireEditorBinding
    private lateinit var db: MainDatabase
    private lateinit var adapter: RecyclerViewQuestions
    private lateinit var questionnaire: Questionnaire
    private lateinit var completedQuestionnaire: CompletedQuestionnaire
    private lateinit var colorPickerManager: ColorPickerManager
    private var completedQuestionnaireId: Int = -1
    private var questionnaireId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuestionnaireEditorBinding.inflate(layoutInflater)
        enableEdgeToEdge()
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        db = MainDatabase.getInstance(this)
        binding.txtQuestionnaireName.singleLine()

        // Try to get the questionnaire id from the intent extras, otherwise create empty questionnaire, then query all questions
        questionnaireId = intent.getIntExtra("QUESTIONNAIRE_ID", -1)
        completedQuestionnaireId = intent.getIntExtra("COMPLETED_QUESTIONNAIRE_ID", -1)

        val context = this
        lifecycleScope.launch {
            val isViewer = completedQuestionnaireId != -1
            val allQuestions = withContext(Dispatchers.IO) {
                if (isViewer) {
                    completedQuestionnaire = db.completedQuestionnaireDao.getById(completedQuestionnaireId)
                    questionnaireId = completedQuestionnaire.questionnaireId
                }
                questionnaire = if (questionnaireId == -1) Questionnaire() else db.questionnaireDao.getById(questionnaireId)
                if (completedQuestionnaireId == -1) { getEditorQuestions() } else { getViewerQuestions() }
            }

            // Set general data
            binding.txtTitle.text = questionnaire.title
            binding.txtQuestionnaireName.setText(questionnaire.title)
            binding.txtQuestionnaireDescription.setText(questionnaire.description)

            // Configure recyclerview containing all questions for the current questionnaire
            adapter = RecyclerViewQuestions(context, allQuestions, isViewer)
            binding.rcvQuestions.layoutManager = LinearLayoutManager(context)
            binding.rcvQuestions.adapter = adapter

            // Configure for editor or viewer state
            if (isViewer) {
                binding.txtTitle.visibility = View.VISIBLE
                val color = questionnaire.colorCode
                if (color != null) {
                    binding.imgSeparator.imageTintList = ColorStateList.valueOf(color.toColorInt())
                    binding.vwColorDivider.visibility = View.VISIBLE
                }
                binding.btnAddQuestion.visibility = View.GONE
                binding.btnSaveQuestionnaire.visibility = View.GONE
                binding.llColorSelect.visibility = View.GONE
                binding.btnDeleteQuestionnaire.visibility = View.GONE
                binding.txtQuestionnaireName.visibility = View.GONE
                binding.txtQuestionnaireDescription.isEnabled = false
                binding.btnClose.setOnClickListener { finish() }
            }
            else {
                setupEditor()
            }
        }
    }

    private suspend fun getViewerQuestions(): MutableList<Question> {
        return db.questionnaireAnswerDao.getAll(completedQuestionnaireId).map { answer ->
            val question = db.questionDao.getById(answer.questionId).apply {
                value = answer.value
            }
            if (question.questionTypeId == QuestionnaireControlType.SingleSelect.ordinal || question.questionTypeId == QuestionnaireControlType.MultiSelect.ordinal) {
                question.options = db.selectedOptionsDao.getById(completedQuestionnaireId, answer.questionId).map {
                    db.questionOptionsDao.getById(answer.questionId, it.optionId)
                }.toMutableList()
            }
            question
        }.toMutableList()
    }

    private suspend fun getEditorQuestions(): MutableList<Question> {
        // Get all the questions for the selected questionnaire and in case the question has
        // options, get all the options and save them in the question
        return if (questionnaireId == -1) mutableListOf() else db.questionDao.getAllForQuestionnaire(questionnaireId).map {
            if (it.questionTypeId == QuestionnaireControlType.SingleSelect.ordinal || it.questionTypeId == QuestionnaireControlType.MultiSelect.ordinal) {
                it.options = db.questionOptionsDao.getAllForQuestion(it.id).toMutableList()
            }
            it
        }.toMutableList()
    }

    private fun setupEditor() {
        touchHelperQuestions.attachToRecyclerView(binding.rcvQuestions)
        adapter.questionClickListener = { openQuestionEditor(it) }

        colorPickerManager = ColorPickerManager(this, binding.llColorSelect, questionnaire.colorCode)

        // Configure button to add question
        binding.btnAddQuestion.setOnClickListener {
            openQuestionEditor(-1)
        }

        // Configure button to save questionnaire
        binding.btnSaveQuestionnaire.setOnClickListener {
            if (binding.txtQuestionnaireName.text.isNotBlank() && binding.txtQuestionnaireDescription.text.isNotBlank() && adapter.questions.isNotEmpty()) {
                lifecycleScope.launch {
                    val isCreateMode = saveQuestionnaire()

                    // Finish activity successfully
                    val data = Intent()
                    data.putExtra("QUESTIONNAIRE_ID", questionnaireId)
                    data.putExtra("IS_CREATE_MODE", isCreateMode)
                    setResult(RESULT_OK, data)
                    finish()
                }
            } else {
                showInfoDialog(
                    "Missing fields",
                    "Set a questionnaire title, description and add at least one question to save.\n(The color coding is optional)"
                )
            }
        }

        // Configure button to delete questionnaire
        binding.btnDeleteQuestionnaire.visibility = if (questionnaireId == -1) View.GONE else View.VISIBLE
        binding.btnDeleteQuestionnaire.setOnClickListener {
            MaterialAlertDialogBuilder(this, R.style.Theme_LucidSourceKit_ThemedDialog)
                .setTitle("Delete Questionnaire")
                .setMessage("Do you really want to delete this questionnaire? This cannot be undone")
                .setPositiveButton(resources.getString(R.string.yes)) { _, _ ->
                    lifecycleScope.launch {
                        deleteHideQuestionnaire()

                        // Close editor window and notify about deleted questionnaire
                        val data = Intent()
                        data.putExtra("QUESTIONNAIRE_ID", questionnaireId)
                        data.putExtra("IS_DELETED", true)
                        setResult(RESULT_OK, data)
                        finish()
                    }
                }
                .setNegativeButton(resources.getString(R.string.no), null)
                .show()
        }

        // Configure button to discard changes and close current questionnaire
        binding.btnClose.setOnClickListener { promptDiscardChanges() }
    }

    private suspend fun deleteHideQuestionnaire() = withContext(Dispatchers.IO) {
        // Delete question / Mark questions as hidden
        val existingQuestions = db.questionDao.getAllForQuestionnaire(questionnaireId)
        val questionIds = existingQuestions.filter { !it.isHidden }.map { it.id }
        for (id in questionIds) {
            val isReferenced = db.questionDao.isQuestionReferenced(id)
            val hiddenQuestion = existingQuestions.single { it.id == id }
            if (isReferenced) {
                hiddenQuestion.isHidden = true
                db.questionDao.update(hiddenQuestion)
            } else {
                db.questionDao.delete(hiddenQuestion)
            }
        }

        // Delete questionnaire / Mark questionnaire as hidden
        val isQuestionnaireReferenced =
            db.questionnaireDao.isReferenced(questionnaireId)
        if (isQuestionnaireReferenced) {
            questionnaire.isHidden = true
            db.questionnaireDao.update(questionnaire)
        } else {
            db.questionnaireDao.delete(questionnaire)
        }
    }

    private suspend fun saveQuestionnaire(): Boolean = withContext(Dispatchers.IO) {
        // Save the questionnaire itself
        val isCreateMode = questionnaire.id == 0
        val color = colorPickerManager.selectedColor
        questionnaire.title = binding.txtQuestionnaireName.text.toString()
        questionnaire.description = binding.txtQuestionnaireDescription.text.toString()
        questionnaire.colorCode = if (color == -1) null else String.format("#%06X", (0xFFFFFF and color))
        if (isCreateMode) {
            questionnaireId = db.questionnaireDao.insert(questionnaire).toInt()
        }
        else {
            db.questionnaireDao.update(questionnaire)
        }

        // Save the questions of the questionnaire
        val ids = mutableListOf<Int>()
        for (question in adapter.questions) {
            if (question.id > 0) {
                db.questionDao.update(question)

                // Handle the editing of options (Preventing filled out questionnaires to change the option values)
                val options = question.options
                if (options != null) {
                    val optionIds = mutableListOf<Int>()
                    for ((i, option) in options.withIndex()) {
                        if (option.id == -1) {
                            option.questionId = question.id
                            option.id = db.questionOptionsDao.getNextId(question.id)
                            option.orderNr = i
                            db.questionOptionsDao.insert(option)
                        }
                        else {
                            val originalOption = db.questionOptionsDao.getById(question.id, option.id)
                            if (originalOption.text == option.text) {
                                option.questionId = question.id
                                option.orderNr = i
                                db.questionOptionsDao.update(option)
                            }
                            else {
                                val isReferenced = db.questionOptionsDao.isReferenced(question.id, option.id)
                                if (isReferenced) {
                                    originalOption.isHidden = true
                                    db.questionOptionsDao.update(option)
                                }
                                else {
                                    db.questionOptionsDao.delete(originalOption)
                                }
                                option.questionId = question.id
                                option.id = db.questionOptionsDao.getNextId(question.id)
                                option.orderNr = i
                                db.questionOptionsDao.insert(option)
                            }
                        }
                        optionIds.add(option.id)
                    }

                    // Delete options / Mark options as hidden in case they have been removed
                    val existingOptions = db.questionOptionsDao.getAllForQuestion(question.id)
                    val removedOptions = existingOptions.filter { !it.isHidden }.map { it.id }.filter { !optionIds.contains(it) }
                    for (removedId in removedOptions) {
                        val isReferenced = db.questionOptionsDao.isReferenced(question.id, removedId)
                        val hiddenOption = existingOptions.single { it.id == removedId }
                        if (isReferenced) {
                            hiddenOption.isHidden = true
                            db.questionOptionsDao.update(hiddenOption)
                        }
                        else {
                            db.questionOptionsDao.delete(hiddenOption)
                        }
                    }
                }
            }
            else {
                question.id = 0
                question.questionnaireId = questionnaireId
                val id = db.questionDao.insert(question)
                question.id = id.toInt()

                // Add all options in case there are any
                val options = question.options
                if (options != null) {
                    for ((i, option) in options.withIndex()) {
                        option.questionId = question.id
                        option.id = i + 1
                        option.orderNr = i
                        db.questionOptionsDao.insert(option)
                    }
                }
            }
            ids.add(question.id)
        }

        // Delete question / Mark questions as hidden in case they have been removed
        val existingQuestions = db.questionDao.getAllForQuestionnaire(questionnaireId)
        val removedQuestions = existingQuestions.filter { !it.isHidden }.map { it.id }.filter { !ids.contains(it) }
        for (removedId in removedQuestions) {
            val isReferenced = db.questionDao.isQuestionReferenced(removedId)
            val hiddenQuestion = existingQuestions.single { it.id == removedId }
            if (isReferenced) {
                hiddenQuestion.isHidden = true
                db.questionDao.update(hiddenQuestion)
            }
            else {
                db.questionDao.delete(hiddenQuestion)
            }
        }

        isCreateMode
    }

    private fun openQuestionEditor(questionId: Int) {
        val bsd = BottomSheetDialog(this, R.style.BottomSheetDialogStyle)
        val sQBinding = SheetQuestionEditorBinding.inflate(layoutInflater)
        bsd.setContentView(sQBinding.root)
        val bs: FrameLayout = bsd.findViewById(com.google.android.material.R.id.design_bottom_sheet)!!

        // Configure click listeners for all questionnaire type buttons
        sQBinding.glQuestionTypes.children.filter { it is MaterialButton }.forEach { tbtn ->
            tbtn.setOnClickListener {
                sQBinding.txtQuestion.clearFocus()
                sQBinding.glQuestionTypes.children.filter { btn ->
                    btn is MaterialButton
                }.forEach {
                    btn -> (btn as MaterialButton).isChecked = btn == it
                }
                loadOptions(tbtn, sQBinding, questionId) {
                    BottomSheetBehavior.from(bs).setState(BottomSheetBehavior.STATE_EXPANDED)
                }
            }
        }

        // Load and set the stored data from the database
        if (questionId != -1) {
            configureQuestionData(sQBinding, adapter.questions.single { it.id == questionId })
        }

        // Create listener to save question modification in memory
        sQBinding.btnSaveQuestion.setOnClickListener {
            if (saveQuestion(questionId, sQBinding)) {
                bsd.dismiss()
                return@setOnClickListener
            }
            showInfoDialog("Missing fields", "Fill out the question title, select a question type and add some options in case of a single or multi select type")
        }

        // Create listener to save question modification in memory
        sQBinding.btnDeleteQuestion.isVisible = questionId != -1
        sQBinding.btnDeleteQuestion.setOnClickListener {
            adapter.removeQuestion(questionId)
            bsd.dismiss()
        }

        // Load the correct options states depending on the selected question type
        val checkedType = sQBinding.glQuestionTypes.children.filter { (it is MaterialButton && it.isChecked) }.singleOrNull()
        loadOptions(checkedType, sQBinding, questionId) {
            BottomSheetBehavior.from(bs).setState(BottomSheetBehavior.STATE_EXPANDED)
        }

        bsd.show()

        // Focus question field and open soft keyboard
        if (questionId == -1) {
            sQBinding.txtQuestion.requestFocus()
            val imm = ContextCompat.getSystemService(this, InputMethodManager::class.java)
            Handler(Looper.getMainLooper()).postDelayed({
                val bottomSheetBehavior = BottomSheetBehavior.from(bsd.findViewById(R.id.design_bottom_sheet)!!)
                bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED)
                imm!!.showSoftInput(sQBinding.txtQuestion, 0)
            }, 50)
        }
    }

    private fun saveQuestion(questionId: Int, sQBinding: SheetQuestionEditorBinding): Boolean {
        // Get the question text
        val question = sQBinding.txtQuestion.text.toString()
        if (question.isEmpty()) return false

        // Get the selected question type
        val checkedType = sQBinding.glQuestionTypes.children.filter { (it is MaterialButton && it.isChecked) }.singleOrNull() ?: return false
        val typeId = (checkedType.tag as String).toInt()

        // Get the correct adapter values based on the selected type
        val isSelect = typeId == QuestionnaireControlType.SingleSelect.ordinal || typeId == QuestionnaireControlType.MultiSelect.ordinal
        val isRange = typeId == QuestionnaireControlType.Range.ordinal
        val rangeAdapter = if (isRange && sQBinding.rcvQuestionOptions.adapter is RecyclerViewQuestionRange) sQBinding.rcvQuestionOptions.adapter as RecyclerViewQuestionRange else null
        val optionsAdapter = if (isSelect && sQBinding.rcvQuestionOptions.adapter is RecyclerViewQuestionOptions) sQBinding.rcvQuestionOptions.adapter as RecyclerViewQuestionOptions else null

        // Get the values
        val valueFrom = rangeAdapter?.item?.valueFrom
        val valueTo = rangeAdapter?.item?.valueTo
        val allOptions = optionsAdapter?.options ?: listOf()

        // Ensure options have been added when select type is used
        if (isSelect && allOptions.isEmpty()) return false

        // Store question in memory to be persisted later
        val id = if (questionId != -1) questionId else (adapter.questions.map { it.id }.filter { it < 0 }.minOrNull() ?: -1) - 1
        val questionToAdd = Question(id, question, typeId, questionnaireId, 0, valueFrom, valueTo, false, false).apply {
            options = allOptions.map { QuestionOptions(-1, it.id, it.text, 0, false, it.description) }.toMutableList()
        }

        // Add or update the question in the recyclerview
        if (adapter.questions.indexOfFirst { it.id == id } == -1) {
            adapter.addQuestion(questionToAdd)
        }
        else {
            adapter.updateQuestion(questionToAdd)
        }

        return true
    }

    private fun configureQuestionData(sQBinding: SheetQuestionEditorBinding, question: Question) {
        sQBinding.txtQuestion.singleLine()
        sQBinding.txtQuestion.setText(question.question)
        val selected = sQBinding.glQuestionTypes.children.single {
            (it.tag as String?)?.toInt() == question.questionTypeId
        } as MaterialButton
        selected.isChecked = true
    }

    private fun loadOptions(selectedType: View?, sQBinding: SheetQuestionEditorBinding, questionId: Int, optionFocusHandler: () -> Unit) {
        val tag = (selectedType?.tag as String?)?.toInt()
        val isSelect = tag == QuestionnaireControlType.SingleSelect.ordinal || tag == QuestionnaireControlType.MultiSelect.ordinal
        val hasOptions = tag == QuestionnaireControlType.Range.ordinal || isSelect
        sQBinding.txtQuestionOptions.visibility = if (hasOptions) View.VISIBLE else View.GONE
        sQBinding.rcvQuestionOptions.visibility = if (hasOptions) View.VISIBLE else View.GONE
        sQBinding.btnAddEntry.visibility = if (isSelect) View.VISIBLE else View.GONE
        if (isSelect) {
            runOnUiThread {
                // TODO: Maybe cache already configured but not stored options in memory so the
                //       progress won't be lost when switching between types
                val options = if (questionId == -1) mutableListOf() else adapter.questions.single { it.id == questionId }.options ?: mutableListOf()
                val adapter = RecyclerViewQuestionOptions(this, options)
                adapter.optionEditFocused = optionFocusHandler
                sQBinding.rcvQuestionOptions.itemAnimator = null
                sQBinding.rcvQuestionOptions.layoutManager = LinearLayoutManager(this)
                sQBinding.rcvQuestionOptions.adapter = adapter
                touchHelperOptions.attachToRecyclerView(sQBinding.rcvQuestionOptions)
                sQBinding.btnAddEntry.setOnClickListener {
                    adapter.addOption(QuestionOptions(questionId.coerceAtLeast(-1)))
                    sQBinding.nsvContent.fullScroll(View.FOCUS_DOWN)
                    sQBinding.nsvContent.scrollBy(0, 300)
                }
            }
        } else if (hasOptions) {
            runOnUiThread {
                val range = if (questionId == -1) Question("", QuestionnaireControlType.Range.ordinal, questionnaireId, 0, 10, false) else adapter.questions.single { it.id == questionId }
                val adapter = RecyclerViewQuestionRange(this, range)
                sQBinding.rcvQuestionOptions.itemAnimator = null
                sQBinding.rcvQuestionOptions.layoutManager = LinearLayoutManager(this)
                sQBinding.rcvQuestionOptions.adapter = adapter
                touchHelperOptions.attachToRecyclerView(null)
            }
        }
    }

    private val touchHelperOptions = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
        ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.START or ItemTouchHelper.END,
        0
    ) {
        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) { }
        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val fromPosition: Int = viewHolder.bindingAdapterPosition
            val toPosition: Int = target.bindingAdapterPosition
            val adapter = recyclerView.adapter as RecyclerViewQuestionOptions
            adapter.swap(fromPosition, toPosition)
            return false
        }
    })

    private val touchHelperQuestions = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
        ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.START or ItemTouchHelper.END,
        0
    ) {
        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) { }
        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val fromPosition: Int = viewHolder.bindingAdapterPosition
            val toPosition: Int = target.bindingAdapterPosition
            val adapter = recyclerView.adapter as RecyclerViewQuestions
            adapter.swap(fromPosition, toPosition)
            return false
        }
    })

    private fun promptDiscardChanges() {
        MaterialAlertDialogBuilder(this, R.style.Theme_LucidSourceKit_ThemedDialog)
            .setTitle("Discard changes")
            .setMessage("Do you really want to discard all changes")
            .setPositiveButton(resources.getString(R.string.yes)) { _, _ -> finish() }
            .setNegativeButton(resources.getString(R.string.no), null)
            .show()
    }

    private fun showInfoDialog(title: String, message: String) {
        MaterialAlertDialogBuilder(this, R.style.Theme_LucidSourceKit_ThemedDialog)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(resources.getString(R.string.ok), null)
            .show()
    }
}