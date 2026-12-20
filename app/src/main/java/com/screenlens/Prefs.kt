package com.screenlens

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("screenlens", Context.MODE_PRIVATE)

    var source: String
        get() = sp.getString("source", "auto") ?: "auto"
        set(v) = sp.edit().putString("source", v).apply()

    var target: String
        get() = sp.getString("target", "id") ?: "id"
        set(v) = sp.edit().putString("target", v).apply()

    var auto: Boolean
        get() = sp.getBoolean("auto", true)
        set(v) = sp.edit().putBoolean("auto", v).apply()

    var intervalMs: Long
        get() = sp.getLong("interval", 3000L)
        set(v) = sp.edit().putLong("interval", v).apply()
}
