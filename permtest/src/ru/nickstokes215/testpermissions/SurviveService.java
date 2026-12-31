package ru.nickstokes215.testpermissions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Держит процесс, пока идёт счётчик фона. Сам пинг делает будильник, не этот цикл. */
public final class SurviveService extends Service {

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Tr.attach(this);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    "survive", Tr.t("Счётчик фона"), NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
        Notification note = new Notification.Builder(this, "survive")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(Tr.t("Счётчик фона"))
                .setContentText(Tr.t("Пинг идёт при погашенном экране"))
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(7741, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(7741, note);
            }
        } catch (Throwable t) {
            LiveLab.report(Tr.t("Служба счётчика не встала: ") + t.getClass().getSimpleName());
            stopSelf();
        }
        return START_STICKY;
    }
}
