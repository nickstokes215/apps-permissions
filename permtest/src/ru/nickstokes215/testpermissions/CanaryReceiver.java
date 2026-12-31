package ru.nickstokes215.testpermissions;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Process;
import android.provider.Settings;

/**
 * Отчёт стресс-теста после сна экрана.
 * Если процесс убили, pid будет другим: будильник поднял новый. Это и есть проверка заморозки.
 */
public final class CanaryReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        android.content.SharedPreferences prefs = context.getSharedPreferences("probe", Context.MODE_PRIVATE);
        long due = prefs.getLong("canary_due", 0L);
        long start = prefs.getLong("canary_start", 0L);
        int oldPid = prefs.getInt("canary_pid", -1);
        long now = System.currentTimeMillis();
        long late = due == 0L ? 0L : (now - due) / 1000L;
        boolean same = oldPid == Process.myPid();
        boolean a11y = enabled(context);
        boolean clip = clipboard(context);
        String report = Tr.t("Стресс-тест\n")
                + Tr.t("процесс: ") + (same ? Tr.t("тот же pid ") + oldPid + Tr.t(", не убивали") : Tr.t("новый pid ") + Process.myPid() + Tr.t(", старый ") + oldPid + Tr.t(" — процесс поднимали заново")) + "\n"
                + Tr.t("опоздание будильника: ") + late + Tr.t(" с\n")
                + Tr.t("спецвозможности: ") + (a11y ? Tr.t("включены") : Tr.t("нет")) + "\n"
                + Tr.t("буфер из приёмника: ") + (clip ? Tr.t("прочитался") : Tr.t("нет")) + "\n"
                + Tr.t("старт: ") + start + "\n"
                + Tr.t("факт: ") + now;
        prefs.edit().putString("canary_report", report).putBoolean("canary_done", true).apply();
        post(context, report);
    }

    private static boolean enabled(Context context) {
        Tr.attach(context);
        try {
            String cur = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return cur != null && cur.contains(context.getPackageName() + "/");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean clipboard(Context context) {
        Tr.attach(context);
        try {
            android.content.ClipboardManager clips =
                    (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            return clips != null && clips.hasPrimaryClip();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void post(Context context, String report) {
        Tr.attach(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    "canary", Tr.t("Стресс-тест"), NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(Tr.t("Отчёт после сна экрана"));
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, LiveFsiActivity.class);
        open.putExtra("canary", report);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent full = PendingIntent.getActivity(context, 91, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = android.os.Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, "canary")
                : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(Tr.t("Стресс-тест готов"))
                .setContentText(report)
                .setStyle(new Notification.BigTextStyle().bigText(report))
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_ALARM);
        nm.notify(91, builder.build());
    }

    public static void arm(Context context, int minutes) {
        Tr.attach(context);
        long now = System.currentTimeMillis();
        long due = now + minutes * 60L * 1000L;
        context.getSharedPreferences("probe", Context.MODE_PRIVATE).edit()
                .putLong("canary_start", now)
                .putLong("canary_due", due)
                .putInt("canary_pid", Process.myPid())
                .putInt("canary_minutes", minutes)
                .putBoolean("canary_done", false)
                .putString("canary_report", "")
                .apply();
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, CanaryReceiver.class);
        intent.setAction("ru.nickstokes215.testpermissions.CANARY");
        PendingIntent pending = PendingIntent.getBroadcast(context, 91, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (alarms == null) {
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pending);
        } else {
            alarms.setExact(AlarmManager.RTC_WAKEUP, due, pending);
        }
    }
}
