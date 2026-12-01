package com.cyrx.timelock

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Being a device admin means Android refuses to uninstall TimeLock until this is switched off. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "TimeLock keeps your daily limit honest. To remove it, choose OFF in the morning prompt and use \"Stop TimeLock\" inside the app."
}
