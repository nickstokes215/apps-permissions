package ru.nickstokes215.testpermissions;

import android.content.ComponentName;
import android.content.Context;

import java.nio.charset.StandardCharsets;

/**
 * Служба специальных возможностей не умеет «включена навсегда».
 * Обновление пакета её выключает, OxygenOS может снять ещё и после перезагрузки.
 * Этот класс через root дописывает только нашу службу, чужие строки не стирает.
 */
public final class A11yKeep {

    private A11yKeep() {
    }

    public static boolean wanted(Context context) {
        return context.getSharedPreferences("probe", Context.MODE_PRIVATE).getBoolean("a11y_hold", false);
    }

    public static void setWanted(Context context, boolean on) {
        context.getSharedPreferences("probe", Context.MODE_PRIVATE).edit().putBoolean("a11y_hold", on).apply();
    }

    public static String component(Context context) {
        return new ComponentName(context, AccessService.class).flattenToString();
    }

    /** Скрипт для su. Пишет secure-настройки и снимает restricted settings, если ключ есть. */
    public static String script(Context context) {
        String pkg = context.getPackageName();
        String comp = component(context);
        return "set +e\n"
                + "pkg='" + pkg + "'\n"
                + "comp='" + comp + "'\n"
                + "pm grant \"$pkg\" android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1\n"
                + "appops set \"$pkg\" ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1\n"
                + "cur=$(settings get secure enabled_accessibility_services 2>/dev/null)\n"
                + "echo \"BEFORE $cur\"\n"
                + "case \":$cur:\" in\n"
                + "  *\":$comp:\"*) echo KEPT ;;\n"
                + "  *)\n"
                + "    if [ -z \"$cur\" ] || [ \"$cur\" = \"null\" ]; then\n"
                + "      settings put secure enabled_accessibility_services \"$comp\"\n"
                + "    else\n"
                + "      settings put secure enabled_accessibility_services \"$cur:$comp\"\n"
                + "    fi\n"
                + "    echo ADDED ;;\n"
                + "esac\n"
                + "settings put secure accessibility_enabled 1\n"
                + "echo \"AFTER $(settings get secure enabled_accessibility_services 2>/dev/null)\"\n"
                + "echo A11Y_DONE\n";
    }

    public static String run(Context context) {
        String script = script(context);
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        for (int i = 0; i < bins.length; i++) {
            try {
                java.lang.Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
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
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(StandardCharsets.UTF_8));
                raw.write('\n');
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
                reader.join(1500);
                if (!finished) {
                    process.destroyForcibly();
                    continue;
                }
                if (process.exitValue() == 0 && buf.length() > 0) {
                    return buf.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }
}
