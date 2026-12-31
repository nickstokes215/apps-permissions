package ru.nickstokes215.testpermissions;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** Слушатель чужих уведомлений. Кольцо из последних строк показывает сегмент живых проверок. */
public final class ListenService extends NotificationListenerService {

    private static final ArrayList<String> LINES = new ArrayList<String>();

    public static String dump() {
        synchronized (LINES) {
            if (LINES.isEmpty()) {
                return Tr.t("Слушатель ещё ничего не принёс. Если доступ не выдан, список так и останется пустым.");
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < LINES.size(); i++) {
                sb.append(LINES.get(i)).append('\n');
            }
            return sb.toString().trim();
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        CharSequence title = null;
        if (sbn.getNotification() != null && sbn.getNotification().extras != null) {
            title = sbn.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
        }
        String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())
                + "  " + sbn.getPackageName()
                + "  " + (title == null ? "" : title);
        synchronized (LINES) {
            LINES.add(line);
            while (LINES.size() > 12) {
                LINES.remove(0);
            }
        }
        LiveLab.notePosted();
    }
}
