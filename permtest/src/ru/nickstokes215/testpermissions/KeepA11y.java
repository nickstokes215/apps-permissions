package ru.nickstokes215.testpermissions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** После загрузки, если пользователь просил держать службу, root дописывает её снова. */
public final class KeepA11y extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                Bench.onBoot(context);
                if (A11yKeep.wanted(context)) {
                    A11yKeep.run(context);
                }
            } finally {
                pending.finish();
            }
        }, "a11y-boot").start();
    }
}
