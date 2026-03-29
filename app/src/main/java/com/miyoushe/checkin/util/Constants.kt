package com.miyoushe.checkin.util

/**
 * 米游社 API 상수 및 게임 정의
 */
object Constants {

    // ─── API 엔드포인트 ──────────────────────────────────────────
    const val SIGN_URL = "https://api-takumi.mihoyo.com/event/luna/sign"
    const val SIGN_INFO_URL = "https://api-takumi.mihoyo.com/event/luna/info"
    const val SIGN_HOME_URL = "https://api-takumi.mihoyo.com/event/luna/home"
    const val ROLE_URL = "https://api-takumi.mihoyo.com/binding/api/getUserGameRolesByCookie"

    // ─── DS 생성 설정 ──────────────────────────────────────────
    const val APP_VERSION = "2.75.1"
    const val CLIENT_TYPE = "5"
    const val SALT = "YVEIkzDFNHLeKXLxzqCA9TzxCpWwbIbk"

    // ─── SharedPreferences 키 ──────────────────────────────────
    const val PREF_NAME = "miyoushe_checkin_prefs"
    const val PREF_COOKIE = "cookie"
    const val PREF_CHECK_TIME_HOUR = "check_time_hour"
    const val PREF_CHECK_TIME_MINUTE = "check_time_minute"
    const val PREF_AUTO_CHECKIN = "auto_checkin"
    const val PREF_RETRY_COUNT = "retry_count"
    const val PREF_DEVICE_ID = "device_id"
    const val PREF_LOGS = "checkin_logs"

    // ─── 다중 계정 키 ──────────────────────────────────────────
    const val PREF_ACCOUNTS = "accounts_json"
    const val PREF_ACTIVE_ACCOUNT_ID = "active_account_id"
    const val PREF_MIGRATED = "migrated_to_multi_account"
    const val MAX_ACCOUNTS = 10
    const val EXTRA_ACCOUNT_ID = "extra_account_id"
    const val EXTRA_SCROLL_TO_AUTO_CHECKIN = "extra_scroll_to_auto_checkin"

    // ─── 알림 ──────────────────────────────────────────────────
    const val NOTIFICATION_CHANNEL_ID = "miyoushe_checkin_channel"
    const val NOTIFICATION_CHANNEL_NAME = "출석체크 알림"
    const val NOTIFICATION_ID = 1001
    const val NOTIFICATION_ID_MANUAL = 1002
    const val WORKER_TAG = "miyoushe_daily_checkin"

    // ─── 게임 정의 ──────────────────────────────────────────────
    data class GameInfo(
        val key: String,
        val name: String,
        val nameCn: String,
        val actId: String,
        val gameBiz: String,
        val icon: String,
        val gradientStart: Long,
        val gradientEnd: Long
    )

    val GAMES = listOf(
        GameInfo(
            key = "honkai_starrail",
            name = "붕괴: 스타레일",
            nameCn = "崩坏：星穹铁道",
            actId = "e202304121516551",
            gameBiz = "hkrpg_cn",
            icon = "🚄",
            gradientStart = 0xFF4B6CB7,
            gradientEnd = 0xFF182848
        ),
        GameInfo(
            key = "genshin_impact",
            name = "원신",
            nameCn = "原神",
            actId = "e202311201442471",
            gameBiz = "hk4e_cn",
            icon = "🌟",
            gradientStart = 0xFFFFB347,
            gradientEnd = 0xFFFF6B35
        ),
        GameInfo(
            key = "zenless_zone_zero",
            name = "젠레스 존 제로",
            nameCn = "绝区零",
            actId = "e202406242138391",
            gameBiz = "nap_cn",
            icon = "📺",
            gradientStart = 0xFF00D2FF,
            gradientEnd = 0xFF3A7BD5
        ),
        GameInfo(
            key = "honkai_impact_3rd",
            name = "붕괴3rd",
            nameCn = "崩坏3",
            actId = "e202306201626331",
            gameBiz = "bh3_cn",
            icon = "⚡",
            gradientStart = 0xFFE040FB,
            gradientEnd = 0xFF7C4DFF
        ),
        GameInfo(
            key = "honkai_gakuen2",
            name = "붕괴학원2",
            nameCn = "崩坏学园2",
            actId = "e202203291431091",
            gameBiz = "bh2_cn",
            icon = "🎓",
            gradientStart = 0xFFFF5252,
            gradientEnd = 0xFFFF1744
        ),
        GameInfo(
            key = "tears_of_themis",
            name = "미해결 사건부",
            nameCn = "未定事件簿",
            actId = "e202202251749321",
            gameBiz = "nxx_cn",
            icon = "🔍",
            gradientStart = 0xFF69F0AE,
            gradientEnd = 0xFF00E676
        )
    )

    fun getGameByKey(key: String): GameInfo? = GAMES.find { it.key == key }
}
