package ru.nickstokes215.testpermissions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/** Входящий запрос трансляции: уведомление и, если можно, окно поверх. */
public final class CastIncoming {

    public static final String ACTION = BuildConfig.APPLICATION_ID + ".SIMULATE_REMOTE_CAST";
    private static final String CHANNEL = "cast_incoming";

    private CastIncoming() {
    }

    public static void show(Context context) {
        try {
            notify(context);
        } catch (Throwable t) {
            ScreenCastService.noteError(ScreenCastService.describe(t), true);
        }
        boolean front = ProbeActivity.isInFront();
        boolean overlay = false;
        try {
            overlay = Settings.canDrawOverlays(context);
        } catch (Throwable ignored) {
        }
        if (!front && !overlay) {
            return;
        }
        try {
            Intent open = new Intent(context, ExternalCastRequestActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(open);
        } catch (Throwable t) {
            ScreenCastService.noteError(ScreenCastService.describe(t), false);
        }
    }

    private static void notify(Context context) {
        Tr.attach(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL, Tr.t("Входящая трансляция"), NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(Tr.t("Имитация входящего запроса на экран"));
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, ExternalCastRequestActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent accept = PendingIntent.getActivity(context, 73, open, flags);
        Notification.Builder builder = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle(Tr.t("Входящий запрос на трансляцию экрана (имитация AnyDesk)"))
                .setContentText(Tr.t("Нажми «Принять», чтобы открыть системный диалог"))
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setAutoCancel(true)
                .setContentIntent(accept)
                .setFullScreenIntent(accept, true)
                .addAction(0, Tr.t("Принять"), accept);
        nm.notify(73, builder.build());
    }
}
