package com.miyoushe.checkin.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.miyoushe.checkin.R
import com.miyoushe.checkin.adapter.GameCardAdapter
import com.miyoushe.checkin.api.MiYouSheApi
import com.miyoushe.checkin.api.models.CheckinResult
import com.miyoushe.checkin.api.models.CheckinStatus
import com.miyoushe.checkin.data.Account
import com.miyoushe.checkin.data.AccountManager
import com.miyoushe.checkin.data.PrefsManager
import com.miyoushe.checkin.util.Constants
import com.miyoushe.checkin.util.CookieManager
import com.miyoushe.checkin.worker.CheckinWorker
import com.miyoushe.checkin.worker.NotificationHelper
import kotlinx.coroutines.*
import android.widget.ImageButton
import androidx.cardview.widget.CardView
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.materialswitch.MaterialSwitch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private lateinit var accountManager: AccountManager
    private lateinit var adapter: GameCardAdapter

    // 출석 중복 실행 방지 플래그
    private var isCheckinRunning = false

    // Views
    private lateinit var tvUserId: TextView
    private lateinit var cardLogin: CardView
    private lateinit var cardAutoCheckin: CardView
    private lateinit var switchAutoCheckin: MaterialSwitch
    private lateinit var tvAutoTime: TextView
    private lateinit var recyclerGames: RecyclerView
    private lateinit var fabCheckin: ExtendedFloatingActionButton
    private lateinit var loadingOverlay: FrameLayout
    private lateinit var tvLoadingText: TextView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var layoutStatus: LinearLayout
    private lateinit var tvStatusText: TextView
    private lateinit var layoutAccountChips: LinearLayout
    private lateinit var cardAccounts: CardView

    private val loginLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshUI()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* No action needed */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        accountManager = AccountManager(this)
        initViews()
        setupGameCards()
        requestNotificationPermission()
        requestBatteryOptimizationExemption()
        refreshUI()
    }

    override fun onResume() {
        super.onResume()
        refreshUI()
    }

    private fun initViews() {
        tvUserId = findViewById(R.id.tvUserId)
        cardLogin = findViewById(R.id.cardLogin)
        cardAutoCheckin = findViewById(R.id.cardAutoCheckin)
        switchAutoCheckin = findViewById(R.id.switchAutoCheckin)
        tvAutoTime = findViewById(R.id.tvAutoTime)
        recyclerGames = findViewById(R.id.recyclerGames)
        fabCheckin = findViewById(R.id.fabCheckin)
        loadingOverlay = findViewById(R.id.loadingOverlay)
        tvLoadingText = findViewById(R.id.tvLoadingText)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        layoutStatus = findViewById(R.id.layoutStatus)
        tvStatusText = findViewById(R.id.tvStatusText)
        layoutAccountChips = findViewById(R.id.layoutAccountChips)
        cardAccounts = findViewById(R.id.cardAccounts)

        // Login button
        findViewById<View>(R.id.btnLogin).setOnClickListener {
            loginLauncher.launch(Intent(this, LoginActivity::class.java))
        }

        // Add account button
        findViewById<MaterialButton>(R.id.btnAddAccount).setOnClickListener {
            val accounts = accountManager.getAccounts()
            if (accounts.size >= Constants.MAX_ACCOUNTS) {
                Toast.makeText(this, "최대 ${Constants.MAX_ACCOUNTS}개의 계정까지 추가할 수 있습니다", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            // 새 계정 추가를 위해 로그인 화면 열기 (accountId 없이)
            loginLauncher.launch(Intent(this, LoginActivity::class.java))
        }

        // Settings button
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Logs button
        findViewById<ImageButton>(R.id.btnLogs).setOnClickListener {
            startActivity(Intent(this, LogActivity::class.java))
        }

        // FAB - Check-in now (all accounts)
        fabCheckin.setOnClickListener {
            if (!isCheckinRunning) {
                runCheckinAllAccounts()
            } else {
                Toast.makeText(this, "출석체크가 진행 중입니다...", Toast.LENGTH_SHORT).show()
            }
        }

        // Auto check-in card 클릭 → 설정의 자동출석 섹션으로 이동
        cardAutoCheckin.setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java)
            intent.putExtra(Constants.EXTRA_SCROLL_TO_AUTO_CHECKIN, true)
            startActivity(intent)
        }

        // Swipe refresh
        swipeRefresh.setOnRefreshListener {
            adapter.clearResults()
            swipeRefresh.isRefreshing = false
        }
        swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.colorPrimary),
            ContextCompat.getColor(this, R.color.colorSecondary)
        )
    }

    private fun setupGameCards() {
        val activeAccount = accountManager.getActiveAccount()
        val enabledStates = mutableMapOf<String, Boolean>()
        for (game in Constants.GAMES) {
            enabledStates[game.key] = if (activeAccount != null) {
                activeAccount.enabledGames[game.key] ?: true
            } else {
                prefs.isGameEnabled(game.key)
            }
        }

        adapter = GameCardAdapter(Constants.GAMES, enabledStates) { key, enabled ->
            val account = accountManager.getActiveAccount()
            if (account != null) {
                accountManager.setGameEnabled(account.id, key, enabled)
            } else {
                prefs.setGameEnabled(key, enabled)
            }
        }

        recyclerGames.layoutManager = LinearLayoutManager(this)
        recyclerGames.adapter = adapter
    }

    private fun refreshUI() {
        val activeAccount = accountManager.getActiveAccount()
        val isLoggedIn = activeAccount?.isLoggedIn() == true

        if (isLoggedIn && activeAccount != null) {
            val uid = CookieManager.extractUid(CookieManager.parse(activeAccount.cookie))
            tvUserId.text = "👤 ${activeAccount.name} (UID: $uid)"
            cardLogin.visibility = View.GONE
            cardAutoCheckin.visibility = View.VISIBLE
            fabCheckin.isEnabled = !isCheckinRunning
        } else {
            tvUserId.text = getString(R.string.label_not_logged_in)
            cardLogin.visibility = View.VISIBLE
            cardAutoCheckin.visibility = View.GONE
            fabCheckin.isEnabled = accountManager.getLoggedInAccounts().isNotEmpty() && !isCheckinRunning
        }

        switchAutoCheckin.setOnCheckedChangeListener(null)
        switchAutoCheckin.isChecked = prefs.autoCheckin
        switchAutoCheckin.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoCheckin = isChecked
            if (isChecked) {
                CheckinWorker.schedule(this, prefs.checkTimeHour, prefs.checkTimeMinute)
                val timeStr = String.format("%02d:%02d", prefs.checkTimeHour, prefs.checkTimeMinute)
                Toast.makeText(this, getString(R.string.msg_auto_on, timeStr), Toast.LENGTH_SHORT).show()
            } else {
                CheckinWorker.cancel(this)
                Toast.makeText(this, getString(R.string.msg_auto_off), Toast.LENGTH_SHORT).show()
            }
            updateAutoCheckinUI()
        }
        updateAutoCheckinUI()
        buildAccountChips()

        // 게임 카드 상태만 동기화 (어댑터 재생성하지 않음)
        updateGameStates()
    }

    /**
     * 게임 카드 상태만 갱신 (어댑터 재생성 없이)
     */
    private fun updateGameStates() {
        val activeAccount = accountManager.getActiveAccount()
        val newStates = mutableMapOf<String, Boolean>()
        for (game in Constants.GAMES) {
            newStates[game.key] = if (activeAccount != null) {
                activeAccount.enabledGames[game.key] ?: true
            } else {
                prefs.isGameEnabled(game.key)
            }
        }
        adapter.updateEnabledStates(newStates)
    }

    private fun buildAccountChips() {
        val accounts = accountManager.getAccounts()
        val activeId = accountManager.getActiveAccountId()

        // btnAddAccount 참조를 먼저 가져옴
        val btnAddAccount = findViewById<MaterialButton>(R.id.btnAddAccount)

        // 기존 칩 모두 제거
        layoutAccountChips.removeAllViews()

        for (account in accounts) {
            val chip = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            chip.text = account.getDisplayName()
            chip.textSize = 12f
            chip.cornerRadius = 18.dpToPx()
            chip.minHeight = 36.dpToPx()
            chip.minimumHeight = 36.dpToPx()

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                36.dpToPx()
            )
            params.setMargins(0, 0, 8.dpToPx(), 0)
            chip.layoutParams = params

            if (account.id == activeId) {
                // 선택된 계정 - 채워진 스타일
                chip.setBackgroundColor(ContextCompat.getColor(this, R.color.colorPrimary))
                chip.setTextColor(Color.WHITE)
                chip.strokeWidth = 0
            } else {
                // 미선택 계정
                chip.setTextColor(ContextCompat.getColor(this, R.color.textSecondary))
                chip.strokeColor = ContextCompat.getColorStateList(this, R.color.textMuted)
                chip.strokeWidth = 1.dpToPx()
            }

            if (!account.isLoggedIn()) {
                chip.text = "🔒 ${account.getDisplayName()}"
            }

            chip.setOnClickListener {
                accountManager.setActiveAccountId(account.id)
                refreshUI()
            }

            chip.setOnLongClickListener {
                showAccountMenu(account)
                true
            }

            layoutAccountChips.addView(chip)
        }

        // "계정 추가" 버튼 다시 추가 (부모에서 분리 후 재추가)
        if (btnAddAccount.parent != null) {
            (btnAddAccount.parent as? android.view.ViewGroup)?.removeView(btnAddAccount)
        }
        layoutAccountChips.addView(btnAddAccount)
    }

    private fun showAccountMenu(account: Account) {
        val items = arrayOf(
            "🔑 다시 로그인",
            "✏️ 이름 변경",
            "🗑️ 계정 삭제"
        )

        AlertDialog.Builder(this)
            .setTitle(account.getDisplayName())
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        // 다시 로그인
                        val intent = Intent(this, LoginActivity::class.java)
                        intent.putExtra(Constants.EXTRA_ACCOUNT_ID, account.id)
                        loginLauncher.launch(intent)
                    }
                    1 -> {
                        // 이름 변경
                        showRenameDialog(account)
                    }
                    2 -> {
                        // 삭제
                        showDeleteDialog(account)
                    }
                }
            }
            .show()
    }

    private fun showRenameDialog(account: Account) {
        val editText = android.widget.EditText(this)
        editText.setText(account.name)
        editText.setTextColor(ContextCompat.getColor(this, R.color.textPrimary))

        AlertDialog.Builder(this)
            .setTitle("계정 이름 변경")
            .setView(editText)
            .setPositiveButton("저장") { _, _ ->
                val newName = editText.text.toString().trim()
                if (newName.isNotBlank()) {
                    account.name = newName
                    accountManager.updateAccount(account)
                    refreshUI()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun showDeleteDialog(account: Account) {
        AlertDialog.Builder(this)
            .setTitle("계정 삭제")
            .setMessage("'${account.getDisplayName()}'을(를) 삭제하시겠습니까?")
            .setPositiveButton("삭제") { _, _ ->
                accountManager.removeAccount(account.id)
                refreshUI()
                Toast.makeText(this, "계정이 삭제되었습니다", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun runCheckinAllAccounts() {
        // 중복 실행 차단
        if (isCheckinRunning) {
            Toast.makeText(this, "출석체크가 이미 진행 중입니다!", Toast.LENGTH_SHORT).show()
            return
        }

        val loggedInAccounts = accountManager.getLoggedInAccounts()
        if (loggedInAccounts.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_cookie), Toast.LENGTH_SHORT).show()
            return
        }

        // 상태 플래그 설정
        isCheckinRunning = true
        adapter.clearResults()
        showLoading(true)
        fabCheckin.isEnabled = false

        lifecycleScope.launch {
            try {
                val allResults = mutableListOf<CheckinResult>()

                for (account in loggedInAccounts) {
                    val enabledGames = Constants.GAMES
                        .filter { account.enabledGames[it.key] ?: true }
                        .map { it.key }
                        .toSet()

                    if (enabledGames.isEmpty()) continue

                    val api = MiYouSheApi(account.cookie, account.deviceId)
                    val results = withContext(Dispatchers.IO) {
                        api.runCheckinAll(enabledGames) { result ->
                            runOnUiThread {
                                // 다중 계정 시 결과에 계정 이름 표시
                                if (loggedInAccounts.size > 1) {
                                    val taggedResult = result.copy(
                                        message = "[${account.name}] ${result.message}"
                                    )
                                    adapter.updateResult(taggedResult)
                                } else {
                                    adapter.updateResult(result)
                                }
                            }
                        }
                    }
                    allResults.addAll(results)
                }

                // 결과 요약
                val successCount = allResults.count { it.status == CheckinStatus.SUCCESS }
                val alreadyCount = allResults.count { it.status == CheckinStatus.ALREADY_SIGNED }
                val failCount = allResults.count {
                    it.status in listOf(CheckinStatus.FAILED, CheckinStatus.COOKIE_EXPIRED, CheckinStatus.CAPTCHA)
                }

                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val timestamp = dateFormat.format(Date())

                // 로그 저장
                val accountsStr = if (loggedInAccounts.size > 1) " (${loggedInAccounts.size}개 계정)" else ""
                val logBuilder = StringBuilder("[$timestamp] 출석 결과$accountsStr:")
                for (r in allResults) {
                    val statusIcon = when (r.status) {
                        CheckinStatus.SUCCESS -> "✅"
                        CheckinStatus.ALREADY_SIGNED -> "☑️"
                        CheckinStatus.NO_ROLE -> "⚠️"
                        CheckinStatus.CAPTCHA -> "🔒"
                        CheckinStatus.MAINTENANCE -> "🔧"
                        CheckinStatus.COOKIE_EXPIRED -> "❌"
                        CheckinStatus.INACTIVE -> "⏸️"
                        CheckinStatus.FAILED -> "❌"
                    }
                    val rewardPart = if (r.rewardName.isNotBlank()) " → ${r.rewardName}x${r.rewardCount}" else ""
                    logBuilder.append("\n  ${r.gameIcon} ${r.gameName}: $statusIcon ${r.message}$rewardPart")
                }
                prefs.addLog(logBuilder.toString())

                // 상태 표시
                layoutStatus.visibility = View.VISIBLE
                tvStatusText.text = "✅ 성공: $successCount | ☑️ 이미완료: $alreadyCount | ❌ 실패: $failCount"

                // ★ 수동 출석 완료 시에도 알림 발송
                val notifTitle = if (failCount > 0) "수동 출석체크 (일부 실패)" else "수동 출석체크 완료 ✅"
                val notifBody = buildString {
                    append("성공: $successCount, 이미완료: $alreadyCount, 실패: $failCount")
                    if (loggedInAccounts.size > 1) append(" [${loggedInAccounts.size}개 계정]")
                    append("\n$timestamp")
                }
                NotificationHelper.showNotification(
                    this@MainActivity,
                    notifTitle,
                    notifBody,
                    notificationId = Constants.NOTIFICATION_ID_MANUAL
                )

                Toast.makeText(this@MainActivity, getString(R.string.msg_checkin_done), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "출석체크 오류: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                // 완료 후 상태 리셋
                showLoading(false)
                isCheckinRunning = false
                fabCheckin.isEnabled = true
            }
        }
    }

    private fun updateAutoCheckinUI() {
        val timeStr = String.format("%02d:%02d", prefs.checkTimeHour, prefs.checkTimeMinute)
        val accountCount = accountManager.getLoggedInAccounts().size
        val accountInfo = if (accountCount > 1) " (${accountCount}개 계정)" else ""
        tvAutoTime.text = if (prefs.autoCheckin) {
            "매일 $timeStr 에 자동 출석$accountInfo ✅"
        } else {
            "매일 $timeStr 에 자동 출석$accountInfo (비활성)"
        }
    }

    private fun showLoading(show: Boolean) {
        loadingOverlay.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /**
     * 배터리 최적화 제외 요청
     * WorkManager가 안정적으로 실행되도록 배터리 최적화 예외 등록
     */
    @Suppress("BatteryLife")
    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val packageName = applicationContext.packageName

            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                AlertDialog.Builder(this)
                    .setTitle("🔋 배터리 최적화 제외")
                    .setMessage(
                        "자동 출석체크가 안정적으로 동작하려면 배터리 최적화에서 이 앱을 제외해야 합니다.\n\n" +
                        "설정에서 '제한 없음'을 선택해주세요."
                    )
                    .setPositiveButton("설정으로 이동") { _, _ ->
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            intent.data = Uri.parse("package:$packageName")
                            startActivity(intent)
                        } catch (e: Exception) {
                            // 일부 기기에서 지원하지 않을 수 있음
                            try {
                                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                startActivity(intent)
                            } catch (e2: Exception) {
                                Toast.makeText(this, "설정 → 배터리 → 앱에서 직접 설정해주세요", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    .setNegativeButton("나중에", null)
                    .show()
            }
        }
    }

    // dp to px 확장 함수
    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }
}

// Extension to use FrameLayout without fully qualifying
typealias FrameLayout = android.widget.FrameLayout
