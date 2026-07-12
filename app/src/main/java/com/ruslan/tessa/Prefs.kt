package com.ruslan.tessa

import android.content.Context

/** Просте сховище налаштувань: ключ API та імʼя. */
object Prefs {
    private const val FILE = "tessa"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun apiKey(c: Context): String = sp(c).getString("key", "") ?: ""
    fun setApiKey(c: Context, v: String) = sp(c).edit().putString("key", v).apply()

    fun name(c: Context): String = sp(c).getString("name", "Руслан") ?: "Руслан"
    fun setName(c: Context, v: String) = sp(c).edit().putString("name", v).apply()
}
