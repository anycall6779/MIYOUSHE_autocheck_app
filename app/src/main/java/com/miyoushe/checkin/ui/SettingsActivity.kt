package com.miyoushe.checkin.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch
import com.miyoushe.checkin.R
import com.miyoushe.checkin.data.AccountManager
import com.miyoushe.checkin.data.PrefsManager
import com.miyoushe.checkin.util.Constants
import com.miyoushe.checkin.util.CookieManager
import com.miyoushe.checkin.worker.CheckinWorker

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private lateinit var accountManager: AccountManager
    private lateinit var tvCookieStatus: TextView
    private lateinit var btnSetTime: Button
    private lateinit var scrollView: ScrollView
    private lateinit var switchAutoCheckinSettings: MaterialSwitch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = PrefsManager(this)
        accountManager = AccountManager(this)
        tvCookieStatus = findViewById(R.id.tvCookieStatus)
        btnSetTime = findViewById(R.id.btnSetTime)
        scrollView = findViewById(R.id.settingsScrollView)
        switchAutoCheckinSettings = findViewById(R.id.switchAutoCheckinSettings)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        // Re-login (현재 활성 계정)
        findViewById<Button>(R.id.btnRelogin).setOnClickListener {
            val activeAccount = accountManager.getActiveAccount()
            val intent = Intent(this, LoginActivity::class.java)
            if (activeAccount != null) {
                intent.putExtra(Constants.EXTRA_ACCOUNT_ID, activeAccount.id)
            }
            startActivity(intent)
        }

        // Logout (현재 활성 계정)
        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            val activeAccount = accountManager.getActiveAccount()
            val accountName = activeAccount?.getDisplayName() ?: "현재 계정"
            AlertDialog.Builder(this)
                .setTitle("로그아웃")
                .setMessage("'$accountName'의 쿠키를 삭제하시겠습니까?")
                .setPositiveButton("로그아웃") { _, _ ->
                    if (activeAccount != null) {
                        activeAccount.cookie = ""
                        accountManager.updateAccount(activeAccount)
                    }
                    prefs.cookie = ""
                    updateCookieStatus()
                    Toast.makeText(this, "로그아웃 완료", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("취소", null)
                .show()
        }

        // Auto checkin toggle in settings
        switchAutoCheckinSettings.setOnCheckedChangeListener(null)
        switchAutoCheckinSettings.isChecked = prefs.autoCheckin
        switchAutoCheckinSettings.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoCheckin = isChecked
            if (isChecked) {
                CheckinWorker.schedule(this, prefs.checkTimeHour, prefs.checkTimeMinute)
                val timeStr = String.format("%02d:%02d", prefs.checkTimeHour, prefs.checkTimeMinute)
                Toast.makeText(this, "매일 $timeStr 에 자동 출석 ON ✅", Toast.LENGTH_SHORT).show()
            } else {
                CheckinWorker.cancel(this)
                Toast.makeText(this, "자동 출석 OFF", Toast.LENGTH_SHORT).show()
            }
        }

        // Time picker
        btnSetTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    prefs.checkTimeHour = hourOfDay
                    prefs.checkTimeMinute = minute
                    updateTimeDisplay()
                    // 자동 출석이 켜져있으면 재스케줄
                    if (prefs.autoCheckin) {
                        CheckinWorker.schedule(this, hourOfDay, minute)
                        Toast.makeText(this, "출석 시간이 변경되었습니다", Toast.LENGTH_SHORT).show()
                    }
                },
                prefs.checkTimeHour,
                prefs.checkTimeMinute,
                true
            ).show()
        }

        updateCookieStatus()
        updateTimeDisplay()

        // 메인에서 자동 출석 카드를 눌렀을 때 → 자동 출석 시간 카드로 스크롤
        if (intent.getBooleanExtra(Constants.EXTRA_SCROLL_TO_AUTO_CHECKIN, false)) {
            val cardAutoTime = findViewById<android.view.View>(R.id.cardAutoCheckinTime)
            cardAutoTime.post {
                scrollView.smoothScrollTo(0, cardAutoTime.top)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateCookieStatus()
        switchAutoCheckinSettings.setOnCheckedChangeListener(null)
        switchAutoCheckinSettings.isChecked = prefs.autoCheckin
        switchAutoCheckinSettings.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoCheckin = isChecked
            if (isChecked) {
                CheckinWorker.schedule(this, prefs.checkTimeHour, prefs.checkTimeMinute)
            } else {
                CheckinWorker.cancel(this)
            }
        }
    }

    private fun updateCookieStatus() {
        val activeAccount = accountManager.getActiveAccount()
        val loggedInCount = accountManager.getLoggedInAccounts().size
        val totalCount = accountManager.getAccounts().size

        if (activeAccount != null && activeAccount.isLoggedIn()) {
            val uid = CookieManager.extractUid(CookieManager.parse(activeAccount.cookie))
            tvCookieStatus.text = "✅ ${activeAccount.name} 로그인됨 (UID: $uid)\n📊 전체: ${loggedInCount}/${totalCount}개 계정 로그인"
            tvCookieStatus.setTextColor(getColor(R.color.colorSuccess))
        } else if (loggedInCount > 0) {
            tvCookieStatus.text = "⚠️ 현재 계정 미로그인\n📊 전체: ${loggedInCount}/${totalCount}개 계정 로그인"
            tvCookieStatus.setTextColor(getColor(R.color.colorWarning))
        } else {
            tvCookieStatus.text = "❌ 로그인되지 않음"
            tvCookieStatus.setTextColor(getColor(R.color.colorError))
        }
    }

    private fun updateTimeDisplay() {
        val timeStr = String.format("%02d:%02d", prefs.checkTimeHour, prefs.checkTimeMinute)
        btnSetTime.text = timeStr
    }
}
