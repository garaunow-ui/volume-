package com.oneuivolume.panel

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("oneui_volume", Context.MODE_PRIVATE)

    private fun int(key: String, def: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = sp.getInt(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            sp.edit().putInt(key, value).apply()
        }
    }

    private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = sp.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            sp.edit().putBoolean(key, value).apply()
        }
    }

    var interceptKeys by bool("intercept_keys", true)
    var edgeEnabled by bool("edge_enabled", true)
    var edgeSide by int("edge_side", 1)            // 0 = kiri, 1 = kanan
    var edgeWidthDp by int("edge_width", 24)
    var edgeHeightPct by int("edge_height", 35)
    var edgePosPct by int("edge_pos", 50)
    var edgeDistanceDp by int("edge_distance", 28)
    var edgeVisible by bool("edge_visible", false)
    var panelSide by int("panel_side", 1)          // 0 = kiri, 1 = kanan
    var timeoutSec by int("timeout", 3)
    var haptic by bool("haptic", true)
    var keepAlive by bool("keep_alive", true)
    var highRefresh by bool("high_refresh", true)
    var style by int("style", 0)                   // 0 One UI 9, 1 ColorOS 17, 2 iOS 27, 3 HyperOS 4
    var theme by int("theme_v2", 0)                // 0 Bawaan style, 1 Dark, 2 White, 3 Liquid Glass, 4 Custom
    var panelScalePct by int("panel_scale", 100)
    var panelOffsetPct by int("panel_offset", 0)   // geser panel naik/turun (-35..35 % tinggi layar)
    var panelOpacityPct by int("panel_opacity", 100)
    var percentMode by int("percent_mode", 0)      // 0 ikuti style, 1 tampil, 2 sembunyi
    var liteMode by bool("lite", Build.VERSION.SDK_INT < 28)   // hemat tenaga untuk Android 8/8.1
    var primary by int("primary", 0)               // 0 = otomatis, 1.. = Streams.all[i-1]
    var clickSound by bool("click_sound", true)
    var customGlass by bool("custom_glass", false)

    fun customColor(i: Int): Int = sp.getInt("cc$i", Themes.colors(Themes.dark)[i])
    fun setCustomColor(i: Int, v: Int) { sp.edit().putInt("cc$i", v).apply() }
}
