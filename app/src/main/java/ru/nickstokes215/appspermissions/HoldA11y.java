package ru.nickstokes215.appspermissions;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import java.nio.charset.StandardCharsets;

/** Возвращает службы специальных возможностей, если система их сняла. */
public final class HoldA11y extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !"ru.nickstokes215.appspermissions.HOLD_A11Y".equals(action)) {
            return;
        }
        if (!context.getSharedPreferences("grant", Context.MODE_PRIVATE).getBoolean("a11y_hold", false)) {
            return;
        }
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                run(context, script(context));
                arm(context);
            } finally {
                pending.finish();
            }
        }, "hold-a11y").start();
    }

    public static void arm(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            run(context, script(context));
            return;
        }
        Intent intent = new Intent(context, HoldA11y.class);
        intent.setAction("ru.nickstokes215.appspermissions.HOLD_A11Y");
        PendingIntent pending = PendingIntent.getBroadcast(context, 71, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 120000L, pending);
        run(context, script(context));
    }

    public static String status(Context context) {
        return run(context, "settings get secure enabled_accessibility_services; echo; echo STATUS_DONE\n");
    }

    public static String battery(Context context) {
        StringBuilder script = new StringBuilder("set +e\n");
        script.append(white(context.getPackageName()));
        String raw = context.getSharedPreferences("grant", Context.MODE_PRIVATE).getString("a11y_comps", "");
        if (raw != null) {
            String[] parts = raw.split("[,\\s]+");
            for (int i = 0; i < parts.length; i++) {
                int slash = parts[i].indexOf('/');
                if (slash > 0) {
                    script.append(white(parts[i].substring(0, slash)));
                }
            }
        }
        script.append("echo BATTERY_DONE\n");
        return run(context, script.toString());
    }

    private static String white(String pkg) {
        return "dumpsys deviceidle whitelist +" + pkg + " >/dev/null 2>&1\n"
                + "cmd appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1\n";
    }

    private static String script(Context context) {
        String raw = context.getSharedPreferences("grant", Context.MODE_PRIVATE).getString("a11y_comps", "");
        StringBuilder script = new StringBuilder("set +e\nsettings put secure accessibility_enabled 1\n");
        if (raw == null) {
            raw = "";
        }
        String[] parts = raw.split("[,\\s]+");
        for (int i = 0; i < parts.length; i++) {
            String comp = parts[i].trim();
            if (comp.indexOf('/') < 1) {
                continue;
            }
            script.append("comp='").append(comp.replace("'", "")).append("'\n");
            script.append("cur=$(settings get secure enabled_accessibility_services 2>/dev/null)\n");
            script.append("case \":$cur:\" in\n");
            script.append("  *\":$comp:\"*) ;;\n");
            script.append("  *) if [ -z \"$cur\" ] || [ \"$cur\" = \"null\" ]; then settings put secure enabled_accessibility_services \"$comp\"; ");
            script.append("else settings put secure enabled_accessibility_services \"$cur:$comp\"; fi ;;\n");
            script.append("esac\n");
        }
        script.append("echo A11Y_DONE\n");
        return script.toString();
    }

    private static String run(Context context, String script) {
        String[] bins = {"su", "/system/bin/su", "/debug_ramdisk/su", "/data/adb/ksu/bin/su", "/data/adb/magisk/su"};
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                StringBuilder buf = new StringBuilder();
                Thread reader = new Thread(() -> {
                    try {
                        byte[] raw = new byte[1024];
                        java.io.InputStream in = process.getInputStream();
                        int n;
                        while ((n = in.read(raw)) >= 0) {
                            buf.append(new String(raw, 0, n, StandardCharsets.UTF_8));
                        }
                    } catch (Throwable ignored) {
                    }
                });
                reader.start();
                process.getOutputStream().write(script.getBytes(StandardCharsets.UTF_8));
                process.getOutputStream().close();
                if (!process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    continue;
                }
                reader.join(1000);
                return buf.toString();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
