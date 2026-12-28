package com.bitflaker.lucidsourcekit.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.core.graphics.toColorInt
import androidx.core.view.children
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.databinding.SheetColorPickerBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import java.util.Locale

class ColorPickerManager(val context: Context, val container: ViewGroup, selectedColorHex: String?) : SeekBar.OnSeekBarChangeListener {
    private var lastSelectedCustomColor: Int = -1
    private var sBinding: SheetColorPickerBinding? = null
    var onColorSelectionChanged: ((Int) -> Unit)? = null
    var selectedColor: Int = -1
        private set
    private val colorPresets: List<Int> = listOf(
        "#449966".toColorInt(),
        "#4499aa".toColorInt(),
        "#3388cc".toColorInt(),
        "#aa77cc".toColorInt(),
        "#cc6677".toColorInt(),
        Color.TRANSPARENT,
    )

    init {
        container.removeAllViews()
        var selectedCard: MaterialCardView? = null
        var selectedColor: Int? = null
        for ((i, color) in colorPresets.withIndex()) {
            val card = generatePresetColor(color)
            container.addView(card)
            if (selectedColorHex == String.format("#%06X", (0xFFFFFF and color))) {
                selectedCard = card
                selectedColor = color
            }
            if (i == colorPresets.size - 1 && selectedColor == null && selectedColorHex != null) {
                selectedCard = card
                selectedColor = selectedColorHex.toColorInt()
                lastSelectedCustomColor = selectedColor
            }
        }

        if (selectedColor != null) {
            this.selectedColor = selectedColor
            handleColorSelection(selectedCard, selectedColor, true)
        }
    }

    fun generatePresetColor(color: Int): MaterialCardView {
        val dp32 = 32.dpToPx
        val dp24 = 24.dpToPx
        val dp22 = 18.dpToPx
        val dp14 = 14.dpToPx
        val isPicker = color == Color.TRANSPARENT
        val iconDrawable = if (isPicker) R.drawable.rounded_colorize_24 else R.drawable.ic_baseline_cross_24
        val iconSize = if (isPicker) dp22 else dp14
        val iconVisible = if (isPicker) View.VISIBLE else View.GONE
        val iconTint = context.attrColorStateList(if (isPicker) R.attr.colorOutline else R.attr.colorSurface)

        val card = MaterialCardView(context)
        card.layoutParams = LinearLayout.LayoutParams(dp32, dp32)
        card.setCardBackgroundColor(color)
        card.radius = dp32 / 2.0f
        card.strokeColor = card.cardBackgroundColor.defaultColor
        card.strokeWidth = 0

        // Create the color indicator for selected color
        val colorDot = View(context)
        colorDot.layoutParams = FrameLayout.LayoutParams(dp24, dp24).apply {
            gravity = Gravity.CENTER
        }
        colorDot.setBackgroundResource(R.drawable.rounded_rectangle_medium)
        colorDot.backgroundTintList = ColorStateList.valueOf(color)
        colorDot.visibility = View.GONE
        card.addView(colorDot)

        // Create the clear selection indicator for selected color
        val icon = ImageView(context)
        icon.layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
            gravity = Gravity.CENTER
        }
        icon.setImageResource(iconDrawable)
        icon.imageTintList = iconTint
        icon.visibility = iconVisible
        card.addView(icon)

        // Create click listener to handle selection and deselection of color
        card.setOnClickListener {
            handleColorSelection(card, color)
        }

        return card
    }

    fun handleColorSelection(card: MaterialCardView?, color: Int, suppressColorPicker: Boolean = false) {
        val iconTintSelected = context.attrColorStateList(R.attr.colorSurface)
        val dp1 = 1.dpToPx
        var anySelection = false
        for ((i, currentCard) in container.children.withIndex()) {
            if (currentCard !is MaterialCardView) continue
            val wasUnselected = currentCard.cardBackgroundColor == currentCard.strokeColorStateList
            val isChildPicker = i == colorPresets.indexOf(Color.TRANSPARENT)
            val select = currentCard == card && (wasUnselected || isChildPicker)
            if (currentCard == card && isChildPicker) {
                currentCard.setStrokeColor(ColorStateList.valueOf(color))
                currentCard.children.single { it !is ImageView }.backgroundTintList = ColorStateList.valueOf(color)
                if (!suppressColorPicker) {
                    openColorPickerDialog()
                }
            }

            val colorSurface = context.attrColor(R.attr.colorSurface)
            currentCard.strokeWidth = if (select) dp1 else 0
            currentCard.setCardBackgroundColor(
                if (select) colorSurface else if (isChildPicker) colorSurface else currentCard.strokeColorStateList?.defaultColor ?: colorSurface
            )
            for (child in currentCard.children) {
                if (child is ImageView) {
                    child.imageTintList = if (select) iconTintSelected else if (isChildPicker) context.attrColorStateList(R.attr.colorOutline) else iconTintSelected
                    if (isChildPicker) continue
                }
                child.visibility = if (select) View.VISIBLE else View.GONE
            }
            anySelection = anySelection || select
        }

        if (anySelection && color != Color.TRANSPARENT) {
            selectedColor = color
            onColorSelectionChanged?.invoke(selectedColor)
        } else if (!anySelection) {
            selectedColor = -1
            onColorSelectionChanged?.invoke(selectedColor)
        }
    }

    fun openColorPickerDialog() {
        val bsd = BottomSheetDialog(context, R.style.BottomSheetDialogStyle)
        val sBinding = SheetColorPickerBinding.inflate(LayoutInflater.from(context))
        bsd.setContentView(sBinding.root)

        sBinding.sbHue.progressDrawable = getHorizontalGradient(stops = generateHueColors(30f))
        sBinding.sbSaturation.setOnSeekBarChangeListener(this)
        sBinding.sbValue.setOnSeekBarChangeListener(this)
        sBinding.sbHue.setOnSeekBarChangeListener(this)
        sBinding.btnClearColor.setOnClickListener {
            handleColorSelection(null, -1)
            bsd.dismiss()
        }

        this.sBinding = sBinding
        if (lastSelectedCustomColor == -1) {
            sBinding.sbHue.progress = 13
            sBinding.sbSaturation.progress = 65
            sBinding.sbValue.progress = 85
        }
        else {
            val hsv = FloatArray(3)
            Color.colorToHSV(lastSelectedCustomColor, hsv)
            sBinding.sbHue.progress = (hsv[0] / 360f * 100).toInt()
            sBinding.sbSaturation.progress = (hsv[1] * 100).toInt()
            sBinding.sbValue.progress = (hsv[2] * 100).toInt()
        }

        bsd.show()
    }

    fun updatePreview() {
        val sBinding = sBinding ?: return
        val degrees = 360 * (sBinding.sbHue.progress / 100.0f)
        val currentColor = Color.HSVToColor(
            floatArrayOf(
                degrees,
                sBinding.sbSaturation.progress / 100.0f,
                sBinding.sbValue.progress / 100.0f
            )
        )
        lastSelectedCustomColor = currentColor
        selectedColor = lastSelectedCustomColor
        onColorSelectionChanged?.invoke(selectedColor)
        sBinding.vwColorPreview.backgroundTintList = ColorStateList.valueOf(currentColor)
        sBinding.txtValueHex.text = String.format("#%06X", (0xFFFFFF and currentColor))
        sBinding.txtValueRgb.text = String.format(
            Locale.getDefault(),
            "%d, %d, %d",
            Color.red(currentColor),
            Color.green(currentColor),
            Color.blue(currentColor)
        )

        val pickerIndex = colorPresets.indexOf(Color.TRANSPARENT)
        if (pickerIndex > 0) {
            val picker = container.getChildAt(pickerIndex)
            if (picker !is MaterialCardView) return
            picker.setStrokeColor(ColorStateList.valueOf(currentColor))
            picker.children.single { it !is ImageView }.backgroundTintList = ColorStateList.valueOf(currentColor)
        }
    }

    override fun onStartTrackingTouch(seekBar: SeekBar) { }
    override fun onStopTrackingTouch(seekBar: SeekBar) { }
    override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
        val sBinding = sBinding ?: return
        val degrees = 360 * (sBinding.sbHue.progress / 100.0f)

        // Generate saturation progress background
        val startSaturation = Color.HSVToColor(floatArrayOf(degrees, 0f, sBinding.sbValue.progress / 100f))
        val endSaturation = Color.HSVToColor(floatArrayOf(degrees, 1f, sBinding.sbValue.progress / 100f))
        sBinding.sbSaturation.progressDrawable = getHorizontalGradient(startSaturation, endSaturation)

        // Generate brightness progress background
        val startValue = Color.HSVToColor(floatArrayOf(degrees, sBinding.sbSaturation.progress / 100f, 0f))
        val endValue = Color.HSVToColor(floatArrayOf(degrees, sBinding.sbSaturation.progress / 100f, 1f))
        sBinding.sbValue.progressDrawable = getHorizontalGradient(startValue, endValue)

        // Update preview values
        updatePreview()
    }

    fun generateHueColors(stepDegrees: Float): IntArray {
        return IntArray((360f / stepDegrees).toInt() + 1) { i ->
            Color.HSVToColor(floatArrayOf((i * stepDegrees) % 360f, 1f, 1f))
        }
    }

    fun getHorizontalGradient(vararg stops: Int): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, stops).apply {
            cornerRadius = 24f.dpToPx
            setSize(ViewGroup.LayoutParams.MATCH_PARENT, 24.dpToPx)
        }
    }
}