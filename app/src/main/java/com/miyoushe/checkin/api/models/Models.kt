package com.miyoushe.checkin.api.models

import com.google.gson.annotations.SerializedName

/**
 * 米游社 API 응답 모델 클래스들
 */

// ─── 공통 응답 래퍼 ──────────────────────────────────────────
data class ApiResponse<T>(
    @SerializedName("retcode") val retcode: Int = -1,
    @SerializedName("message") val message: String = "",
    @SerializedName("data") val data: T? = null
)

// ─── 게임 역할 (캐릭터) ──────────────────────────────────────
data class GameRoleList(
    @SerializedName("list") val list: List<GameRole> = emptyList()
)

data class GameRole(
    @SerializedName("game_biz") val gameBiz: String = "",
    @SerializedName("region") val region: String = "",
    @SerializedName("game_uid") val gameUid: String = "",
    @SerializedName("nickname") val nickname: String = "",
    @SerializedName("level") val level: Int = 0,
    @SerializedName("is_chosen") val isChosen: Boolean = false,
    @SerializedName("region_name") val regionName: String = "",
    @SerializedName("is_official") val isOfficial: Boolean = false
)

// ─── 출석 정보 ──────────────────────────────────────────────
data class SignInfo(
    @SerializedName("total_sign_day") val totalSignDay: Int = 0,
    @SerializedName("today") val today: String = "",
    @SerializedName("is_sign") val isSign: Boolean = false,
    @SerializedName("first_bind") val firstBind: Boolean = false,
    @SerializedName("is_sub") val isSub: Boolean = false,
    @SerializedName("sign_cnt_missed") val signCntMissed: Int = 0
)

// ─── 보상 목록 ──────────────────────────────────────────────
data class SignHome(
    @SerializedName("month") val month: Int = 0,
    @SerializedName("awards") val awards: List<Award> = emptyList()
)

data class Award(
    @SerializedName("icon") val icon: String = "",
    @SerializedName("name") val name: String = "",
    @SerializedName("cnt") val cnt: Int = 0
)

// ─── 출석 결과 ──────────────────────────────────────────────
data class SignResult(
    @SerializedName("code") val code: String? = null
)

// ─── 앱 내부용 결과 ──────────────────────────────────────────
data class CheckinResult(
    val gameKey: String,
    val gameName: String,
    val gameIcon: String,
    val roleNickname: String = "",
    val roleUid: String = "",
    val roleLevel: Int = 0,
    val regionName: String = "",
    val status: CheckinStatus,
    val rewardName: String = "",
    val rewardCount: Int = 0,
    val totalSignDay: Int = 0,
    val message: String = ""
)

enum class CheckinStatus {
    SUCCESS,          // 출석 성공
    ALREADY_SIGNED,   // 이미 출석 완료
    NO_ROLE,          // 캐릭터 없음
    CAPTCHA,          // 캡차 감지
    MAINTENANCE,      // 서버 점검
    COOKIE_EXPIRED,   // 쿠키 만료
    INACTIVE,         // 활동 미시작/종료
    FAILED            // 기타 실패
}
