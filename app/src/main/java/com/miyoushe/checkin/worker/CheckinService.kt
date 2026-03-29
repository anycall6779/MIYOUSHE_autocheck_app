package com.miyoushe.checkin.worker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.miyoushe.checkin.R
import com.miyoushe.checkin.api.MiYouSheApi
import com.miyoushe.checkin.api.models.CheckinStatus
import com.miyoushe.checkin.data.AccountManager
import com.miyoushe.checkin.data.PrefsManager
import com.miyoushe.checkin.ui.MainActivity
import com.miyoushe.checkin.util.Constants
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * 출석체크 전용 ForegroundService
 * 
 * AlarmManager → BroadcastReceiver → 이 서비스 시작
 * 
 * 이 방식이 가장 신뢰할 수 있는 이유:
 * 1. AlarmManager.setExactAndAllowWhileIdle()는 Doze 모드에서도 정확한 시간에 실행
 * 2. BroadcastReceiver에서 startForegroundService()로 서비스 시작 (시스템 허용)
 * 3. ForegroundService는 시스템이 절대 죽이지 않음
 * 4. WakeLock으로 CPU 깨어있게 유지
 * 5. 작업 완료 후 자동 종료 + 다음날 알람 재스케줄
 */
class CheckinService : Service() {

    companion object {
        private const val TAG = "CheckinService"
        private const val FOREGROUND_NOTIFICATION_ID = 2001
        private const val FOREGROUND_CHANNEL_ID = "miyoushe_checkin_foreground"

        fun start(context: Context) {
            val intent = Intent(context, CheckinService::class.java)
            try {
                context.startForegroundService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start foreground service: ${e.message}")
                // Fallback: 직접 실행
                context.startService(intent)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "=== CheckinService created ===")
        
        // Foreground 알림 즉시 표시 (5초 이내 필수)
        startForeground(FOREGROUND_NOTIFICATION_ID, createForegroundNotification())
        
        // WakeLock 획득 - CPU 깨어있게 유지
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "=== CheckinService onStartCommand ===")
        
        serviceScope.launch {
            try {
                doCheckin()
            } catch (e: Exception) {
                Log.e(TAG, "Check-in error in service", e)
            } finally {
                // 완료 후 다음날 알람 재스케줄
                scheduleNextAlarm()
                
                // WakeLock 해제
                releaseWakeLock()
                
                // 서비스 종료
                Log.i(TAG, "=== CheckinService stopping ===")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        releaseWakeLock()
        Log.i(TAG, "=== CheckinService destroyed ===")
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "miyoushe:checkin_wakelock"
        ).apply {
            acquire(10 * 60 * 1000L) // 최대 10분
        }
        Log.i(TAG, "WakeLock acquired")
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                it.release()
                Log.i(TAG, "WakeLock released")
            }
        }
        wakeLock = null
    }

    private fun createForegroundNotification(): Notification {
        // 채널 생성
        val channel = NotificationChannel(
            FOREGROUND_CHANNEL_ID,
            "출석체크 진행 중",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "출석체크가 진행 중일 때 표시되는 알림"
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)

        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, FOREGROUND_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_checkin)
            .setContentTitle("🎮 출석체크 진행 중...")
            .setContentText("자동 출석체크를 실행하고 있습니다")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private suspend fun doCheckin() {
        val prefs = PrefsManager(applicationContext)
        val accountManager = AccountManager(applicationContext)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val timestamp = dateFormat.format(Date())

        val loggedInAccounts = accountManager.getLoggedInAccounts()
        if (loggedInAccounts.isEmpty()) {
            val msg = "[$timestamp] ❌ 로그인된 계정이 없습니다"
            prefs.addLog(msg)
            NotificationHelper.showNotification(
                applicationContext, "출석체크 실패", "로그인된 계정이 없습니다. 앱을 열고 로그인해주세요."
            )
            return
        }

        var totalSuccess = 0
        var totalAlready = 0
        var totalFail = 0
        val allLogBuilder = StringBuilder("[$timestamp] 자동 출석 결과 (${loggedInAccounts.size}개 계정):")

        for (account in loggedInAccounts) {
            val enabledGames = Constants.GAMES
                .filter { account.enabledGames[it.key] ?: true }
                .map { it.key }
                .toSet()

            if (enabledGames.isEmpty()) {
                allLogBuilder.append("\n  👤 ${account.name}: 활성화된 게임 없음")
                continue
            }

            val api = MiYouSheApi(account.cookie, account.deviceId)

            try {
                val results = api.runCheckinAll(enabledGames)

                val successCount = results.count { it.status == CheckinStatus.SUCCESS }
                val alreadyCount = results.count { it.status == CheckinStatus.ALREADY_SIGNED }
                val failCount = results.count {
                    it.status in listOf(CheckinStatus.FAILED, CheckinStatus.COOKIE_EXPIRED, CheckinStatus.CAPTCHA)
                }

                totalSuccess += successCount
                totalAlready += alreadyCount
                totalFail += failCount

                allLogBuilder.append("\n  👤 ${account.name}:")
                for (r in results) {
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
                    val rolePart = if (r.roleNickname.isNotBlank()) "(${r.roleNickname})" else ""
                    val rewardPart = if (r.rewardName.isNotBlank()) " → ${r.rewardName}x${r.rewardCount}" else ""
                    allLogBuilder.append("\n    ${r.gameIcon} ${r.gameName}$rolePart: $statusIcon ${r.message}$rewardPart")
                }

                // 계정 간 딜레이 (서버 감지 방지)
                if (loggedInAccounts.indexOf(account) < loggedInAccounts.size - 1) {
                    delay((5000L..10000L).random())
                }
            } catch (e: Exception) {
                allLogBuilder.append("\n  👤 ${account.name}: ❌ 오류 - ${e.message}")
                totalFail++
                Log.e(TAG, "Check-in failed for account ${account.name}", e)
            }
        }

        prefs.addLog(allLogBuilder.toString())

        // 결과 알림 발송
        val title = if (totalFail > 0) "출석체크 (일부 실패)" else "출석체크 완료 ✅"
        val accountStr = if (loggedInAccounts.size > 1) " [${loggedInAccounts.size}개 계정]" else ""
        val body = "성공: $totalSuccess, 이미완료: $totalAlready, 실패: $totalFail$accountStr\n$timestamp"
        NotificationHelper.showNotification(applicationContext, title, body)

        Log.i(TAG, "Check-in completed: success=$totalSuccess, already=$totalAlready, fail=$totalFail")
    }

    private fun scheduleNextAlarm() {
        val prefs = PrefsManager(applicationContext)
        if (prefs.autoCheckin) {
            CheckinWorker.scheduleExactAlarm(applicationContext, prefs.checkTimeHour, prefs.checkTimeMinute)
            Log.i(TAG, "Next alarm scheduled for ${prefs.checkTimeHour}:${String.format("%02d", prefs.checkTimeMinute)}")
        }
    }
}
