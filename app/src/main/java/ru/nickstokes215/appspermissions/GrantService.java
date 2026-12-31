package ru.nickstokes215.appspermissions;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Фоновая выдача по шторке, плитке и broadcast. Экран не открывает. */
public final class GrantService extends Service {

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        final String cmd = intent.getStringExtra("cmd");
        final String pkg = intent.getStringExtra("pkg");
        final int user = intent.getIntExtra("user", GrantEngine.user(this));
        final int id = startId;
        new Thread(() -> {
            try {
                if ("watch".equals(cmd)) {
                    GrantEngine.postInstall(this, pkg, user);
                } else if ("revoke".equals(cmd)) {
                    GrantEngine.revoke(this, pkg, user);
                } else if ("check".equals(cmd)) {
                    GrantEngine.check(this, pkg, user);
                } else if ("links".equals(cmd)) {
                    GrantEngine.links(this, pkg, user);
                } else if (pkg != null) {
                    GrantEngine.grant(this, pkg, user);
                }
            } finally {
                stopSelf(id);
            }
        }, "grant-svc").start();
        return START_NOT_STICKY;
    }
}
