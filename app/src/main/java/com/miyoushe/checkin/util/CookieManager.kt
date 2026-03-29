package com.miyoushe.checkin.util

/**
 * 쿠키 문자열 파싱 및 관리
 */
object CookieManager {

    fun parse(cookieStr: String): Map<String, String> {
        if (cookieStr.isBlank()) return emptyMap()
        return cookieStr.split(";")
            .mapNotNull { item ->
                val trimmed = item.trim()
                val idx = trimmed.indexOf('=')
                if (idx > 0) {
                    val key = trimmed.substring(0, idx).trim()
                    val value = trimmed.substring(idx + 1).trim()
                    key to value
                } else null
            }
            .toMap()
    }

    fun extractUid(cookieDict: Map<String, String>): String {
        val keys = listOf("ltuid_v2", "ltuid", "account_id_v2", "account_id", "stuid")
        for (key in keys) {
            val value = cookieDict[key]
            if (!value.isNullOrBlank()) return value
        }
        return ""
    }

    fun isValid(cookieStr: String): Boolean {
        val dict = parse(cookieStr)
        val hasToken = dict.containsKey("ltoken_v2") || dict.containsKey("ltoken")
        val hasUid = extractUid(dict).isNotBlank()
        return hasToken && hasUid
    }
}
