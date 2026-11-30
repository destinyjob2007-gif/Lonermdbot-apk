package com.loner.adminapp

import android.content.Context
import android.content.SharedPreferences
import com.loner.common.Http
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

object Session {
    private lateinit var sp: SharedPreferences
    fun init(ctx: Context) { if (!::sp.isInitialized) sp = ctx.applicationContext.getSharedPreferences("admin", Context.MODE_PRIVATE) }
    var hubUrl: String
        get() = sp.getString("hub", "") ?: ""
        set(v) = sp.edit().putString("hub", v.trim().trimEnd('/')).apply()
    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v.trim()).apply()
    val loggedIn get() = hubUrl.isNotBlank() && token.isNotBlank()
    fun logout() = sp.edit().clear().apply()
}

data class Stats(val total: Int, val active: Int, val running: Int, val paired: Int, val newToday: Int, val newReports: Int, val blocked: Int)
data class Dev(
    val id: String, val model: String, val android: String, val appVersion: String, val number: String, val status: String,
    val uptime: Long, val batteryOk: Boolean?, val firstSeen: Long, val lastSeen: Long, val blocked: Boolean, val note: String, val active: Boolean
)
data class Rep(val id: Int, val deviceId: String, val number: String, val contact: String, val message: String, val log: String, val version: String, val created: Long, val status: String, val reply: String)

private fun JSONObject.s(k: String): String = if (isNull(k)) "" else optString(k, "")

private fun toDev(o: JSONObject) = Dev(
    o.s("id"), o.s("model"), o.s("android"), o.s("appVersion"), o.s("number"), o.s("status"),
    o.optLong("botUptime", 0), if (o.isNull("batteryOk")) null else o.optBoolean("batteryOk"),
    o.optLong("firstSeen", 0), o.optLong("lastSeen", 0), o.optBoolean("blocked"), o.s("note"), o.optBoolean("active")
)

object AdminApi {
    private fun h() = mapOf("Authorization" to "Bearer ${Session.token}")
    private fun u(path: String) = Session.hubUrl + path
    private fun <T> JSONArray.map(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

    suspend fun login(hub: String, token: String): Stats {
        Session.hubUrl = hub; Session.token = token
        return try { stats() } catch (e: Throwable) { Session.logout(); throw e }
    }

    suspend fun stats(): Stats {
        val o = Http.call("GET", u("/api/admin/stats"), h())
        return Stats(o.optInt("totalDevices"), o.optInt("activeNow"), o.optInt("running"), o.optInt("paired"), o.optInt("newToday"), o.optInt("newReports"), o.optInt("blocked"))
    }

    suspend fun devices(filter: String, q: String): List<Dev> {
        val qs = "?filter=${URLEncoder.encode(filter, "UTF-8")}&q=${URLEncoder.encode(q, "UTF-8")}"
        return Http.call("GET", u("/api/admin/devices$qs"), h()).getJSONArray("devices").map(::toDev)
    }

    suspend fun setBlocked(id: String, blocked: Boolean) { Http.call("POST", u("/api/admin/devices/$id"), h(), JSONObject().put("blocked", blocked)) }
    suspend fun setNote(id: String, note: String) { Http.call("POST", u("/api/admin/devices/$id"), h(), JSONObject().put("note", note)) }

    suspend fun reports(status: String): List<Rep> {
        val qs = if (status.isBlank()) "" else "?status=$status"
        return Http.call("GET", u("/api/admin/reports$qs"), h()).getJSONArray("reports").map {
            Rep(it.optInt("id"), it.s("device_id"), it.s("number"), it.s("contact"), it.s("message"), it.s("log_tail"), it.s("app_version"), it.optLong("created"), it.s("status"), it.s("reply"))
        }
    }
    suspend fun updateReport(id: Int, status: String?, reply: String?) {
        val b = JSONObject(); if (status != null) b.put("status", status); if (reply != null) b.put("reply", reply)
        Http.call("POST", u("/api/admin/reports/$id"), h(), b)
    }
    suspend fun deleteReport(id: Int) { Http.call("DELETE", u("/api/admin/reports/$id"), h()) }

    suspend fun settings(): Map<String, String> {
        val o = Http.call("GET", u("/api/admin/settings"), h())
        return listOf("announcement", "latestVersion", "minVersion", "updateUrl").associateWith { o.s(it) }
    }
    suspend fun saveSettings(m: Map<String, String>) {
        val b = JSONObject(); m.forEach { (k, v) -> b.put(k, v) }
        Http.call("POST", u("/api/admin/settings"), h(), b)
    }
}
