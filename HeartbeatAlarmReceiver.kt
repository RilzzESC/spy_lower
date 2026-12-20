package id.rilzz.kuperqris

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class HeartbeatAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val store = QrisConfigStore(context)
        val config = store.load()
        Log.d("HeartbeatAlarmReceiver", "Alarm fired, isRunning=${config.isRunning}")
        if (config.isRunning) {
            KuperHeartbeatService.start(context, triggerHeartbeatNow = true)
        }
    }
}
