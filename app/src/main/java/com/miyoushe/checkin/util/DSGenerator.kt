package com.miyoushe.checkin.util

import java.security.MessageDigest
import kotlin.random.Random

/**
 * 米游社 DS (Dynamic Secret) 서명 생성기
 * Python의 generate_ds()를 Kotlin으로 변환
 */
object DSGenerator {

    private const val CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"

    fun generate(
        salt: String = Constants.SALT,
        body: String = "",
        query: String = ""
    ): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = buildString {
            repeat(6) {
                append(CHARS[Random.nextInt(CHARS.length)])
            }
        }
        val text = "salt=$salt&t=$t&r=$r&b=$body&q=$query"
        val c = md5(text)
        return "$t,$r,$c"
    }

    private fun md5(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
