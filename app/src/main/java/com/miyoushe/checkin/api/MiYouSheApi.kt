package com.miyoushe.checkin.api

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.miyoushe.checkin.api.models.*
import com.miyoushe.checkin.util.Constants
import com.miyoushe.checkin.util.DSGenerator
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 米游社 API 클라이언트 (Kotlin 버전)
 * Python의 MiYouSheClient를 OkHttp로 구현
 */
class MiYouSheApi(
    private val cookie: String,
    private val deviceId: String
) {
    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun buildHeaders(body: String = "", query: String = ""): Map<String, String> {
        return mapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Cookie" to cookie,
            "Content-Type" to "application/json;charset=UTF-8",
            "Origin" to "https://act.mihoyo.com",
            "Referer" to "https://act.mihoyo.com/",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 miHoYoBBS/${Constants.APP_VERSION}",
            "x-rpc-app_version" to Constants.APP_VERSION,
            "x-rpc-client_type" to Constants.CLIENT_TYPE,
            "x-rpc-device_id" to deviceId,
            "x-rpc-platform" to "android",
            "x-rpc-sys_version" to "13",
            "x-rpc-channel" to "miyousheluodi",
            "x-rpc-device_model" to "Pixel 7",
            "x-rpc-device_name" to "Pixel",
            "DS" to DSGenerator.generate(body = body, query = query)
        )
    }

    private fun executeGet(url: String, params: Map<String, String> = emptyMap()): String {
        val queryStr = if (params.isNotEmpty()) {
            params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        } else ""

        val fullUrl = if (queryStr.isNotEmpty()) "$url?$queryStr" else url
        val headers = buildHeaders(query = queryStr)

        val requestBuilder = Request.Builder().url(fullUrl).get()
        headers.forEach { (k, v) -> requestBuilder.addHeader(k, v) }

        val response = client.newCall(requestBuilder.build()).execute()
        return response.body?.string() ?: "{\"retcode\": -1, \"message\": \"empty response\"}"
    }

    private fun executePost(url: String, payload: Map<String, Any> = emptyMap()): String {
        val bodyStr = gson.toJson(payload)
        val headers = buildHeaders(body = bodyStr)

        val requestBody = bodyStr.toRequestBody(jsonMediaType)
        val requestBuilder = Request.Builder().url(url).post(requestBody)
        headers.forEach { (k, v) -> requestBuilder.addHeader(k, v) }

        val response = client.newCall(requestBuilder.build()).execute()
        return response.body?.string() ?: "{\"retcode\": -1, \"message\": \"empty response\"}"
    }

    // ─── 게임 역할(캐릭터) 조회 ──────────────────────────────────
    fun getGameRoles(gameBiz: String): List<GameRole> {
        return try {
            val json = executeGet(Constants.ROLE_URL, mapOf("game_biz" to gameBiz))
            val type = object : TypeToken<ApiResponse<GameRoleList>>() {}.type
            val resp: ApiResponse<GameRoleList> = gson.fromJson(json, type)
            if (resp.retcode == 0) resp.data?.list ?: emptyList() else emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ─── 출석 정보 조회 ──────────────────────────────────────────
    fun getSignInfo(actId: String, region: String = "", uid: String = ""): ApiResponse<SignInfo> {
        return try {
            val params = mutableMapOf(
                "act_id" to actId,
                "lang" to "zh-cn"
            )
            if (region.isNotBlank()) params["region"] = region
            if (uid.isNotBlank()) params["uid"] = uid

            val json = executeGet(Constants.SIGN_INFO_URL, params)
            val type = object : TypeToken<ApiResponse<SignInfo>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            ApiResponse(retcode = -1, message = e.message ?: "unknown error")
        }
    }

    // ─── 보상 목록 조회 ──────────────────────────────────────────
    fun getRewards(actId: String): ApiResponse<SignHome> {
        return try {
            val params = mapOf(
                "act_id" to actId,
                "lang" to "zh-cn"
            )
            val json = executeGet(Constants.SIGN_HOME_URL, params)
            val type = object : TypeToken<ApiResponse<SignHome>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            ApiResponse(retcode = -1, message = e.message ?: "unknown error")
        }
    }

    // ─── 출석 수행 ──────────────────────────────────────────────
    fun sign(actId: String, region: String = "", uid: String = ""): ApiResponse<SignResult> {
        return try {
            val payload = mutableMapOf<String, Any>(
                "act_id" to actId,
                "lang" to "zh-cn"
            )
            if (region.isNotBlank()) payload["region"] = region
            if (uid.isNotBlank()) payload["uid"] = uid

            val json = executePost(Constants.SIGN_URL, payload)
            val type = object : TypeToken<ApiResponse<SignResult>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            ApiResponse(retcode = -1, message = e.message ?: "unknown error")
        }
    }

    // ─── 전체 출석 (모든 게임) ──────────────────────────────────
    fun runCheckinAll(
        enabledGames: Set<String>,
        onProgress: ((CheckinResult) -> Unit)? = null
    ): List<CheckinResult> {
        val results = mutableListOf<CheckinResult>()

        for (game in Constants.GAMES) {
            if (game.key !in enabledGames) continue

            // 1. 역할 조회
            val roles = getGameRoles(game.gameBiz)
            if (roles.isEmpty()) {
                val result = CheckinResult(
                    gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                    status = CheckinStatus.NO_ROLE, message = "캐릭터 없음"
                )
                results.add(result)
                onProgress?.invoke(result)
                continue
            }

            // 2. 각 역할별 출석
            for (role in roles) {
                // 출석 상태 확인
                val infoResp = getSignInfo(game.actId, role.region, role.gameUid)
                if (infoResp.retcode == 0 && infoResp.data?.isSign == true) {
                    val result = CheckinResult(
                        gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                        roleNickname = role.nickname, roleUid = role.gameUid,
                        roleLevel = role.level, regionName = role.regionName,
                        status = CheckinStatus.ALREADY_SIGNED,
                        totalSignDay = infoResp.data.totalSignDay,
                        message = "이미 출석 완료"
                    )
                    results.add(result)
                    onProgress?.invoke(result)
                    Thread.sleep(2000)
                    continue
                }

                // 출석 시도
                Thread.sleep((2000..5000).random().toLong())
                val signResp = sign(game.actId, role.region, role.gameUid)
                val retcode = signResp.retcode

                val result = when {
                    retcode == 0 -> {
                        // 보상 확인
                        var rewardName = ""
                        var rewardCnt = 0
                        var totalDays = 0
                        try {
                            val rewards = getRewards(game.actId)
                            val newInfo = getSignInfo(game.actId, role.region, role.gameUid)
                            totalDays = newInfo.data?.totalSignDay ?: 0
                            val awards = rewards.data?.awards ?: emptyList()
                            if (awards.isNotEmpty() && totalDays in 1..awards.size) {
                                val todayReward = awards[totalDays - 1]
                                rewardName = todayReward.name
                                rewardCnt = todayReward.cnt
                            }
                        } catch (_: Exception) {}
                        CheckinResult(
                            gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                            roleNickname = role.nickname, roleUid = role.gameUid,
                            roleLevel = role.level, regionName = role.regionName,
                            status = CheckinStatus.SUCCESS,
                            rewardName = rewardName, rewardCount = rewardCnt,
                            totalSignDay = totalDays, message = "출석 성공!"
                        )
                    }
                    retcode == -5003 -> CheckinResult(
                        gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                        roleNickname = role.nickname, roleUid = role.gameUid,
                        roleLevel = role.level, regionName = role.regionName,
                        status = CheckinStatus.ALREADY_SIGNED, message = "이미 출석 완료"
                    )
                    retcode == -1035 || signResp.message.contains("验证码") -> CheckinResult(
                        gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                        roleNickname = role.nickname, roleUid = role.gameUid,
                        roleLevel = role.level, regionName = role.regionName,
                        status = CheckinStatus.CAPTCHA, message = "캡차 감지 - 수동 출석 필요"
                    )
                    retcode == -10001 -> {
                        val r = CheckinResult(
                            gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                            roleNickname = role.nickname, roleUid = role.gameUid,
                            status = CheckinStatus.COOKIE_EXPIRED, message = "쿠키 만료"
                        )
                        results.add(r)
                        onProgress?.invoke(r)
                        return results // 쿠키 만료 시 즉시 종료
                    }
                    retcode == -500007 -> {
                        val r = CheckinResult(
                            gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                            roleNickname = role.nickname, roleUid = role.gameUid,
                            status = CheckinStatus.MAINTENANCE,
                            message = signResp.message.ifBlank { "서버 점검 중" }
                        )
                        results.add(r)
                        onProgress?.invoke(r)
                        break // 이 게임의 나머지 캐릭터 스킵
                    }
                    retcode in listOf(-500001, -500004) -> {
                        val r = CheckinResult(
                            gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                            status = CheckinStatus.INACTIVE,
                            message = signResp.message.ifBlank { "활동 미시작/종료" }
                        )
                        results.add(r)
                        onProgress?.invoke(r)
                        break
                    }
                    else -> CheckinResult(
                        gameKey = game.key, gameName = game.name, gameIcon = game.icon,
                        roleNickname = role.nickname, roleUid = role.gameUid,
                        roleLevel = role.level, regionName = role.regionName,
                        status = CheckinStatus.FAILED,
                        message = "${signResp.message} (code: $retcode)"
                    )
                }

                results.add(result)
                onProgress?.invoke(result)
                Thread.sleep((3000..6000).random().toLong())
            }
        }
        return results
    }
}
