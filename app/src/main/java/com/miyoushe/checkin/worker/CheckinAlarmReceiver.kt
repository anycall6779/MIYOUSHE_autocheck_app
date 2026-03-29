package com.miyoushe.checkin.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.miyoushe.checkin.data.PrefsManager

/**
 * AlarmManager에서 호출되는 BroadcastReceiver
 * 정확한 시간에 CheckinService(ForegroundService)를 시작합니다.
 * 
 * AlarmManager → 이 Receiver → CheckinService.start()
 * 
 * 앱이 종료/밀어내기 되어도 AlarmManager는 시스템 레벨에서 작동합니다.
 */
class CheckinAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "CheckinAlarmReceiver"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        Log.i(TAG, "★ Alarm received! Starting CheckinService...")
        
        val prefs = PrefsManager(context)
        if (prefs.autoCheckin) {
            // ForegroundService 직접 시작 (WorkManager 대신)
            CheckinService.start(context)
        } else {
            Log.w(TAG, "Auto check-in is disabled, skipping.")
        }
    }
}
