package com.miyoushe.checkin.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.miyoushe.checkin.data.PrefsManager

/**
 * 기기 재부팅 후 AlarmManager 스케줄 재등록
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.i(TAG, "Boot completed, re-scheduling check-in alarm")
            val prefs = PrefsManager(context)
            if (prefs.autoCheckin) {
                CheckinWorker.scheduleExactAlarm(context, prefs.checkTimeHour, prefs.checkTimeMinute)
                Log.i(TAG, "Check-in alarm re-scheduled for ${prefs.checkTimeHour}:${prefs.checkTimeMinute}")
            }
        }
    }
}
