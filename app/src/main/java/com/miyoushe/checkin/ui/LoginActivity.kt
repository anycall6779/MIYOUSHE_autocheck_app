package com.miyoushe.checkin.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.webkit.*
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.miyoushe.checkin.R
import com.miyoushe.checkin.data.Account
import com.miyoushe.checkin.data.AccountManager
import com.miyoushe.checkin.data.PrefsManager
import com.miyoushe.checkin.util.Constants
import com.miyoushe.checkin.util.CookieManager

/**
 * WebView 기반 米游社 로그인 화면
 * 로그인 후 쿠키를 자동 캡처합니다
 * PC/모바일 전환 지원
 * 중복 계정 생성 방지
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private lateinit var accountManager: AccountManager
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnTogglePcMode: MaterialButton
    private lateinit var tvLoginHint: TextView

    private var isPcMode = false
    private var accountId: String? = null  // 업데이트할 계정 ID (null이면 새 계정)
    private var cookieSaved = false  // 중복 저장 방지 플래그

    companion object {
        private const val MIYOUSHE_URL = "https://www.miyoushe.com/ys"
        private const val LOGIN_CHECK_URL = "miyoushe.com"
        private val REQUIRED_COOKIES = listOf("ltoken_v2", "ltoken", "ltuid_v2", "ltuid", "account_id_v2")

        private const val MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val PC_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        prefs = PrefsManager(this)
        accountManager = AccountManager(this)
        accountId = intent.getStringExtra(Constants.EXTRA_ACCOUNT_ID)

        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        btnTogglePcMode = findViewById(R.id.btnTogglePcMode)
        tvLoginHint = findViewById(R.id.tvLoginHint)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        // PC/모바일 전환 버튼
        btnTogglePcMode.setOnClickListener {
            isPcMode = !isPcMode
            updatePcModeUI()
            applyUserAgent()
            webView.reload()
        }

        setupWebView()

        // ★ 새 계정 등록 시 기존 쿠키를 모두 제거하여 이전 계정 쿠키가 남지 않도록 함
        if (accountId == null) {
            val cm = android.webkit.CookieManager.getInstance()
            cm.removeAllCookies { /* 삭제 완료 후 페이지 로드 */ }
            cm.flush()
        }

        webView.loadUrl(MIYOUSHE_URL)
    }

    private fun updatePcModeUI() {
        if (isPcMode) {
            btnTogglePcMode.text = "📱 모바일"
            tvLoginHint.text = "🖥️ PC 버전 - 이메일 로그인 가능"
        } else {
            btnTogglePcMode.text = "🖥️ PC 버전"
            tvLoginHint.text = getString(R.string.login_subtitle)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyUserAgent() {
        webView.settings.userAgentString = if (isPcMode) PC_UA else MOBILE_UA
        webView.settings.loadWithOverviewMode = !isPcMode
        webView.settings.useWideViewPort = !isPcMode
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = MOBILE_UA
            setSupportMultipleWindows(false)
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
        }

        // 쿠키 매니저 설정
        val cookieManager = android.webkit.CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                progressBar.visibility = View.GONE

                // 페이지 로드 후 쿠키 확인
                url?.let { checkCookies(it) }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                request?.url?.toString()?.let { checkCookies(it) }
                return false
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress < 100) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }
        }
    }

    private fun checkCookies(url: String) {
        // 이미 쿠키 저장 완료된 경우 중복 체크 방지
        if (cookieSaved) return
        if (!url.contains(LOGIN_CHECK_URL)) return

        val cookieManager = android.webkit.CookieManager.getInstance()
        val cookieStr = cookieManager.getCookie(url) ?: return

        // 필수 쿠키가 있는지 확인
        val hasRequired = REQUIRED_COOKIES.any { key ->
            cookieStr.contains("$key=") && !cookieStr.contains("$key=;")
        }

        if (hasRequired && CookieManager.isValid(cookieStr)) {
            // 중복 저장 방지
            cookieSaved = true
            // 쿠키 캡처 성공!
            saveAccountCookie(cookieStr)
            Toast.makeText(this, getString(R.string.msg_cookie_saved), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun saveAccountCookie(cookieStr: String) {
        val newUid = CookieManager.extractUid(CookieManager.parse(cookieStr))

        if (accountId != null) {
            // 기존 계정 업데이트 (명시적으로 지정된 경우)
            val account = accountManager.getAccountById(accountId!!)
            if (account != null) {
                account.cookie = cookieStr
                accountManager.updateAccount(account)
                accountManager.setActiveAccountId(account.id)
            }
        } else {
            // 새 계정 추가 시 - 같은 UID의 기존 계정 확인
            val existingAccount = if (newUid.isNotBlank()) {
                accountManager.findAccountByUid(newUid)
            } else null

            if (existingAccount != null) {
                // 같은 UID의 계정이 이미 있으면 쿠키만 업데이트
                existingAccount.cookie = cookieStr
                accountManager.updateAccount(existingAccount)
                accountManager.setActiveAccountId(existingAccount.id)
            } else {
                // 진짜 새 계정 추가
                val accounts = accountManager.getAccounts()
                val newName = "계정 ${accounts.size + 1}"
                val newAccount = Account(name = newName, cookie = cookieStr)
                accountManager.addAccount(newAccount)
                accountManager.setActiveAccountId(newAccount.id)
            }
        }
        // 레거시 호환성
        prefs.cookie = cookieStr
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
