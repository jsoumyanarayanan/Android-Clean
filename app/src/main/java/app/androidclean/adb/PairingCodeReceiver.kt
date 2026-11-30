package app.androidclean.adb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import app.androidclean.AndroidCleanApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * When cleaning the phone this app runs on, the "Pair with code" dialog closes as soon
 * as the user leaves Settings. So we post a notification with a reply box: the user
 * pulls down the shade and types the 6-digit code without leaving Settings.
 */
class PairingCodeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val code = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(KEY_CODE)?.toString()?.filter { it.isDigit() }
            ?: return
        val pending = goAsync()
        val app = context.applicationContext as AndroidCleanApp
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val ok = app.session.pairSelf(code)
                notifyResult(context, ok)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val CHANNEL = "pairing"
        private const val KEY_CODE = "code"
        private const val NOTIF_ID = 4242

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Pairing", NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }

        fun showCodePrompt(context: Context, port: Int?) {
            ensureChannel(context)
            val input = RemoteInput.Builder(KEY_CODE).setLabel("6-digit pairing code").build()
            val pi = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, PairingCodeReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            val action = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send, "Enter code", pi,
            ).addRemoteInput(input).build()
            val text = if (port != null) "Pairing service found (port $port). Tap Enter code."
            else "Open Wireless debugging > Pair device with pairing code, then tap Enter code."
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Android Clean: pair this phone")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(true)
                .addAction(action)
                .build()
            runCatching {
                context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
            }
        }

        fun notifyResult(context: Context, ok: Boolean) {
            ensureChannel(context)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(if (ok) "Paired! Go back to Android Clean" else "Pairing failed")
                .setContentText(
                    if (ok) "You can close Settings now."
                    else "Check the code and try again. Codes expire when the dialog closes."
                )
                .setAutoCancel(true)
                .build()
            runCatching {
                context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
            }
        }
    }
}
