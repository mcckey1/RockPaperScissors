package com.guitarpractice.app

import android.app.Application
import android.content.Context
import com.guitarpractice.app.reminder.ReminderReceiver

class GuitarPracticeApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderReceiver.createChannel(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as GuitarPracticeApp).container
