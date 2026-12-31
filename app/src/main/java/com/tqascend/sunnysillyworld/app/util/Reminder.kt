package com.tqascend.sunnysillyworld.app.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tqascend.sunnysillyworld.app.FunPlayApp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.onboarding.splash.SplashActivity
import java.util.Calendar

/**
 * Nhắc giờ chơi kiểu báo thức: 8h, 12h, 19h, 20h, 21h mỗi ngày.
 * Mỗi lần chỉ hẹn 1 mốc kế tiếp; tới giờ thì hiện thông báo (nếu app không đang mở) rồi hẹn mốc sau.
 */
object Reminder {
    val HOURS = listOf(8, 12, 19, 20, 21)
    private const val CHANNEL = "play_alarm"
    private const val REQ = 1001
    private const val EXTRA_HOUR = "hour"

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val ch = NotificationChannel(CHANNEL, ctx.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH).apply {
            description = ctx.getString(R.string.reminder_channel_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 600)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
        }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    /** Thời điểm của mốc kế tiếp (sau [now]). */
    fun nextTrigger(now: Long = System.currentTimeMillis()): Pair<Long, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        for (dayOffset in 0..1) {
            for (h in HOURS) {
                val c = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                if (c.timeInMillis > now + 1000) return c.timeInMillis to h
            }
        }
        error("unreachable")
    }

    fun scheduleNext(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val (at, hour) = nextTrigger()
        val pi = PendingIntent.getBroadcast(
            ctx, REQ, Intent(ctx, ReminderReceiver::class.java).putExtra(EXTRA_HOUR, hour),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // Có quyền báo thức chính xác thì đổ đúng giờ; không có thì Android có thể trễ vài phút.
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60 * 1000L, pi)   // trễ tối đa ~10 phút
    }

    fun show(ctx: Context, hour: Int) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        createChannel(ctx)
        val (title, text) = when (hour) {
            8 -> R.string.reminder_morning_title to R.string.reminder_morning
            12 -> R.string.reminder_noon_title to R.string.reminder_noon
            else -> R.string.reminder_evening_title to R.string.reminder_evening
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, com.tqascend.sunnysillyworld.app.ui.onboarding.splash.SplashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_play)
            .setContentTitle(Str.get(title))
            .setContentText(Str.get(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Str.get(text)))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(longArrayOf(0, 600, 300, 600, 300, 600))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, Str.get(R.string.reminder_play), open)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(hour, n) }
    }

    fun hourOf(intent: Intent) = intent.getIntExtra(EXTRA_HOUR, 8)
}

/** Tới giờ: đang mở app thì bỏ qua (không hiện thông báo), rồi hẹn mốc tiếp theo. */
class ReminderReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!FunPlayApp.inForeground) Reminder.show(ctx, Reminder.hourOf(intent))
        Reminder.scheduleNext(ctx)
    }
}

/** Khởi động lại máy / cập nhật app / đổi giờ: hẹn lại mốc kế tiếp. */
class ReminderBootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Str.app = ctx.applicationContext
        Reminder.scheduleNext(ctx)
    }
}
