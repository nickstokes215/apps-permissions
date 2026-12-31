package ru.nickstokes215.appspermissions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Снимки спецдоступа и точечные команды OxygenOS.
 * Скрипты только читают или дописывают. Чужие пакеты не сбрасывают.
 */
public final class OemExtra {

    private OemExtra() {
    }

    public static String snapshotScript(Collection<String> pkgs) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo SNAP-BEGIN\n");
        out.append("if [ -f /sdcard/Backup/AppsPermissions.baseline.txt ]; then\n");
        out.append("  sed 's/^/BASE /' /sdcard/Backup/AppsPermissions.baseline.txt\n");
        out.append("fi\n");
        for (String pkg : pkgs) {
            if (!safe(pkg)) {
                continue;
            }
            out.append("p=").append(pkg).append("\n");
            out.append("bat=0; dumpsys deviceidle whitelist 2>/dev/null | grep -F \" $p\" >/dev/null && bat=1\n");
            out.append("a11y=0; settings get secure enabled_accessibility_services 2>/dev/null | grep -F \"$p/\" >/dev/null && a11y=1\n");
            out.append("nls=0; settings get secure enabled_notification_listeners 2>/dev/null | grep -F \"$p/\" >/dev/null && nls=1\n");
            out.append("op() { cmd appops get --user 0 \"$p\" \"$1\" 2>/dev/null | awk 'NR==1{print $NF}'; }\n");
            out.append("alarm=$(op SCHEDULE_EXACT_ALARM); fsi=$(op USE_FULL_SCREEN_INTENT); overlay=$(op SYSTEM_ALERT_WINDOW); revoke=$(op AUTO_REVOKE_PERMISSIONS_IF_UNUSED); restricted=$(op ACCESS_RESTRICTED_SETTINGS)\n");
            out.append("bucket=$(am get-standby-bucket \"$p\" 2>/dev/null | awk '{print $NF}')\n");
            out.append("echo \"SNAP $p battery=$bat a11y=$a11y nls=$nls alarm=${alarm:-?} fsi=${fsi:-?} overlay=${overlay:-?} revoke=${revoke:-?} restricted=${restricted:-?} bucket=${bucket:-?}\"\n");
        }
        out.append("echo SNAP-END\n");
        out.append("exit 0\n");
        return out.toString();
    }

    public static String saveBaselineScript(String snapText) {
        StringBuilder body = new StringBuilder();
        String[] lines = snapText.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("SNAP ") && !line.startsWith("SNAP-")) {
                body.append(line.substring(5)).append('\n');
            }
        }
        String b64 = android.util.Base64.encodeToString(body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
        return "set +e\nmkdir -p /sdcard/Backup\nprintf '%s' '" + b64
                + "' | base64 -d > /sdcard/Backup/AppsPermissions.baseline.txt\nchmod 0644 /sdcard/Backup/AppsPermissions.baseline.txt\necho BASE-SAVED\nexit 0\n";
    }

    /** Только то, что было включено в эталоне и теперь слетело. */
    public static String diff(String raw) {
        Map<String, String> base = new LinkedHashMap<String, String>();
        Map<String, String> now = new LinkedHashMap<String, String>();
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("BASE ")) {
                put(base, line.substring(5));
            } else if (line.startsWith("SNAP ") && !line.startsWith("SNAP-")) {
                put(now, line.substring(5));
            }
        }
        if (base.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : now.entrySet()) {
            String was = base.get(entry.getKey());
            if (was == null) {
                continue;
            }
            String[] nowParts = entry.getValue().split(" ");
            String[] wasParts = was.split(" ");
            Map<String, String> nowMap = flags(nowParts);
            Map<String, String> wasMap = flags(wasParts);
            for (Map.Entry<String, String> flag : wasMap.entrySet()) {
                String before = flag.getValue();
                String after = nowMap.containsKey(flag.getKey()) ? nowMap.get(flag.getKey()) : "?";
                if (lost(before, after)) {
                    out.append(entry.getKey()).append(' ').append(flag.getKey())
                            .append(" было ").append(before).append(", стало ").append(after).append('\n');
                }
            }
        }
        return out.toString();
    }

    public static String repairScript(String diffText) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        String[] lines = diffText.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) {
                continue;
            }
            String[] parts = line.split(" ");
            if (parts.length < 2 || !safe(parts[0])) {
                continue;
            }
            String pkg = parts[0];
            String flag = parts[1];
            if ("battery".equals(flag)) {
                out.append("dumpsys deviceidle whitelist +").append(pkg).append("\n");
            } else if ("a11y".equals(flag)) {
                out.append("cur=$(settings get secure enabled_accessibility_services 2>/dev/null)\n");
                out.append("comp=$(dumpsys package ").append(pkg).append(" | awk '/AccessibilityService/{print $2; exit}')\n");
                out.append("if [ -n \"$comp\" ]; then case \",$cur,\" in *,$comp,*) ;; *) settings put secure enabled_accessibility_services \"${cur:+$cur:}$comp\";; esac; fi\n");
            } else if ("nls".equals(flag)) {
                out.append("cur=$(settings get secure enabled_notification_listeners 2>/dev/null)\n");
                out.append("comp=$(dumpsys package ").append(pkg).append(" | awk '/NotificationListenerService/{print $2; exit}')\n");
                out.append("if [ -n \"$comp\" ]; then case \",$cur,\" in *,$comp,*) ;; *) settings put secure enabled_notification_listeners \"${cur:+$cur:}$comp\";; esac; echo listener $comp; else echo \"службы слушателя нет ").append(pkg).append("\"; fi\n");
            } else if ("alarm".equals(flag)) {
                out.append("cmd appops set --user 0 ").append(pkg).append(" SCHEDULE_EXACT_ALARM allow\n");
            } else if ("fsi".equals(flag)) {
                out.append("cmd appops set --user 0 ").append(pkg).append(" USE_FULL_SCREEN_INTENT allow\n");
            } else if ("overlay".equals(flag)) {
                out.append("cmd appops set --user 0 ").append(pkg).append(" SYSTEM_ALERT_WINDOW allow\n");
            } else if ("revoke".equals(flag)) {
                out.append("cmd appops set --user 0 ").append(pkg).append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
            } else if ("restricted".equals(flag)) {
                out.append("cmd appops set --user 0 ").append(pkg).append(" ACCESS_RESTRICTED_SETTINGS allow\n");
            }
        }
        out.append("echo REPAIR-DONE\nexit 0\n");
        return out.toString();
    }

    public static String hibernateScript(Collection<String> pkgs) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        for (String pkg : pkgs) {
            if (!safe(pkg)) {
                continue;
            }
            out.append("echo \"==== ").append(pkg).append("\"\n");
            out.append("cmd appops set --user 0 ").append(pkg).append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
            out.append("cmd app_hibernation set-state --user 0 ").append(pkg).append(" false\n");
            out.append("am set-standby-bucket ").append(pkg).append(" active\n");
            out.append("echo hibernate-try ").append(pkg).append("\n");
        }
        out.append("exit 0\n");
        return out.toString();
    }

    public static String restrictedScript(Collection<String> pkgs) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        for (String pkg : pkgs) {
            if (!safe(pkg)) {
                continue;
            }
            out.append("cmd appops set --user 0 ").append(pkg).append(" ACCESS_RESTRICTED_SETTINGS allow\n");
            out.append("cmd appops get --user 0 ").append(pkg).append(" ACCESS_RESTRICTED_SETTINGS\n");
        }
        out.append("exit 0\n");
        return out.toString();
    }

    public static String roleScript(Collection<String> pkgs, String role) {
        String holder = "android.app.role.DIALER";
        if ("sms".equals(role)) {
            holder = "android.app.role.SMS";
        }
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        for (String pkg : pkgs) {
            if (!safe(pkg)) {
                continue;
            }
            out.append("cmd role add-role-holder --user 0 ").append(holder).append(' ').append(pkg).append("\n");
            out.append("echo role ").append(holder).append(' ').append(pkg).append("\n");
        }
        out.append("exit 0\n");
        return out.toString();
    }

    public static String bootScript(Collection<String> pkgs) {
        StringBuilder sh = new StringBuilder();
        sh.append("#!/system/bin/sh\nset +e\n");
        sh.append("# Восстановление после загрузки. Чужие службы не стираются.\n");
        for (String pkg : pkgs) {
            if (!safe(pkg)) {
                continue;
            }
            sh.append("dumpsys deviceidle whitelist +").append(pkg).append("\n");
            sh.append("comp=$(dumpsys package ").append(pkg).append(" | awk '/AccessibilityService/{print $2; exit}')\n");
            sh.append("cur=$(settings get secure enabled_accessibility_services)\n");
            sh.append("if [ -n \"$comp\" ]; then case \",$cur,\" in *,$comp,*) ;; *) settings put secure enabled_accessibility_services \"${cur:+$cur:}$comp\";; esac; fi\n");
        }
        String b64 = android.util.Base64.encodeToString(sh.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
        return "set +e\nmkdir -p /data/adb/service.d\nprintf '%s' '" + b64
                + "' | base64 -d > /data/adb/service.d/apps_permissions.sh\nchmod 755 /data/adb/service.d/apps_permissions.sh\nls -l /data/adb/service.d/apps_permissions.sh\necho BOOT-WROTE\nexit 0\n";
    }

    private static void put(Map<String, String> map, String line) {
        int space = line.indexOf(' ');
        if (space <= 0) {
            return;
        }
        map.put(line.substring(0, space), line.substring(space + 1));
    }

    private static Map<String, String> flags(String[] parts) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        for (int i = 0; i < parts.length; i++) {
            int eq = parts[i].indexOf('=');
            if (eq > 0) {
                map.put(parts[i].substring(0, eq), parts[i].substring(eq + 1));
            }
        }
        return map;
    }

    private static boolean lost(String before, String after) {
        if (before == null || after == null || "?".equals(after) || before.equals(after)) {
            return false;
        }
        String was = before.toLowerCase(Locale.US);
        String now = after.toLowerCase(Locale.US);
        boolean good = "1".equals(was) || "allow".equals(was) || "ignore".equals(was);
        boolean bad = "0".equals(now) || "default".equals(now) || "deny".equals(now) || "ask".equals(now);
        return good && bad;
    }

    private static boolean safe(String pkg) {
        return pkg != null && pkg.matches("[a-zA-Z0-9_\\.]+") && pkg.contains(".");
    }

    public static int countSnap(String raw) {
        int n = 0;
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].trim().startsWith("SNAP ") && !lines[i].trim().startsWith("SNAP-")) {
                n++;
            }
        }
        return n;
    }

    public static ArrayList<String> onlySafe(Collection<String> pkgs) {
        ArrayList<String> out = new ArrayList<String>();
        for (String pkg : pkgs) {
            if (safe(pkg)) {
                out.add(pkg);
            }
        }
        return out;
    }
}
