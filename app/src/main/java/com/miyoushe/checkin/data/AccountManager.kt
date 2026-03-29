package com.miyoushe.checkin.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.miyoushe.checkin.util.Constants
import com.miyoushe.checkin.util.CookieManager
import java.util.UUID

/**
 * 다중 계정 데이터 모델
 */
data class Account(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var cookie: String = "",
    var deviceId: String = UUID.randomUUID().toString(),
    var enabledGames: MutableMap<String, Boolean> = mutableMapOf()
) {
    fun getDisplayName(): String {
        if (name.isNotBlank()) return name
        val uid = CookieManager.extractUid(CookieManager.parse(cookie))
        return if (uid.isNotBlank()) "UID: $uid" else "미로그인"
    }

    fun isLoggedIn(): Boolean = CookieManager.isValid(cookie)

    fun getUid(): String = CookieManager.extractUid(CookieManager.parse(cookie))
}

/**
 * 다중 계정 관리자
 * JSON 배열로 SharedPreferences에 저장
 * 중복 계정 방지 로직 포함
 */
class AccountManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        Constants.PREF_NAME, Context.MODE_PRIVATE
    )
    private val gson = Gson()

    init {
        migrateIfNeeded()
        cleanupDuplicateAccounts()
    }

    // ─── 마이그레이션 (기존 단일 계정 → 다중 계정) ──────────────
    private fun migrateIfNeeded() {
        if (prefs.getBoolean(Constants.PREF_MIGRATED, false)) return

        val existingCookie = prefs.getString(Constants.PREF_COOKIE, "") ?: ""
        val existingDeviceId = prefs.getString(Constants.PREF_DEVICE_ID, null)

        if (existingCookie.isNotBlank() && CookieManager.isValid(existingCookie)) {
            // 기존 계정이 이미 있는지 확인
            val existingAccounts = getAccountsRaw()
            if (existingAccounts.isEmpty()) {
                val account = Account(
                    name = "계정 1",
                    cookie = existingCookie,
                    deviceId = existingDeviceId ?: UUID.randomUUID().toString()
                )
                // 기존 게임 활성화 상태 마이그레이션
                for (game in Constants.GAMES) {
                    account.enabledGames[game.key] = prefs.getBoolean("game_${game.key}", true)
                }

                val accounts = mutableListOf(account)
                saveAccounts(accounts)
                setActiveAccountId(account.id)
            }
        }

        prefs.edit().putBoolean(Constants.PREF_MIGRATED, true).apply()
    }

    // ─── 중복 계정 정리 ──────────────────────────────────────────
    private fun cleanupDuplicateAccounts() {
        val accounts = getAccountsRaw().toMutableList()
        if (accounts.size <= 1) return

        val seenUids = mutableSetOf<String>()
        val cleaned = mutableListOf<Account>()

        for (account in accounts) {
            val uid = account.getUid()
            if (uid.isBlank()) {
                // 로그인되지 않은 계정은 하나만 유지
                if (!seenUids.contains("__NOT_LOGGED_IN__")) {
                    seenUids.add("__NOT_LOGGED_IN__")
                    cleaned.add(account)
                }
            } else if (!seenUids.contains(uid)) {
                seenUids.add(uid)
                cleaned.add(account)
            }
            // 중복 UID 계정은 제거됨
        }

        if (cleaned.size != accounts.size) {
            saveAccounts(cleaned)
            // 활성 계정이 삭제되었다면 첫 번째로 전환
            val activeId = getActiveAccountId()
            if (cleaned.none { it.id == activeId }) {
                setActiveAccountId(cleaned.firstOrNull()?.id ?: "")
            }
        }
    }

    // ─── 계정 목록 (Raw - migration 없이) ────────────────────────
    private fun getAccountsRaw(): List<Account> {
        val json = prefs.getString(Constants.PREF_ACCOUNTS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<Account>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ─── 계정 목록 ──────────────────────────────────────────────
    fun getAccounts(): List<Account> {
        return getAccountsRaw()
    }

    private fun saveAccounts(accounts: List<Account>) {
        prefs.edit().putString(Constants.PREF_ACCOUNTS, gson.toJson(accounts)).apply()
    }

    // ─── 활성 계정 ──────────────────────────────────────────────
    fun getActiveAccountId(): String {
        return prefs.getString(Constants.PREF_ACTIVE_ACCOUNT_ID, "") ?: ""
    }

    fun setActiveAccountId(id: String) {
        prefs.edit().putString(Constants.PREF_ACTIVE_ACCOUNT_ID, id).apply()
    }

    fun getActiveAccount(): Account? {
        val activeId = getActiveAccountId()
        return getAccounts().find { it.id == activeId }
    }

    // ─── UID로 기존 계정 조회 ──────────────────────────────────
    fun findAccountByUid(uid: String): Account? {
        if (uid.isBlank()) return null
        return getAccounts().find { it.getUid() == uid }
    }

    // ─── 계정 CRUD ──────────────────────────────────────────────
    fun addAccount(account: Account): Boolean {
        val accounts = getAccounts().toMutableList()
        if (accounts.size >= Constants.MAX_ACCOUNTS) return false

        // 같은 UID의 계정이 이미 있는지 확인
        val uid = account.getUid()
        if (uid.isNotBlank()) {
            val existing = accounts.find { it.getUid() == uid }
            if (existing != null) {
                // 기존 계정 쿠키 업데이트
                existing.cookie = account.cookie
                saveAccounts(accounts)
                setActiveAccountId(existing.id)
                return true
            }
        }

        // 기본 게임 활성화 상태
        if (account.enabledGames.isEmpty()) {
            for (game in Constants.GAMES) {
                account.enabledGames[game.key] = true
            }
        }

        accounts.add(account)
        saveAccounts(accounts)

        // 첫 번째 계정이면 자동으로 활성 계정 설정
        if (accounts.size == 1) {
            setActiveAccountId(account.id)
        }
        return true
    }

    fun updateAccount(account: Account) {
        val accounts = getAccounts().toMutableList()
        val idx = accounts.indexOfFirst { it.id == account.id }
        if (idx >= 0) {
            accounts[idx] = account
            saveAccounts(accounts)
        }
    }

    fun removeAccount(accountId: String) {
        val accounts = getAccounts().toMutableList()
        accounts.removeAll { it.id == accountId }
        saveAccounts(accounts)

        // 활성 계정이 삭제되면 다른 계정으로 전환
        if (getActiveAccountId() == accountId) {
            setActiveAccountId(accounts.firstOrNull()?.id ?: "")
        }
    }

    fun getAccountById(id: String): Account? {
        return getAccounts().find { it.id == id }
    }

    // ─── 계정별 게임 활성화 상태 ──────────────────────────────────
    fun isGameEnabled(accountId: String, gameKey: String): Boolean {
        val account = getAccountById(accountId) ?: return true
        return account.enabledGames[gameKey] ?: true
    }

    fun setGameEnabled(accountId: String, gameKey: String, enabled: Boolean) {
        val account = getAccountById(accountId) ?: return
        account.enabledGames[gameKey] = enabled
        updateAccount(account)
    }

    // ─── 로그인된 계정들만 ──────────────────────────────────────
    fun getLoggedInAccounts(): List<Account> {
        return getAccounts().filter { it.isLoggedIn() }
    }
}
