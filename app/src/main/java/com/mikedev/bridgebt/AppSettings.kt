package com.mikedev.bridgebt

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

internal class IntPref(
    private val p: SharedPreferences, private val key: String, def: Int,
) : ReadWriteProperty<Any?, Int> {
    private val s = mutableIntStateOf(p.getInt(key, def))
    override fun getValue(thisRef: Any?, property: KProperty<*>): Int = s.intValue
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
        s.intValue = value
        p.edit().putInt(key, value).apply()
    }
}

internal class BoolPref(
    private val p: SharedPreferences, private val key: String, def: Boolean,
) : ReadWriteProperty<Any?, Boolean> {
    private val s = mutableStateOf(p.getBoolean(key, def))
    override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = s.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
        s.value = value
        p.edit().putBoolean(key, value).apply()
    }
}

internal class StringPref(
    private val p: SharedPreferences, private val key: String, def: String,
) : ReadWriteProperty<Any?, String> {
    private val s = mutableStateOf(p.getString(key, def) ?: def)
    override fun getValue(thisRef: Any?, property: KProperty<*>): String = s.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
        s.value = value
        p.edit().putString(key, value).apply()
    }
}

internal class FloatPref(
    private val p: SharedPreferences, private val key: String, def: Float,
) : ReadWriteProperty<Any?, Float> {
    private val s = mutableFloatStateOf(p.getFloat(key, def))
    override fun getValue(thisRef: Any?, property: KProperty<*>): Float = s.floatValue
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Float) {
        s.floatValue = value
        p.edit().putFloat(key, value).apply()
    }
}

/** All user settings. Every property is Compose state and is saved immediately. */
class AppSettings private constructor(prefs: SharedPreferences) {
    // Appearance
    var themeColor by IntPref(prefs, "themeColor", 0)          // 0 = wallpaper colors, 1..6 = palette
    var darkMode by IntPref(prefs, "darkMode", 0)              // 0 system, 1 light, 2 dark
    var outlineStyle by BoolPref(prefs, "outlineStyle", false) // false = solid, true = outline
    var fullScreen by BoolPref(prefs, "fullScreen", false)
    var haptics by BoolPref(prefs, "haptics", true)

    // Keyboard
    var showKeyboardOnStart by BoolPref(prefs, "showKeyboardOnStart", false)
    // Comma-separated ids of the shortcuts pinned above the keyboard (max 5).
    var quickShortcuts by StringPref(prefs, "quickShortcuts", "")

    // Mouse
    var mouseButtons by IntPref(prefs, "mouseButtons", MOUSE_BTN_BOTTOM)
    var pointerSpeed by FloatPref(prefs, "pointerSpeed", 1.8f)
    var scrollSpeed by FloatPref(prefs, "scrollSpeed", 1.0f)
    var invertScroll by BoolPref(prefs, "invertScroll", false)
    var scrollBar by BoolPref(prefs, "scrollBar", false)
    var tapClicks by BoolPref(prefs, "tapClicks", true)

    // Connection
    var connectionMode by IntPref(prefs, "connectionMode", MODE_STANDARD)

    companion object {
        const val MODE_STANDARD = 0
        const val MODE_BLE = 1
        const val MOUSE_BTN_HIDDEN = 0
        const val MOUSE_BTN_TOP = 1
        const val MOUSE_BTN_BOTTOM = 2

        @Volatile
        private var instance: AppSettings? = null

        fun get(ctx: Context): AppSettings =
            instance ?: synchronized(this) {
                instance ?: AppSettings(
                    ctx.applicationContext.getSharedPreferences("bridge_settings", Context.MODE_PRIVATE)
                ).also { instance = it }
            }
    }
}
