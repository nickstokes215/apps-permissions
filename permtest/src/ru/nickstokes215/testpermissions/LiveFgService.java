package ru.nickstokes215.testpermissions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Короткий передний план. Через две секунды сам останавливается, чтобы не висеть в шторке. */
public final class LiveFgService extends Service {

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String kind = intent == null ? "" : intent.getStringExtra("kind");
        if (kind == null || kind.length() == 0) {
            kind = "dataSync";
        }
        final String name = kind;
        try {
            ensureChannel(name);
            Notification note = new Notification.Builder(this, "tp_fgs_" + name)
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle(Tr.t("Фоновая служба"))
                    .setContentText(name)
                    .setOngoing(true)
                    .build();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(7700 + Math.abs(name.hashCode() % 50), note, typeOf(name));
            } else {
                startForeground(7700, note);
            }
            LiveLab.report(name + Tr.t(": служба стартовала без исключения. Тип записан, через 2 с она остановится."));
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (Build.VERSION.SDK_INT >= 24) {
                    stopForeground(STOP_FOREGROUND_REMOVE);
                } else {
                    stopForeground(true);
                }
                stopSelf();
            }, 2000L);
        } catch (Throwable t) {
            LiveLab.report(name + Tr.t(": не стартовала: ") + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage()));
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private int typeOf(String kind) {
        if ("location".equals(kind)) {
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        }
        if ("microphone".equals(kind)) {
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        if ("camera".equals(kind)) {
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
        }
        if ("connectedDevice".equals(kind)) {
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
        }
        if ("specialUse".equals(kind) && Build.VERSION.SDK_INT >= 34) {
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
        }
        return ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
    }

    private void ensureChannel(String kind) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel("tp_fgs_" + kind, Tr.t("Служба ") + kind, NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        nm.createNotificationChannel(channel);
    }
}
