package com.miyoushe.checkin.data

import android.content.Context
import android.content.SharedPreferences
import com.miyoushe.checkin.util.Constants
import java.util.UUID

/**
 * SharedPreferences를 통한 앱 설정 관리
 * 다중 계정 지원 - 공통 설정 관리
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        Constants.PREF_NAME, Context.MODE_PRIVATE
    )

    // ─── 레거시 쿠키 (마이그레이션 용) ──────────────────────────
    var cookie: String
        get() = prefs.getString(Constants.PREF_COOKIE, "") ?: ""
        set(value) = prefs.edit().putString(Constants.PREF_COOKIE, value).apply()

    // ─── 자동 출석 (전역 설정) ──────────────────────────────────
    var autoCheckin: Boolean
        get() = prefs.getBoolean(Constants.PREF_AUTO_CHECKIN, false)
        set(value) = prefs.edit().putBoolean(Constants.PREF_AUTO_CHECKIN, value).apply()

    var checkTimeHour: Int
        get() = prefs.getInt(Constants.PREF_CHECK_TIME_HOUR, 0)
        set(value) = prefs.edit().putInt(Constants.PREF_CHECK_TIME_HOUR, value).apply()

    var checkTimeMinute: Int
        get() = prefs.getInt(Constants.PREF_CHECK_TIME_MINUTE, 10)
        set(value) = prefs.edit().putInt(Constants.PREF_CHECK_TIME_MINUTE, value).apply()

    var retryCount: Int
        get() = prefs.getInt(Constants.PREF_RETRY_COUNT, 3)
        set(value) = prefs.edit().putInt(Constants.PREF_RETRY_COUNT, value).apply()

    // ─── 디바이스 ID (레거시) ──────────────────────────────────
    val deviceId: String
        get() {
            val existing = prefs.getString(Constants.PREF_DEVICE_ID, null)
            if (existing != null) return existing
            val newId = UUID.randomUUID().toString()
            prefs.edit().putString(Constants.PREF_DEVICE_ID, newId).apply()
            return newId
        }

    // ─── 레거시 게임 활성화 상태 (마이그레이션 용) ──────────────
    fun isGameEnabled(gameKey: String): Boolean {
        return prefs.getBoolean("game_$gameKey", true)
    }

    fun setGameEnabled(gameKey: String, enabled: Boolean) {
        prefs.edit().putBoolean("game_$gameKey", enabled).apply()
    }

    // ─── 로그 관리 ──────────────────────────────────────────────
    fun addLog(log: String) {
        val logs = getLogs().toMutableList()
        logs.add(0, log)
        // 최대 200개 유지
        if (logs.size > 200) {
            while (logs.size > 200) logs.removeAt(logs.size - 1)
        }
        prefs.edit().putString(Constants.PREF_LOGS, logs.joinToString("\n")).apply()
    }

    fun getLogs(): List<String> {
        val raw = prefs.getString(Constants.PREF_LOGS, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").filter { it.isNotBlank() }
    }

    fun clearLogs() {
        prefs.edit().putString(Constants.PREF_LOGS, "").apply()
    }
}
