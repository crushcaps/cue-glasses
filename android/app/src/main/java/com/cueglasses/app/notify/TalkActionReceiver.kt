package com.cueglasses.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cueglasses.app.MainActivity

class TalkActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TalkNotifier.ACTION_TALK) return
        val launch = Intent(context, MainActivity::class.java).apply {
            action = TalkNotifier.ACTION_TALK
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(launch)
    }
}
