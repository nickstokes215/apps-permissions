package ru.nickstokes215.testpermissions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.IBinder;
import android.widget.Toast;

/** Поднимает захват экрана и сразу его останавливает. Файл не пишет. */
public final class CaptureProbeService extends Service {

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel channel = new NotificationChannel("capture", "Захват", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(channel);
        }
        Notification note = new Notification.Builder(this, "capture")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Проверка захвата")
                .setContentText("Сразу остановится")
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(71, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(71, note);
            }
        } catch (Throwable t) {
            Toast.makeText(this, "Служба захвата не встала: " + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        boolean got = false;
        String fail = "";
        try {
            int code = intent == null ? 0 : intent.getIntExtra("code", 0);
            Intent data = intent == null ? null : intent.getParcelableExtra("data");
            MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            MediaProjection projection = mgr == null || data == null ? null : mgr.getMediaProjection(code, data);
            got = projection != null;
            if (projection != null) {
                projection.stop();
            }
        } catch (Throwable t) {
            fail = t.getClass().getSimpleName();
        }
        boolean fast = intent != null && intent.getBooleanExtra("fast", false);
        String op = intent == null ? "" : intent.getStringExtra("op");
        boolean allow = op != null && op.toLowerCase().contains("allow");
        String text;
        if (!got) {
            text = "Захват не получен" + (fail.length() == 0 ? "" : " (" + fail + ")")
                    + (allow ? ". PROJECT_MEDIA уже allow, но проекция пустая." : ". Диалог был или система отказала.");
        } else if (fast && allow) {
            text = "Захват прошёл молча: PROJECT_MEDIA allow, диалог не задержался. Проекция получена и сразу остановлена.";
        } else if (fast) {
            text = "Захват получен быстро, без заметного диалога. Проекция сразу остановлена.";
        } else {
            text = "Система показала диалог, захват после него получен и сразу остановлен.";
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ignored) {
        }
        stopSelf();
        return START_NOT_STICKY;
    }
}
