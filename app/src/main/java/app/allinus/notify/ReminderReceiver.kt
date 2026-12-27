package app.allinus.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.allinus.MainActivity
import app.allinus.R
import app.allinus.data.AppDatabase
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: return
        val body = intent.getStringExtra("body") ?: ""
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "提醒", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(intent.getIntExtra("id", title.hashCode()), notification)
    }

    companion object {
        const val CHANNEL = "reminders"
    }
}

object ReminderScheduler {
    private val zone = ZoneId.of("Asia/Hong_Kong")

    fun rescheduleAll(context: Context) {
        val db = AppDatabase.get(context)
        runBlocking {
            val alarm = context.getSystemService(AlarmManager::class.java)
            db.dao().accounts().filter { it.statementDueDate != null }.forEach { card ->
                val due = LocalDate.parse(card.statementDueDate)
                val remindAt = due.minusDays(3).atTime(9, 0)
                schedule(context, alarm, ("card-${card.id}").hashCode(), remindAt, "信用卡繳款提醒", "${card.name} 將於 ${card.statementDueDate} 到期")
            }
            db.dao().events().filter { it.remind || it.category == "生日" }.forEach { event ->
                val dateTime = LocalDateTime.parse(event.dateTime)
                val remindAt = if (event.category == "生日") dateTime.toLocalDate().minusDays(1).atTime(9, 0) else dateTime.minusHours(1)
                schedule(context, alarm, ("event-${event.id}").hashCode(), remindAt, event.title, event.category)
            }
        }
    }

    private fun schedule(
        context: Context,
        alarm: AlarmManager,
        id: Int,
        whenLocal: LocalDateTime,
        title: String,
        body: String,
    ) {
        val trigger = whenLocal.atZone(zone).toInstant().toEpochMilli()
        if (trigger <= System.currentTimeMillis()) return
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra("id", id)
            .putExtra("title", title)
            .putExtra("body", body)
        val pending = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
    }
}
