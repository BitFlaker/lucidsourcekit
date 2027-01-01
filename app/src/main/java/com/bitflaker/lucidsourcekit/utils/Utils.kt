package com.bitflaker.lucidsourcekit.utils

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Context.VIBRATOR_MANAGER_SERVICE
import android.content.Context.VIBRATOR_SERVICE
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources.getSystem
import android.content.res.TypedArray
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.LocaleList
import android.os.Parcelable
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.datastore.DataStoreKeys
import com.bitflaker.lucidsourcekit.datastore.getSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.Timer
import java.util.TimerTask
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random

fun ComponentActivity.onBackPressed(action: (() -> Unit)) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { action() }
    } else {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                action()
            }
        })
    }
}

fun BroadcastReceiver.goAsync(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.(BroadcastReceiver.PendingResult) -> Unit
) {
    val pendingResult = goAsync()
    @OptIn(DelicateCoroutinesApi::class)
    GlobalScope.launch(context) {
        try {
            block(pendingResult)
        } finally {
            pendingResult.finish()
        }
    }
}

fun Context.isPermissionGranted(permission: String): Boolean {
    return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}

inline fun<reified T : Parcelable> Intent.getParcelableExtraSafe(name: String, clazz: Class<T>): T? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(name, clazz)
    }
    else {
        @Suppress("DEPRECATION")
        getParcelableExtra<T>(name)
    }
}

fun Context.getDefaultVibrator(): Vibrator {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    }
    else {
        @Suppress("DEPRECATION")
        getSystemService(VIBRATOR_SERVICE) as Vibrator
    }
}

fun Vibrator.vibrateFor(milliseconds: Long) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrate(milliseconds)
    }
}

fun createTimerAction(delay: Long, period: Long, task: (() -> Unit)): Timer {
    return Timer().apply {
        schedule(object : TimerTask() {
            override fun run() {
                task()
            }
        }, delay, period)
    }
}

fun Context.resolveDrawable(drawable: Int): Drawable? {
    return ResourcesCompat.getDrawable(resources, drawable, theme)
}

fun Context.resolveDrawableBitmap(id: Int, tint: Int, size: Int): Bitmap? {
    val drawable = resolveDrawable(id) ?: return null
    return drawable.toBitmap(tint, size)
}

fun Context.resolveDrawableBitmap(id: Int, size: Int): Bitmap? {
    val drawable = resolveDrawable(id) ?: return null
    return drawable.toBitmap(size)
}

val Int.pxToDp: Int get() = (this / getSystem().displayMetrics.density).toInt()

val Int.dpToPx: Int get() = (this * getSystem().displayMetrics.density).toInt()
val Double.dpToPx: Double get() = this * getSystem().displayMetrics.density
val Float.dpToPx: Float get() = this * getSystem().displayMetrics.density

val Int.spToPx: Int get() = toFloat().spToPx.toInt()
val Float.spToPx: Float get() = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, this, getSystem().displayMetrics)

val Double.radToDeg: Double get() = this * (180.0 / Math.PI)
val Float.radToDeg: Float get() = toDouble().radToDeg.toFloat()
val Double.degToRad: Double get() = this * (Math.PI / 180.0)
val Float.degToRad: Float get() = toDouble().degToRad.toFloat()

fun Random.between(range: ClosedFloatingPointRange<Double>): Double = range.start + nextDouble() * (range.endInclusive - range.start)

fun Paint.getTextBounds(text: String, bounds: Rect) {
    this.getTextBounds(text, 0, text.length, bounds)
}

fun AttributeSet.obtainStyledAttributes(context: Context, attrs: IntArray): TypedArray {
    return context.theme.obtainStyledAttributes(this, attrs, 0, 0)
}

fun TypedArray?.getDimension(index: Int): Float? {
    if (this?.hasValue(index) != true) {
        return null
    }
    return getDimension(index, 0f)
}

fun TypedArray?.getBitmap(index: Int, tint: Int, size: Int): Bitmap? {
    if (this?.hasValue(index) != true) {
        return null
    }
    val drawable = getDrawable(R.styleable.IconOutOf_icon) ?: return null
    return drawable.toBitmap(tint, size)
}

fun Float.getDecimals(): Float {
    return this - this.toInt()
}

fun Double.getDecimals(): Double {
    return this - this.toInt()
}

fun Context.attrColorStateList(colorAttr: Int): ColorStateList {
    return ColorStateList.valueOf(attrColor(colorAttr))
}

fun Context.attrColor(colorAttr: Int): Int {
    return typedValue(colorAttr).data
}

fun Context.color(color: Int): Int {
    return resources.getColor(color, theme)
}

fun Context.dimen(dimen: Int): Float {
    return resources.getDimension(dimen)
}

fun Context.typedValue(attr: Int): TypedValue {
    val typedValue = TypedValue()
    theme.resolveAttribute(attr, typedValue, true)
    return typedValue
}

fun Drawable.toBitmap(size: Int): Bitmap {
    setBounds(0, 0, size, size)
    if (this is BitmapDrawable) return this.bitmap
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    draw(canvas)
    return bitmap
}

fun Drawable.toBitmap(tint: Int, size: Int): Bitmap {
    setTint(tint)
    setBounds(0, 0, size, size)
    if (this is BitmapDrawable) return this.bitmap
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    draw(canvas)
    return bitmap
}

suspend fun Activity.loadLanguage() {
    val lang = getSetting(DataStoreKeys.LANGUAGE)
    val locale = Locale(lang)
    Locale.setDefault(locale)
    val config = Configuration()
    config.setLocales(LocaleList(locale))
    baseContext.resources.updateConfiguration(config, baseContext.resources.displayMetrics)
}

fun EditText.singleLine() {
    setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
    setMaxLines(6)
    setHorizontallyScrolling(false)
    setImeOptions(EditorInfo.IME_ACTION_DONE)
}

fun generateFileName(name: String, extension: String): String {
    val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    val date = dateFormat.format(Calendar.getInstance().timeInMillis)
    return "${name}_${date}.$extension"
}

fun showToastLong(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

fun View.insetNoTop() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(systemBars.left, 0, systemBars.right, maxOf(ime.bottom, systemBars.bottom))
        insets
    }
}

fun View.insetDefault() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(ime.bottom, systemBars.bottom))
        insets
    }
}

fun View.insetSidesOnly() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(systemBars.left, 0, systemBars.right, maxOf(ime.bottom, 0))
        insets
    }
}

fun View.insetNoBottom() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(ime.bottom, 0))
        insets
    }
}

class Ref<T>(var value: T)