package com.miyoushe.checkin.worker

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.miyoushe.checkin.R
import com.miyoushe.checkin.api.MiYouSheApi
import com.miyoushe.checkin.api.models.CheckinStatus
import com.miyoushe.checkin.data.AccountManager
import com.miyoushe.checkin.data.PrefsManager
import com.miyoushe.checkin.util.Constants
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * WorkManager CoroutineWorker for daily automatic check-in
 * 
 * hoyohelp 앱의 패턴을 참고:
 * - OneTimeWorkRequest 사용 (PeriodicWork 대신)
 * - 완료 후 다음 실행을 AlarmManager로 재스케줄
 * - 실패 시 30분 후 재시도
 * - Foreground Service로 앱 종료에도 살아남음
 */
class CheckinWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "CheckinWorker"
        private const val FOREGROUND_NOTIFICATION_ID = 2001
        private const val FOREGROUND_CHANNEL_ID = "miyoushe_checkin_foreground"
        private const val ALARM_REQUEST_CODE = 3001

        /**
         * 즉시 1회 출석 실행 (OneTimeWorkRequest)
         */
        fun startOneTimeImmediately(context: Context) {
            Log.i(TAG, "Starting one-time check-in immediately")
            
            val request = OneTimeWorkRequestBuilder<CheckinWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .addTag(Constants.WORKER_TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                Constants.WORKER_TAG,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        /**
         * 지연 후 1회 출석 실행 (재시도용, 분 단위)
         */
        fun startOneTimeRetry(context: Context, delayMinutes: Long = 30) {
            Log.i(TAG, "Starting retry check-in in $delayMinutes minutes")
            
            val request = OneTimeWorkRequestBuilder<CheckinWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .addTag(Constants.WORKER_TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                Constants.WORKER_TAG,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        /**
         * AlarmManager를 사용하여 정확한 시간에 알람 설정
         * AlarmManager는 앱이 종료되어도 시스템 레벨에서 작동합니다.
         */
        fun scheduleExactAlarm(context: Context, hour: Int, minute: Int) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            
            val intent = Intent(context, CheckinAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // 다음 실행 시간 계산
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // 이미 지난 시간이면 내일로
            if (target.before(now)) {
                target.add(Calendar.DAY_OF_MONTH, 1)
            }

            Log.i(TAG, "Scheduling exact alarm at ${target.time} (in ${(target.timeInMillis - now.timeInMillis) / 60000} minutes)")

            // setExactAndAllowWhileIdle: Doze 모드에서도 정확한 시간에 실행
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Android 12+ : 정확한 알람 권한 확인
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            target.timeInMillis,
                            pendingIntent
                        )
                    } else {
                        // 정확한 알람 권한이 없으면 setAndAllowWhileIdle 사용
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            target.timeInMillis,
                            pendingIntent
                        )
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot schedule exact alarm, falling back: ${e.message}")
                // fallback: WorkManager OneTimeWork
                val delay = target.timeInMillis - now.timeInMillis
                val request = OneTimeWorkRequestBuilder<CheckinWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build()
                    )
                    .addTag(Constants.WORKER_TAG)
                    .build()

                WorkManager.getInstance(context).enqueueUniqueWork(
                    Constants.WORKER_TAG,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }

        /**
         * 예약된 알람 + 워커 모두 취소
         */
        fun cancel(context: Context) {
            // WorkManager 취소
            WorkManager.getInstance(context).cancelUniqueWork(Constants.WORKER_TAG)
            WorkManager.getInstance(context).cancelAllWorkByTag(Constants.WORKER_TAG)
            
            // AlarmManager 취소
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, CheckinAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
            
            Log.i(TAG, "Daily check-in cancelled (Alarm + Worker)")
        }

        /**
         * 기존 schedule 호환 메서드 - AlarmManager로 위임
         */
        fun schedule(context: Context, hour: Int, minute: Int) {
            scheduleExactAlarm(context, hour, minute)
        }
    }

    /**
     * Foreground 알림 생성 - 앱 밀어내기 종료 시에도 워커가 살아남도록
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val channelName = "출석체크 진행 중"
        val channel = NotificationChannel(
            FOREGROUND_CHANNEL_ID,
            channelName,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "출석체크가 진행 중일 때 표시되는 알림"
            setShowBadge(false)
        }
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(applicationContext, FOREGROUND_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_checkin)
            .setContentTitle("🎮 출석체크 진행 중...")
            .setContentText("자동 출석체크를 실행하고 있습니다")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result {
        Log.i(TAG, "=== CheckinWorker doWork started ===")
        
        // Foreground 서비스로 전환
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set foreground: ${e.message}")
        }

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
            // 실패해도 다음날 스케줄은 유지
            scheduleNextDay(prefs)
            return Result.failure()
        }

        var totalSuccess = 0
        var totalAlready = 0
        var totalFail = 0
        var hasCookieExpired = false
        val allLogBuilder = StringBuilder("[$timestamp] 자동 출석 결과 (${loggedInAccounts.size}개 계정):")

        try {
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

                    if (results.any { it.status == CheckinStatus.COOKIE_EXPIRED }) {
                        hasCookieExpired = true
                    }

                    // 계정 간 딜레이 (서버 감지 방지)
                    if (loggedInAccounts.indexOf(account) < loggedInAccounts.size - 1) {
                        kotlinx.coroutines.delay((5000L..10000L).random())
                    }
                } catch (e: Exception) {
                    allLogBuilder.append("\n  👤 ${account.name}: ❌ 오류 - ${e.message}")
                    totalFail++
                    Log.e(TAG, "Check-in failed for account ${account.name}", e)
                }
            }

            prefs.addLog(allLogBuilder.toString())

            // 알림 발송
            val title = if (totalFail > 0) "출석체크 (일부 실패)" else "출석체크 완료 ✅"
            val accountStr = if (loggedInAccounts.size > 1) " [${loggedInAccounts.size}개 계정]" else ""
            val body = "성공: $totalSuccess, 이미완료: $totalAlready, 실패: $totalFail$accountStr\n$timestamp"
            NotificationHelper.showNotification(applicationContext, title, body)

        } catch (e: Exception) {
            Log.e(TAG, "Fatal error during check-in", e)
            prefs.addLog("[$timestamp] ❌ 출석체크 치명적 오류: ${e.message}")
            NotificationHelper.showNotification(
                applicationContext, "출석체크 오류", "출석체크 중 오류 발생: ${e.message}"
            )
            
            // 실패 시 30분 후 재시도
            startOneTimeRetry(applicationContext, 30)
        }

        // ★ 핵심: 완료 후 다음날 같은 시간에 재스케줄 (hoyohelp 패턴)
        kotlinx.coroutines.delay(2500L) // 안정성을 위한 딜레이
        scheduleNextDay(prefs)

        Log.i(TAG, "=== CheckinWorker doWork finished ===")
        return if (hasCookieExpired) Result.failure() else Result.success()
    }

    /**
     * 다음날 같은 시간에 AlarmManager 재스케줄
     */
    private fun scheduleNextDay(prefs: PrefsManager) {
        if (prefs.autoCheckin) {
            scheduleExactAlarm(applicationContext, prefs.checkTimeHour, prefs.checkTimeMinute)
            Log.i(TAG, "Next check-in scheduled for ${prefs.checkTimeHour}:${prefs.checkTimeMinute}")
        }
    }
}
