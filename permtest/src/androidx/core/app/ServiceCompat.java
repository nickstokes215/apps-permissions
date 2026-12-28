package androidx.core.app;

import android.app.Notification;
import android.app.Service;
import android.os.Build;

/** Тот же вызов, что у AndroidX: тип службы только с API 29. */
public final class ServiceCompat {

    private ServiceCompat() {
    }

    public static void startForeground(Service service, int id, Notification notification, int type) {
        if (Build.VERSION.SDK_INT >= 29) {
            service.startForeground(id, notification, type);
        } else {
            service.startForeground(id, notification);
        }
    }
}
