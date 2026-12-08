package org.godotengine.plugin.android.LiveWallpaper

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Wallpaper settings shared between the settings screen and the running wallpaper.
 *
 * The Godot project describes its settings once (see LiveWallpaper.gd `define_settings()`),
 * the plugin keeps that description and the chosen values in SharedPreferences.
 * The settings activity runs in the wallpaper process, so changes reach the wallpaper
 * right away through an OnSharedPreferenceChangeListener.
 */
object WallpaperSettings {
    private const val PREFS = "godot_live_wallpaper_settings"
    private const val SCHEMA_KEY = "__schema__"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun setSchema(context: Context, json: String) {
        prefs(context).edit().putString(SCHEMA_KEY, json).apply()
    }

    fun schema(context: Context): JSONArray =
        try { JSONArray(prefs(context).getString(SCHEMA_KEY, "[]")) } catch (e: Exception) { JSONArray() }

    /** All values the user has set, as a JSON object (keys without a stored value are left out). */
    fun valuesJson(context: Context): String {
        val out = JSONObject()
        for ((k, v) in prefs(context).all) {
            if (k != SCHEMA_KEY && v != null) out.put(k, v)
        }
        return out.toString()
    }

    fun isSettingKey(key: String?) = key != null && key != SCHEMA_KEY
}

/**
 * Settings screen that Android opens from the wallpaper picker / preview
 * (android:settingsActivity in res/xml/wallpaper.xml). Built from the schema the project defined:
 *   {"key": "...", "title": "...", "type": "choice", "options": [["value", "Label"], ...], "default": "value"}
 *   {"key": "...", "title": "...", "type": "bool", "default": false}
 * An optional "summary" is shown as a hint under the title.
 */
class WallpaperSettingsActivity : Activity() {

    private val prefs by lazy { WallpaperSettings.prefs(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
        }
        list.addView(TextView(this).apply {
            text = getString(R.string.wallpaper_settings_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setPadding(0, dp(8), 0, dp(16))
        })

        val schema = WallpaperSettings.schema(this)
        if (schema.length() == 0) {
            list.addView(TextView(this).apply { text = getString(R.string.wallpaper_settings_empty) })
        }
        for (i in 0 until schema.length()) {
            val item = schema.optJSONObject(i) ?: continue
            when (item.optString("type")) {
                "choice" -> addChoice(list, item)
                "bool" -> addBool(list, item)
                else -> Logwp("[Settings] unknown type in ${item}")
            }
        }

        val scroll = ScrollView(this).apply { addView(list, MATCH_PARENT, WRAP_CONTENT) }
        // Android 15+ draws apps edge to edge: keep the content clear of the system bars.
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(b.left, b.top, b.right, b.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(scroll)
    }

    private fun addHeader(list: LinearLayout, item: JSONObject, withTitle: Boolean) {
        if (withTitle) {
            list.addView(TextView(this).apply {
                text = item.optString("title", item.optString("key"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(16), 0, dp(4))
            })
        }
        item.optString("summary").takeIf { it.isNotEmpty() }?.let {
            list.addView(TextView(this).apply {
                text = it
                alpha = 0.7f
                setPadding(0, 0, 0, dp(4))
            })
        }
    }

    private fun addChoice(list: LinearLayout, item: JSONObject) {
        val key = item.optString("key")
        val options = item.optJSONArray("options") ?: JSONArray()
        val current = prefs.all[key]?.toString() ?: item.opt("default")?.toString()
        addHeader(list, item, true)
        val group = RadioGroup(this)
        for (i in 0 until options.length()) {
            // An option is ["value", "Label"] or just "value".
            val opt = options.opt(i)
            val value = if (opt is JSONArray) opt.optString(0) else opt.toString()
            val label = if (opt is JSONArray) opt.optString(1, value) else value
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = label
                tag = value
                minHeight = dp(44)
            }
            group.addView(rb, MATCH_PARENT, WRAP_CONTENT)
            if (value == current) rb.isChecked = true
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            val value = g.findViewById<RadioButton>(checkedId)?.tag as? String ?: return@setOnCheckedChangeListener
            prefs.edit().putString(key, value).apply()
        }
        list.addView(group, MATCH_PARENT, WRAP_CONTENT)
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun addBool(list: LinearLayout, item: JSONObject) {
        val key = item.optString("key")
        val current = (prefs.all[key] as? Boolean) ?: item.optBoolean("default", false)
        val sw = Switch(this).apply {
            text = item.optString("title", key)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            isChecked = current
            minHeight = dp(52)
            setPadding(0, dp(12), 0, 0)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        }
        list.addView(sw, MATCH_PARENT, WRAP_CONTENT)
        addHeader(list, item, false)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
}
