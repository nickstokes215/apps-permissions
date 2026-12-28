package androidx.core.content;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Тот же вызов, что у AndroidX: с API 26 служба поднимается как foreground. */
public final class ContextCompat {

    private ContextCompat() {
    }

    public static void startForegroundService(Context context, Intent intent) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }
}
