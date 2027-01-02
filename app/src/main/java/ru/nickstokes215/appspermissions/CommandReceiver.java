package ru.nickstokes215.appspermissions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;

/**
 * Строка для ADB, Termux, MacroDroid и Tasker.
 * Shell и root проходят без ключа. Чужое приложение — только со своим ключом.
 */
public final class CommandReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        if (intent == null) {
            return;
        }
        int uid = Binder.getCallingUid();
        boolean trusted = uid == 0 || uid == 2000 || uid == android.os.Process.myUid();
        String key = intent.getStringExtra("key");
        if (!trusted && (key == null || !key.equals(GrantEngine.key(context)))) {
            try {
                android.provider.Settings.Global.putString(context.getContentResolver(),
                        "s1p_cmd_out", Tr.t("отказано: нужен ключ или shell"));
            } catch (Throwable ignored) {
            }
            return;
        }
        String cmd = intent.getStringExtra("cmd");
        String pkg = intent.getStringExtra("pkg");
        int user = intent.hasExtra("user")
                ? intent.getIntExtra("user", 0)
                : GrantEngine.user(context);
        if (cmd == null || cmd.length() == 0) {
            cmd = "grant";
        }
        Intent go = new Intent(context, GrantService.class);
        go.putExtra("cmd", cmd);
        go.putExtra("pkg", pkg);
        go.putExtra("user", user);
        try {
            context.startService(go);
        } catch (Throwable t) {
            try {
                android.provider.Settings.Global.putString(context.getContentResolver(),
                        "s1p_cmd_out", Tr.t("служба не стартовала:") + " " + t.getClass().getSimpleName());
            } catch (Throwable ignored) {
            }
        }
    }
}
