package com.loner.userapp

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

/** Small settings store (private to this app). */
object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(ctx: Context) { if (!::sp.isInitialized) sp = ctx.applicationContext.getSharedPreferences("loner", Context.MODE_PRIVATE) }

    var consent: Boolean
        get() = sp.getBoolean("consent", false)
        set(v) = sp.edit().putBoolean("consent", v).apply()

    val deviceId: String
        get() = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v).apply()

    /** The one WhatsApp number linked on this device (digits only), or empty. */
    var number: String
        get() = sp.getString("number", "") ?: ""
        set(v) = sp.edit().putString("number", v).apply()

    /** True when the user pressed Start and has not pressed Stop. */
    var wantRunning: Boolean
        get() = sp.getBoolean("wantRunning", false)
        set(v) = sp.edit().putBoolean("wantRunning", v).apply()
}
