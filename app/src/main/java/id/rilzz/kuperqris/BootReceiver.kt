package id.rilzz.kuperqris

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val store = QrisConfigStore(context)
            val config = store.load()
            Log.d("BootReceiver", "Action=$action, isRunning=${config.isRunning}")
            if (config.isRunning) {
                KuperHeartbeatService.start(context, triggerHeartbeatNow = true)
            }
        }
    }
}
