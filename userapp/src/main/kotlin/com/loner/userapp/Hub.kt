package com.loner.userapp

import android.os.Build
import com.loner.common.ApiException
import com.loner.common.Http
import org.json.JSONObject

/** Talks to LONER HUB (the server you run). Only what the privacy screen lists is sent. */
object Hub {
    private val base get() = BuildConfig.HUB_URL
    val configured get() = base.isNotBlank()

    private fun auth() = mapOf("X-Device-Id" to Prefs.deviceId, "Authorization" to "Bearer ${Prefs.token}")

    private suspend fun ensureRegistered() {
        if (Prefs.token.isNotBlank()) return
        val body = JSONObject()
            .put("deviceId", Prefs.deviceId)
            .put("model", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android", Build.VERSION.RELEASE)
            .put("appVersion", BuildConfig.VERSION_NAME)
        try {
            Prefs.token = Http.call("POST", "$base/api/register", body = body).getString("token")
        } catch (e: ApiException) {
            if (e.code != 409) throw e   // 409 = registered before, but the token on this phone was lost
            throw ApiException(409, "This device was registered before. Ask the owner to reset it.")
        }
    }

    /** Called about once a minute and when the app opens. */
    suspend fun heartbeat(batteryOk: Boolean) {
        if (!configured) return
        ensureRegistered()
        val body = JSONObject()
            .put("model", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android", Build.VERSION.RELEASE)
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("number", Prefs.number)
            .put("status", BotRuntime.status.value)
            .put("botUptime", BotRuntime.uptimeSeconds())
            .put("batteryOk", batteryOk)
        val r = Http.call("POST", "$base/api/heartbeat", auth(), body)
        BotRuntime.announcement.value = r.optString("announcement", "")
        BotRuntime.blocked.value = !r.optBoolean("allowed", true)
        val latest = r.optString("latestVersion", "")
        BotRuntime.updateNote.value =
            if (latest.isNotBlank() && (latest.toIntOrNull() ?: 0) > BuildConfig.VERSION_CODE)
                "A new version is available. " + r.optString("updateUrl", "")
            else ""
    }

    suspend fun sendReport(message: String, contact: String, logTail: String) {
        ensureRegistered()
        Http.call("POST", "$base/api/reports", auth(),
            JSONObject().put("message", message).put("contact", contact).put("logTail", logTail))
    }

    data class MyReport(val id: Int, val message: String, val status: String, val reply: String)

    suspend fun myReports(): List<MyReport> {
        ensureRegistered()
        val arr = Http.call("GET", "$base/api/reports/mine", auth()).getJSONArray("reports")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            MyReport(o.getInt("id"), o.optString("message"), o.optString("status"), o.optString("reply", "").let { s -> if (s == "null") "" else s })
        }
    }
}
