package app.allinus.notify

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.allinus.data.AppDatabase
import app.allinus.data.LedgerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PaymentNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.bigText")?.toString()
            ?: extras.getCharSequence("android.text")?.toString()
            ?: ""
        if (title.isBlank() && text.isBlank()) return
        val repo = LedgerRepository(AppDatabase.get(applicationContext))
        scope.launch {
            repo.ensureSeeded()
            repo.handleNotification(
                packageName = sbn.packageName,
                title = title,
                text = text,
                postedAt = sbn.postTime,
                rawKey = sbn.key ?: "${sbn.packageName}:${sbn.postTime}:$title",
            )
        }
    }
}
