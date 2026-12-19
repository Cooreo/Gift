package com.cooreo.gift

import android.app.Application
import com.cooreo.gift.notifications.ReminderReceiver

class GiftApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderReceiver.createChannel(this)
    }
}
