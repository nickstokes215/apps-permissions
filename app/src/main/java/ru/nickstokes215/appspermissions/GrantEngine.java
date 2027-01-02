package ru.nickstokes215.appspermissions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.UUID;

/**
 * Выдача, отзыв и проверка одного пакета без экрана.
 * Шторка, плитка и broadcast зовут сюда. Скрипт тот же набор, что кнопка «Выдать выбранным» в полном режиме.
 */
public final class GrantEngine {

    public static final String ACTION = "ru.nickstokes215.appspermissions.CMD";
    private static final String CHANNEL = "grant_auto";

    public interface Line {
        void onLine(String line);
    }

    private GrantEngine() {
    }

    public static String key(Context context) {
        Tr.attach(context);
        String now = TargetStore.get(context, "grant_api_key", "");
        if (now.length() > 0) {
            return now;
        }
        String made = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        TargetStore.put(context, "grant_api_key", made);
        return made;
    }

    public static int user(Context context) {
        Tr.attach(context);
        try {
            return Integer.parseInt(TargetStore.get(context, "grant_user", "0").trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void grantAsync(Context context, String pkg, int user, Line line) {
        Tr.attach(context);
        new Thread(() -> {
            String out = grant(context, pkg, user);
            if (line != null) {
                line.onLine(out == null ? Tr.t("пусто") + "\n" : out);
            }
        }, "grant-one").start();
    }

    public static String grant(Context context, String pkg, int user) {
        return grant(context, pkg, user, null);
    }

    /** stage — короткие вехи скрипта (права, белый список, финиш). Полный лог в ответ не режется. */
    public static String grant(Context context, String pkg, int user, RootShell.Line stage) {
        Tr.attach(context);
        if (!safe(pkg)) {
            return Tr.t("плохой пакет");
        }
        String out = RootShell.exec(script(pkg, user, false), 90, line -> {
            if (stage != null && line.startsWith("STAGE ")) {
                stage.onLine(line.substring(6).trim());
            }
        });
        boolean ok = out != null && out.contains("GRANT_DONE");
        reply(context, "grant " + pkg + " user " + user + "\n" + clip(out));
        String head = (ok ? Tr.t("Выдано") : Tr.t("Не выдано")) + ": " + pkg;
        String body = (ok
                ? Tr.t("Готово. Полный лог в терминале приложения «Выдача привилегий».")
                : Tr.t("Не всё записалось. Полный лог в терминале приложения «Выдача привилегий»."));
        note(context, head, body);
        return out;
    }

    public static String revoke(Context context, String pkg, int user) {
        Tr.attach(context);
        if (!safe(pkg)) {
            return Tr.t("плохой пакет");
        }
        String out = RootShell.exec(script(pkg, user, true), 90);
        reply(context, "revoke " + pkg + " user " + user + "\n" + clip(out));
        note(context, Tr.t("Отозвано") + ": " + pkg,
                Tr.t("Полный лог в терминале приложения «Выдача привилегий»."));
        return out;
    }

    public static String check(Context context, String pkg, int user) {
        Tr.attach(context);
        if (!safe(pkg)) {
            return Tr.t("плохой пакет");
        }
        String out = RootShell.exec(checkScript(pkg, user), 25);
        reply(context, "check " + pkg + " user " + user + "\n" + clip(out));
        return out;
    }

    public static String links(Context context, String pkg, int user) {
        Tr.attach(context);
        if (!safe(pkg)) {
            return Tr.t("плохой пакет");
        }
        String out = RootShell.exec(linkScript(pkg, user), 25);
        reply(context, "links " + pkg + "\n" + clip(out));
        return out;
    }

    /** Пакет и пользователь, которые сейчас под шторкой. user 0, если дамп пользователя не отдал. */
    public static final class Sight {
        public final String pkg;
        public final int user;

        public Sight(String pkg, int user) {
            this.pkg = pkg == null ? "" : pkg;
            this.user = user;
        }
    }

    public static String front() {
        return sight().pkg;
    }

    /**
     * Пока шторка открыта, фокус окна — SystemUI, а приложение под ней лежит в mFocusedApp.
     * topResumedActivity берётся только если фокуса нет. История задач (realActivity) не читается:
     * первая строка полного дампа часто чужой старый пакет.
     */
    public static Sight sight() {
        String out = RootShell.exec(
                "dumpsys window 2>/dev/null | grep -E 'mCurrentFocus=|mFocusedApp=' | head -n 20\n"
                        + "echo '---S---'\n"
                        + "dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity=|mResumedActivity:' | head -n 10\n"
                        + "exit 0\n", 8);
        if (out == null || out.length() == 0) {
            return new Sight("", 0);
        }
        int cut = out.indexOf("---S---");
        String wins = cut >= 0 ? out.substring(0, cut) : out;
        String acts = cut >= 0 ? out.substring(cut + 7) : "";
        boolean shadeUp = false;
        Sight focus = null;
        Sight under = null;
        String[] wlines = wins.split("\n");
        for (int i = 0; i < wlines.length; i++) {
            String line = wlines[i];
            if (line.contains("mCurrentFocus")
                    && (line.contains("systemui") || line.contains("NotificationShade") || line.contains("StatusBar"))) {
                shadeUp = true;
            }
            Sight hit = readPkg(line);
            if (hit == null) {
                continue;
            }
            if (line.contains("mCurrentFocus")) {
                if (focus == null) {
                    focus = hit;
                }
            } else if (under == null) {
                under = hit;
            }
        }
        Sight top = null;
        Sight resumed = null;
        String[] alines = acts.split("\n");
        for (int i = 0; i < alines.length; i++) {
            String line = alines[i];
            Sight hit = readPkg(line);
            if (hit == null) {
                continue;
            }
            if (line.contains("topResumedActivity")) {
                if (top == null) {
                    top = hit;
                }
            } else if (resumed == null) {
                resumed = hit;
            }
        }
        if (shadeUp && under != null) {
            return under;
        }
        if (focus != null) {
            return focus;
        }
        if (under != null) {
            return under;
        }
        if (top != null) {
            return top;
        }
        if (resumed != null) {
            return resumed;
        }
        return new Sight("", 0);
    }

    private static final java.util.regex.Pattern SIGHT = java.util.regex.Pattern.compile(
            "\\bu(\\d+)\\s+([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/");
    private static final java.util.regex.Pattern SIGHT_BARE = java.util.regex.Pattern.compile(
            "([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/");

    private static Sight readPkg(String line) {
        if (line == null) {
            return null;
        }
        java.util.regex.Matcher match = SIGHT.matcher(line);
        if (match.find()) {
            String pkg = match.group(2);
            if (shade(pkg)) {
                return null;
            }
            int user = 0;
            try {
                user = Integer.parseInt(match.group(1));
            } catch (Throwable ignored) {
            }
            return new Sight(pkg, user);
        }
        java.util.regex.Matcher bare = SIGHT_BARE.matcher(line);
        if (!bare.find()) {
            return null;
        }
        String pkg = bare.group(1);
        if (shade(pkg)) {
            return null;
        }
        return new Sight(pkg, 0);
    }

    /** Шторка и сам модуль. Лаунчер не выкидываем: если под шторкой домашний экран, он и есть цель. */
    private static boolean shade(String pkg) {
        if (pkg == null) {
            return true;
        }
        return "android".equals(pkg)
                || "ru.nickstokes215.appspermissions".equals(pkg)
                || pkg.contains("systemui");
    }

    public static boolean listed(Context context, String pkg) {
        Tr.attach(context);
        String raw = TargetStore.get(context, GrantActivity.KEY, "");
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            int colon = line.indexOf(':');
            if (colon > 0 && colon < 5) {
                line = line.substring(colon + 1);
            }
            if (pkg.equals(line)) {
                return true;
            }
        }
        return false;
    }

    public static void fail(Context context, String title, String body) {
        note(context, title, body == null ? "" : body);
    }

    public static void postInstall(Context context, String pkg, int user) {
        Tr.attach(context);
        if (!safe(pkg)) {
            return;
        }
        ensureChannel(context);
        Intent grant = new Intent(context, GrantService.class);
        grant.setAction("ru.nickstokes215.appspermissions.DO");
        grant.putExtra("cmd", "grant");
        grant.putExtra("pkg", pkg);
        grant.putExtra("user", user);
        PendingIntent go = PendingIntent.getService(context, pkg.hashCode(), grant,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent open = new Intent(context, GrantActivity.class);
        open.putExtra("watch_pkg", pkg);
        open.putExtra("watch_user", user);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(context, pkg.hashCode() + 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.drawable.ic_qs_tile)
                .setContentTitle(Tr.t("Новый пакет"))
                .setContentText(pkg + " · user " + user)
                .setStyle(new Notification.BigTextStyle().bigText(
                        Tr.t("Установлен") + " " + pkg + Tr.t(". «Выдать всё» пишет права, не открывая список.")))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, Tr.t("Выдать всё"), go).build());
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(7000 + Math.abs(pkg.hashCode() % 2000), builder.build());
        }
    }

    private static void note(Context context, String title, String body) {
        Tr.attach(context);
        ensureChannel(context);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.drawable.ic_qs_tile)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(7100, builder.build());
        }
    }

    private static void ensureChannel(Context context) {
        Tr.attach(context);
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL, Tr.t("Выдача"), NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(Tr.t("Новая установка и ответ плитки или макроса"));
        nm.createNotificationChannel(channel);
    }

    private static void reply(Context context, String text) {
        Tr.attach(context);
        String body = clip(text).replace("'", "'\\''");
        RootShell.exec("printf '%s' '" + body + "' > /sdcard/Backup/AppsPermissions.cmd.txt\n"
                + "settings put global s1p_cmd_out \"$(head -c 180 /sdcard/Backup/AppsPermissions.cmd.txt)\"\nexit 0\n", 10);
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 3500 ? text.substring(text.length() - 3500) : text;
    }

    private static boolean safe(String pkg) {
        return pkg != null && pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+");
    }

    public static String script(String pkg, int user, boolean revoke) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\nU=").append(user).append("\npkg=").append(pkg).append("\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("echo \"pkg $pkg user $U\"\n");
        if (revoke) {
            out.append("cmd appops set --user $U \"$pkg\" ACCESS_RESTRICTED_SETTINGS default || true\n");
            out.append("cmd appops set --user $U \"$pkg\" AUTO_REVOKE_PERMISSIONS_IF_UNUSED default || true\n");
            out.append("pm reset-permissions --user $U \"$pkg\" || true\n");
            out.append("pm set-app-links --user $U \"$pkg\" ask || true\n");
            out.append("dumpsys deviceidle whitelist -\"$pkg\" >/dev/null 2>&1 || true\n");
            out.append("echo REVOKE_DONE\nexit 0\n");
            return out.toString();
        }
        out.append("cmd appops set --user $U \"$pkg\" ACCESS_RESTRICTED_SETTINGS allow || true\n");
        out.append("pm set-installer --user $U \"$pkg\" com.android.vending >/dev/null 2>&1 || true\n");
        out.append("echo 'STAGE права'\n");
        out.append("perms=$(dumpsys package --user $U \"$pkg\" 2>/dev/null | tr -d '\\r' | sed -n 's/.*\\(android\\.permission\\.[A-Za-z0-9_.]*\\).*/\\1/p' | sort -u)\n");
        out.append("for perm in $perms; do pm grant --user $U \"$pkg\" \"$perm\" >/dev/null 2>&1 && echo \"OK $perm\" || echo \"NOTE $perm\"; pm set-permission-flags --user $U \"$pkg\" \"$perm\" user-set >/dev/null 2>&1 || true; done\n");
        String[] ops = {
                "SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW",
                "WRITE_SETTINGS", "GET_USAGE_STATS", "MANAGE_EXTERNAL_STORAGE",
                "REQUEST_INSTALL_PACKAGES", "RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND",
                "SYSTEM_EXEMPT_FROM_ACTIVITY_BG_START_RESTRICTION", "TURN_SCREEN_ON",
                "POST_NOTIFICATION", "READ_CLIPBOARD", "READ_CLIPBOARD_IN_BACKGROUND",
                "PROJECT_MEDIA", "MANAGE_MEDIA", "PICTURE_IN_PICTURE", "ACTIVATE_VPN",
                "BACKGROUND_START_ACTIVITY"
        };
        for (int i = 0; i < ops.length; i++) {
            out.append("cmd appops set --user $U \"$pkg\" ").append(ops[i]).append(" allow >/dev/null 2>&1 || true\n");
        }
        out.append("cmd appops set --user $U \"$pkg\" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore >/dev/null 2>&1 || true\n");
        out.append("cmd app_hibernation set-state --user $U \"$pkg\" false >/dev/null 2>&1 || true\n");
        out.append("am set-standby-bucket --user $U \"$pkg\" active >/dev/null 2>&1 || true\n");
        out.append("dumpsys deviceidle whitelist +\"$pkg\" >/dev/null 2>&1 || true\n");
        out.append("cmd deviceidle whitelist +\"$pkg\" >/dev/null 2>&1 || true\n");
        // Страница энергосбережения Oxygen не читает deviceidle. Тумблер живёт в XML.
        out.append("echo 'STAGE белый список'\n");
        out.append("oplusreload=0\n");
        out.append("oplus_put() {\n");
        out.append("  f=\"$1\"; needle=\"$2\"; insert=\"$3\"; end=\"$4\"\n");
        out.append("  if [ ! -f \"$f\" ]; then echo \"OXYGEN нет $f\"; return; fi\n");
        out.append("  if grep -F -q \"$needle\" \"$f\"; then echo \"OXYGEN уже $f\"; return; fi\n");
        out.append("  if ! grep -F -q \"$end\" \"$f\"; then echo \"OXYGEN нет метки $end в $f\"; return; fi\n");
        out.append("  tmp=/data/local/tmp/s1p-oxygen.xml\n");
        out.append("  sed \"s|$end|$insert$end|\" \"$f\" > \"$tmp\" || { echo \"OXYGEN sed $f\"; return; }\n");
        out.append("  if ! grep -F -q \"$needle\" \"$tmp\"; then echo \"OXYGEN sed не вставил $f\"; rm -f \"$tmp\"; return; fi\n");
        out.append("  cat \"$tmp\" > \"$f\"\n");
        out.append("  rm -f \"$tmp\"\n");
        out.append("  oplusreload=1\n");
        out.append("  echo \"OXYGEN записал $f\"\n");
        out.append("}\n");
        out.append("oplus_put /data/oplus/os/battery/startinfo_white.xml 'att=\"'$pkg'\"' '<p att=\"'$pkg'\" />' '</gs>'\n");
        out.append("oplus_put /data/oplus/os/battery/not_restrict.xml 'att=\"'$pkg'\"' '<p att=\"'$pkg'\" />' '</gs>'\n");
        out.append("oplus_put /data/oplus/os/battery/allow_prohibit_app.xml '<allow>'$pkg'</allow>' '<allow>'$pkg'</allow>' '</gs>'\n");
        out.append("oplus_put /data/oplus/os/battery/power_consum_opt_status.xml '<'$pkg'>' '<'$pkg'>9</'$pkg'>' '</pkgStatus>'\n");
        out.append("oplus_put /data/oplus/os/bpm/bpm.xml 'att=\"'$pkg'\"' '<p att=\"'$pkg'\" />' '</gs>'\n");
        out.append("oplus_put /data/oplus/os/bpm/fixedRecord.xml 'pkg=\"'$pkg'\"' '<p pkg=\"'$pkg'\" isClick=\"true\" />' '</freeze>'\n");
        out.append("if [ \"$oplusreload\" = 1 ]; then am force-stop com.oplus.battery >/dev/null 2>&1 || true; am force-stop com.oplus.athena >/dev/null 2>&1 || true; echo \"OXYGEN процессы батареи перезапущены\"; fi\n");
        out.append("content call --uri content://com.oplus.safecenter.provider.permission --method setStartupState --extra pkg:s:\"$pkg\" --extra state:i:1 >/dev/null 2>&1 || true\n");
        out.append("content call --uri content://com.oplus.safecenter.provider.permission --method setHansState --extra pkg:s:\"$pkg\" --extra state:i:0 >/dev/null 2>&1 || true\n");
        out.append("content call --uri content://com.oplus.athena.provider --method addWhiteList --extra pkg:s:\"$pkg\" >/dev/null 2>&1 || true\n");
        out.append("pm set-app-links --user $U \"$pkg\" always >/dev/null 2>&1 || true\n");
        out.append("pm set-app-links-allowed --user $U --package \"$pkg\" true >/dev/null 2>&1 || true\n");
        out.append("pm set-app-links-user-selection --user $U --package \"$pkg\" true all >/dev/null 2>&1 || true\n");
        out.append("pm verify-app-links --re-verify \"$pkg\" >/dev/null 2>&1 || true\n");
        out.append("echo 'STAGE финиш'\n");
        out.append("echo GRANT_DONE\nexit 0\n");
        return out.toString();
    }

    private static String checkScript(String pkg, int user) {
        return "set +e\nU=" + user + "\npkg=" + pkg + "\n"
                + "echo \"id $(id 2>/dev/null)\"\n"
                + "cmd appops get --user $U \"$pkg\" ACCESS_RESTRICTED_SETTINGS\n"
                + "cmd appops get --user $U \"$pkg\" AUTO_REVOKE_PERMISSIONS_IF_UNUSED\n"
                + "cmd appops get --user $U \"$pkg\" USE_FULL_SCREEN_INTENT\n"
                + "cmd appops get --user $U \"$pkg\" SCHEDULE_EXACT_ALARM\n"
                + "dumpsys deviceidle whitelist 2>/dev/null | grep -F \"$pkg\" || echo whitelist нет\n"
                + "pm get-app-links --user $U \"$pkg\" 2>&1 | head -n 12\n"
                + "echo CHECK_DONE\nexit 0\n";
    }

    private static String linkScript(String pkg, int user) {
        return "set +e\nU=" + user + "\npkg=" + pkg + "\n"
                + "pm set-app-links --user $U \"$pkg\" always\n"
                + "pm set-app-links-allowed --user $U --package \"$pkg\" true\n"
                + "pm set-app-links-user-selection --user $U --package \"$pkg\" true all\n"
                + "pm verify-app-links --re-verify \"$pkg\"\n"
                + "pm get-app-links --user $U \"$pkg\"\n"
                + "echo LINKS_DONE\nexit 0\n";
    }
}
