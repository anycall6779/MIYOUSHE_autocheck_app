package com.miyoushe.checkin

import android.app.Application
import com.miyoushe.checkin.worker.NotificationHelper

class CheckinApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
    }
}
