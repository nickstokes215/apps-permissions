package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Просит права, которые обычное приложение вообще может получить.
 * Красное — система отказала в том, что приложение само запрашивает.
 * Серое — подпись системы: тестер это право не просит и красным его не красит.
 * Жёлтое — режим объявлен, но этот экран его не читает. Это не отказ.
 * Версия 1.5. Кнопка root читает то, чего обычному процессу не видно:
 * белый список, XML Oxygen, корзину и расхождение dumpsys с API.
 */
public final class ProbeActivity extends Activity {

    private static final int ASK = 7;
    private static final int GREEN = 0xFF7DCEA0;
    private static final int RED = 0xFFE74C3C;
    private static final int AMBER = 0xFFF6C445;
    private static final int GRAY = 0xFF8A8A8A;

    private LinearLayout list;
    private boolean asking;
    private boolean vpnQueued;
    private final ArrayList<String> rootLines = new ArrayList<String>();
    private final ArrayList<Integer> rootColors = new ArrayList<Integer>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), statusBar() + dp(8), dp(16), dp(8));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = 0;
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (top < statusBar()) {
                top = statusBar();
            }
            v.setPadding(dp(16), top + dp(8), dp(16), Math.max(dp(8), bottom));
            return insets;
        });
        root.requestApplyInsets();
        root.addView(line("Тестовое приложение", 22, true, 0xFFFFFFFF));
        TextView lead = line("Пакет ru.nickstokes215.testpermissions, версия 1.5. «Запросить все» поднимает диалоги опасных прав и VPN. «Проверить через root» читает белый список, корзину, режимы appops и XML Oxygen. «Экраны прав» открывает системные страницы, которые модуль ставит сам.", 14, false, 0xFFB5B5B5);
        lead.setPadding(0, dp(8), 0, dp(4));
        root.addView(lead);
        TextView legend = line("Красное — реальный отказ в том, что приложение запрашивает. Серое — подпись системы, тестер это не просит. Жёлтое — режим объявлен, но экран его не читает. Жёлтое и серое отказом не являются.", 13, false, 0xFFB5B5B5);
        legend.setPadding(0, 0, 0, dp(8));
        root.addView(legend);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button ask = button("Запросить все");
        ask.setOnClickListener(v -> {
            asking = true;
            vpnQueued = true;
            askNext();
        });
        Button vpn = button("Запросить VPN");
        vpn.setOnClickListener(v -> askVpn());
        buttons.addView(ask, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gap.leftMargin = dp(8);
        buttons.addView(vpn, gap);
        root.addView(buttons);
        LinearLayout extra = new LinearLayout(this);
        extra.setOrientation(LinearLayout.HORIZONTAL);
        extra.setPadding(0, dp(8), 0, 0);
        Button rootBtn = button("Проверить через root");
        rootBtn.setOnClickListener(v -> askRoot());
        Button screens = button("Экраны прав");
        screens.setOnClickListener(v -> openScreens());
        extra.addView(rootBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams extraGap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        extraGap.leftMargin = dp(8);
        extra.addView(screens, extraGap);
        root.addView(extra);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(0xFF000000);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private void askVpn() {
        Intent prepare = VpnService.prepare(this);
        if (prepare == null) {
            Toast.makeText(this, "VPN уже разрешён", Toast.LENGTH_SHORT).show();
            show();
            return;
        }
        try {
            startActivity(prepare);
        } catch (Throwable t) {
            Toast.makeText(this, "Диалог VPN не открылся", Toast.LENGTH_SHORT).show();
        }
    }

    private void askNext() {
        ArrayList<String> need = new ArrayList<String>();
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
                        continue;
                    }
                    try {
                        PermissionInfo meta = pm.getPermissionInfo(perm, 0);
                        if (meta.getProtection() == PermissionInfo.PROTECTION_DANGEROUS) {
                            need.add(perm);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (need.isEmpty()) {
            asking = false;
            if (vpnQueued) {
                vpnQueued = false;
                Intent prepare = VpnService.prepare(this);
                if (prepare != null) {
                    try {
                        startActivity(prepare);
                        Toast.makeText(this, "Диалоги прав кончились. Открыт запрос VPN.", Toast.LENGTH_LONG).show();
                        return;
                    } catch (Throwable ignored) {
                    }
                }
            }
            Toast.makeText(this, "Диалоги кончились. Остальное ставит модуль.", Toast.LENGTH_LONG).show();
            show();
            return;
        }
        int n = Math.min(need.size(), 6);
        String[] batch = new String[n];
        for (int i = 0; i < n; i++) {
            batch[i] = need.get(i);
        }
        requestPermissions(batch, ASK);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (asking) {
            askNext();
        } else {
            show();
        }
    }

    private void show() {
        list.removeAllViews();
        list.addView(head("Проверка через root"));
        if (rootLines.isEmpty()) {
            TextView wait = line("Ещё не запускалась. Кнопка выше просит суперпользователя и читает то, чего этому экрану без root не видно.", 13, false, GRAY);
            wait.setPadding(0, dp(4), 0, dp(4));
            list.addView(wait);
        } else {
            for (int i = 0; i < rootLines.size(); i++) {
                TextView row = line(rootLines.get(i), 13, false, rootColors.get(i).intValue());
                row.setPadding(0, dp(3), 0, dp(3));
                list.addView(row);
            }
        }
        list.addView(head("Проверки, которые экран умеет читать"));
        addReadable();
        ArrayList<TextView> runtime = new ArrayList<TextView>();
        ArrayList<TextView> specials = new ArrayList<TextView>();
        ArrayList<TextView> signature = new ArrayList<TextView>();
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions == null) {
                list.addView(line("Манифест пуст", 14, false, RED));
                return;
            }
            for (int i = 0; i < info.requestedPermissions.length; i++) {
                String perm = info.requestedPermissions[i];
                Row row = classify(pm, perm);
                TextView view = line(row.prefix + "  " + shortName(perm), 13, false, row.color);
                view.setPadding(0, dp(3), 0, dp(3));
                if (row.bucket == 0) {
                    runtime.add(view);
                } else if (row.bucket == 1) {
                    specials.add(view);
                } else {
                    signature.add(view);
                }
            }
        } catch (Throwable t) {
            list.addView(line("Список прав не прочитался", 14, false, RED));
            return;
        }
        if (!runtime.isEmpty()) {
            list.addView(head("Обычные и опасные. Красное здесь — отказ"));
            for (int i = 0; i < runtime.size(); i++) {
                list.addView(runtime.get(i));
            }
        }
        if (!specials.isEmpty()) {
            list.addView(head("Особые режимы. Красное — appops отказал. Жёлтое — экран режим не читает"));
            for (int i = 0; i < specials.size(); i++) {
                list.addView(specials.get(i));
            }
        }
        if (!signature.isEmpty()) {
            list.addView(head("Подпись системы. Тестер это не запрашивает, красным не считается"));
            for (int i = 0; i < signature.size(); i++) {
                list.addView(signature.get(i));
            }
        }
    }

    private void addReadable() {
        special("Поверх других окон", Settings.canDrawOverlays(this));
        special("Изменение настроек", Settings.System.canWrite(this));
        special("Все файлы", Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager());
        AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        special("Точные будильники", alarms != null && Build.VERSION.SDK_INT >= 31 && alarms.canScheduleExactAlarms());
        NotificationManager notes = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean full = notes != null && Build.VERSION.SDK_INT >= 34 && notes.canUseFullScreenIntent();
        special("Полный экран уведомления", full);
        special("Не беспокоить", notes != null && notes.isNotificationPolicyAccessGranted());
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        special("Без оптимизации батареи", power != null && power.isIgnoringBatteryOptimizations(getPackageName()));
        boolean installs = Build.VERSION.SDK_INT >= 26 && getPackageManager().canRequestPackageInstalls();
        special("Установка пакетов", installs);
        special("VPN", VpnService.prepare(this) == null);
        special("Слушатель уведомлений", secureHas("enabled_notification_listeners", ListenService.class));
        special("Специальные возможности", secureHas("enabled_accessibility_services", AccessService.class));
        special("Служба активна", isAccessibilityRunning());
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, AdminRecv.class);
        special("Администратор", dpm != null && dpm.isAdminActive(admin));
        if (Build.VERSION.SDK_INT >= 28) {
            UsageStatsManager usage = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
            int bucket = usage == null ? -1 : usage.getAppStandbyBucket();
            named("Корзина простоя", bucketName(bucket), bucket >= 0 && bucket <= 10);
        }
        named("Простой снят", idleRevokeOff() ? "ignore" : "не ignore", idleRevokeOff());
        named("Фон без ограничений", opAllowed("android:run_any_in_background") ? "allow" : "не allow",
                opAllowed("android:run_any_in_background"));
    }

    /** 0 обычные и опасные, 1 особый режим, 2 подпись системы. */
    private Row classify(PackageManager pm, String perm) {
        boolean granted = checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
        PermissionInfo meta = null;
        try {
            meta = pm.getPermissionInfo(perm, 0);
        } catch (Throwable ignored) {
        }
        int level = meta == null ? -1 : meta.getProtection();
        int flags = 0;
        if (meta != null && Build.VERSION.SDK_INT >= 28) {
            flags = meta.getProtectionFlags();
        }
        boolean dangerous = level == PermissionInfo.PROTECTION_DANGEROUS;
        boolean normal = level == PermissionInfo.PROTECTION_NORMAL;
        boolean signature = level == PermissionInfo.PROTECTION_SIGNATURE
                || level == PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM;
        boolean appop = (flags & PermissionInfo.PROTECTION_FLAG_APPOP) != 0;
        boolean privileged = (flags & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0
                || (flags & PermissionInfo.PROTECTION_FLAG_SYSTEM) != 0
                || (flags & PermissionInfo.PROTECTION_FLAG_DEVELOPMENT) != 0
                || (flags & PermissionInfo.PROTECTION_FLAG_PREINSTALLED) != 0;
        if (dangerous || (normal && !appop)) {
            return granted ? Row.yes(0) : Row.no(0);
        }
        Boolean op = readOp(perm);
        if (op != null) {
            return op.booleanValue() ? Row.yes(1) : Row.no(1);
        }
        if (granted) {
            return Row.yes(appop || !signature ? 1 : 2);
        }
        if (signature || privileged) {
            return new Row(2, GRAY, "подпись");
        }
        if (appop) {
            return new Row(1, AMBER, "не читается");
        }
        return new Row(1, AMBER, "нет проверки");
    }

    /** null — режим этим экраном не читается. Это не отказ. */
    private Boolean readOp(String perm) {
        try {
            String op = AppOpsManager.permissionToOp(perm);
            if (op == null) {
                op = knownOp(perm);
            }
            if (op == null) {
                return null;
            }
            AppOpsManager mgr = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (mgr == null) {
                return null;
            }
            int mode = mgr.unsafeCheckOpNoThrow(op, android.os.Process.myUid(), getPackageName());
            if (mode == AppOpsManager.MODE_ALLOWED) {
                return Boolean.TRUE;
            }
            if (mode == AppOpsManager.MODE_IGNORED || mode == AppOpsManager.MODE_ERRORED) {
                return Boolean.FALSE;
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String knownOp(String perm) {
        if ("android.permission.PICTURE_IN_PICTURE".equals(perm)) {
            return "android:picture_in_picture";
        }
        if ("android.permission.START_FOREGROUND".equals(perm)) {
            return "android:start_foreground";
        }
        if ("android.permission.ADD_VOICEMAIL".equals(perm)) {
            return "android:add_voicemail";
        }
        return null;
    }

    private static String shortName(String perm) {
        int dot = perm.lastIndexOf('.');
        if (dot >= 0 && dot < perm.length() - 1) {
            return perm.substring(dot + 1);
        }
        return perm;
    }

    private boolean secureHas(String key, Class<?> clazz) {
        String raw = Settings.Secure.getString(getContentResolver(), key);
        if (raw == null) {
            return false;
        }
        String component = new ComponentName(this, clazz).flattenToString();
        return raw.contains(component) || raw.contains(clazz.getName());
    }

    private void special(String name, boolean on) {
        TextView row = line((on ? "выдано  " : "нет  ") + name, 16, true, on ? GREEN : RED);
        row.setPadding(0, dp(6), 0, dp(6));
        list.addView(row);
    }

    private void named(String name, String value, boolean ok) {
        TextView row = line((ok ? "выдано  " : "нет  ") + name + "  " + value, 16, true, ok ? GREEN : AMBER);
        row.setPadding(0, dp(6), 0, dp(6));
        list.addView(row);
    }

    private static String bucketName(int bucket) {
        if (bucket < 0) {
            return "не прочиталась";
        }
        if (bucket <= 5) {
            return bucket + " исключение";
        }
        if (bucket <= 10) {
            return bucket + " активная";
        }
        if (bucket <= 20) {
            return bucket + " рабочий набор";
        }
        if (bucket <= 30) {
            return bucket + " частая";
        }
        if (bucket <= 40) {
            return bucket + " редкая";
        }
        return bucket + " ограниченная";
    }

    private boolean idleRevokeOff() {
        try {
            AppOpsManager mgr = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (mgr == null) {
                return false;
            }
            int mode = mgr.unsafeCheckOpNoThrow("android:auto_revoke_permissions_if_unused",
                    Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_IGNORED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean opAllowed(String op) {
        try {
            AppOpsManager mgr = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (mgr == null) {
                return false;
            }
            return mgr.unsafeCheckOpNoThrow(op, Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void askRoot() {
        Toast.makeText(this, "Запрос root. Если KernelSU спросит — разреши.", Toast.LENGTH_SHORT).show();
        final String script = rootScript();
        new Thread(() -> {
            String out = runSu(script);
            runOnUiThread(() -> {
                rootLines.clear();
                rootColors.clear();
                parseRoot(out);
                show();
            });
        }).start();
    }

    private String rootScript() {
        String pkg = getPackageName();
        return "set +e\n"
                + "id\n"
                + "pkg=" + pkg + "\n"
                + "if dumpsys deviceidle whitelist 2>/dev/null | grep -q \"$pkg\"; then echo WL yes; else echo WL no; fi\n"
                + "bucket=$(am get-standby-bucket \"$pkg\" 2>/dev/null | tr -d '\\r' | head -n 1)\n"
                + "echo \"BUCKET ${bucket:-нет}\"\n"
                + "for op in AUTO_REVOKE_PERMISSIONS_IF_UNUSED RUN_IN_BACKGROUND RUN_ANY_IN_BACKGROUND "
                + "BACKGROUND_START_ACTIVITY SYSTEM_EXEMPT_FROM_ACTIVITY_BG_START_RESTRICTION ACTIVATE_VPN "
                + "ACCESS_RESTRICTED_SETTINGS; do\n"
                + "  line=$(cmd appops get --user 0 \"$pkg\" \"$op\" 2>&1 | tr '\\n' ' ')\n"
                + "  echo \"OP $op $line\"\n"
                + "done\n"
                + "for f in /data/oplus/os/battery/startinfo_white.xml /data/oplus/os/battery/not_restrict.xml "
                + "/data/oplus/os/battery/allow_prohibit_app.xml /data/oplus/os/battery/power_consum_opt_status.xml "
                + "/data/oplus/os/bpm/bpm.xml; do\n"
                + "  base=$(basename \"$f\")\n"
                + "  if [ ! -f \"$f\" ]; then echo \"OXY miss $base\"; continue; fi\n"
                + "  if grep -q \"$pkg\" \"$f\"; then echo \"OXY yes $base\"; else echo \"OXY no $base\"; fi\n"
                + "done\n"
                + "dumpsys package \"$pkg\" | tr -d '\\r' | grep 'android.permission.' | while read -r line; do\n"
                + "  case \"$line\" in\n"
                + "    *granted=true*) echo \"SIG yes $line\" ;;\n"
                + "    *granted=false*) echo \"SIG no $line\" ;;\n"
                + "  esac\n"
                + "done\n"
                + "echo ROOT_END\n";
    }

    private void parseRoot(String out) {
        if (out == null || out.length() == 0 || !out.contains("ROOT_END")) {
            addRoot("Root не запустился или оборвался. Разреши пакет в KernelSU и нажми ещё раз.", RED);
            if (out != null && out.length() > 0) {
                String tail = out.length() > 180 ? out.substring(0, 180) : out;
                addRoot(tail.replace('\n', ' '), GRAY);
            }
            return;
        }
        boolean rooted = out.contains("uid=0");
        addRoot(rooted ? "Root есть, чтение прошло от uid 0." : "Root не дали. Строки ниже могут быть пустыми.",
                rooted ? GREEN : RED);
        String[] lines = out.split("\n");
        int sigYes = 0;
        int sigNo = 0;
        int mismatch = 0;
        ArrayList<String> odd = new ArrayList<String>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("WL ")) {
                boolean yes = line.endsWith("yes");
                addRoot(yes ? "Белый список батареи: да" : "Белый список батареи: нет", yes ? GREEN : AMBER);
            } else if (line.startsWith("BUCKET ")) {
                addRoot("Корзина через am: " + line.substring("BUCKET ".length()), GREEN);
            } else if (line.startsWith("OP ")) {
                addRoot(opLine(line), opOk(line) ? GREEN : AMBER);
            } else if (line.startsWith("OXY ")) {
                addRoot(oxyLine(line), oxyColor(line));
            } else if (line.startsWith("SIG yes ")) {
                sigYes++;
                String perm = permOf(line);
                if (perm != null && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                    mismatch++;
                    if (odd.size() < 8) {
                        odd.add(shortName(perm));
                    }
                }
            } else if (line.startsWith("SIG no ")) {
                sigNo++;
            }
        }
        addRoot("dumpsys: выдано " + sigYes + ", не выдано " + sigNo, sigYes > 0 ? GREEN : AMBER);
        if (mismatch == 0) {
            addRoot("Расхождений dumpsys и API нет: что выдано, то экран тоже видит.", GREEN);
        } else {
            StringBuilder msg = new StringBuilder();
            msg.append("API ещё не видит ").append(mismatch).append(": ");
            for (int i = 0; i < odd.size(); i++) {
                if (i > 0) {
                    msg.append(", ");
                }
                msg.append(odd.get(i));
            }
            addRoot(msg.toString(), AMBER);
        }
    }

    private static String opLine(String line) {
        String rest = line.substring(3).trim();
        int space = rest.indexOf(' ');
        String name = space < 0 ? rest : rest.substring(0, space);
        String mode = space < 0 ? "" : rest.substring(space + 1);
        if ("AUTO_REVOKE_PERMISSIONS_IF_UNUSED".equals(name)) {
            return mode.contains("ignore") ? "Простой через root: снят" : "Простой через root: не снят";
        }
        boolean allow = mode.contains(": allow") || mode.contains(":allow");
        return (allow ? "режим allow  " : "режим не allow  ") + name;
    }

    private static boolean opOk(String line) {
        if (line.contains("AUTO_REVOKE_PERMISSIONS_IF_UNUSED")) {
            return line.contains("ignore");
        }
        return line.contains(": allow") || line.contains(":allow");
    }

    private static String oxyLine(String line) {
        if (line.startsWith("OXY yes ")) {
            return "Oxygen содержит пакет: " + line.substring("OXY yes ".length());
        }
        if (line.startsWith("OXY miss ")) {
            return "Файла нет, это не Oxygen: " + line.substring("OXY miss ".length());
        }
        return "Oxygen без пакета: " + line.substring("OXY no ".length());
    }

    private static int oxyColor(String line) {
        if (line.startsWith("OXY yes ")) {
            return GREEN;
        }
        if (line.startsWith("OXY miss ")) {
            return GRAY;
        }
        return AMBER;
    }

    private static String permOf(String line) {
        int at = line.indexOf("android.permission.");
        if (at < 0) {
            return null;
        }
        int end = at;
        while (end < line.length()) {
            char c = line.charAt(end);
            if (c == ':' || c == ' ') {
                break;
            }
            end++;
        }
        return line.substring(at, end);
    }

    private void addRoot(String text, int color) {
        rootLines.add(text);
        rootColors.add(Integer.valueOf(color));
    }

    private String runSu(String script) {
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
                boolean finished = process.waitFor(25, java.util.concurrent.TimeUnit.SECONDS);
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

    private void openScreens() {
        String[] labels = {
                "Администратор устройства",
                "Специальные возможности",
                "Служба этого приложения",
                "Слушатель уведомлений",
                "Поверх других окон",
                "Все файлы",
                "Энергосбережение",
                "Точные будильники",
                "Не беспокоить",
                "Изменение настроек",
                "Данные об использовании"
        };
        new AlertDialog.Builder(this)
                .setTitle("Экраны прав")
                .setItems(labels, (dialog, which) -> openScreen(which))
                .show();
    }

    private void openScreen(int which) {
        try {
            Intent intent;
            Uri pkg = Uri.parse("package:" + getPackageName());
            switch (which) {
                case 0:
                    intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                    intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, new ComponentName(this, AdminRecv.class));
                    intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Тестовое приложение. Нужно только чтобы пункт администратора можно было включить руками.");
                    break;
                case 1:
                    intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                    break;
                case 2:
                    intent = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS");
                    intent.putExtra("android.intent.extra.COMPONENT_NAME",
                            new ComponentName(this, AccessService.class).flattenToString());
                    break;
                case 3:
                    intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                    break;
                case 4:
                    intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg);
                    break;
                case 5:
                    intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg);
                    break;
                case 6:
                    intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg);
                    break;
                case 7:
                    intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg);
                    break;
                case 8:
                    intent = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
                    break;
                case 9:
                    intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg);
                    break;
                default:
                    intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                    break;
            }
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "Этот экран прошивка не открыла", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView head(String text) {
        TextView view = line(text, 15, true, 0xFFFFFFFF);
        view.setPadding(0, dp(14), 0, dp(4));
        return view;
    }

    private TextView line(String text, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        return view;
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) {
            return getResources().getDimensionPixelSize(id);
        }
        return dp(24);
    }

    private boolean isAccessibilityRunning() {
        try {
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            if (am == null) {
                return false;
            }
            java.util.List<android.accessibilityservice.AccessibilityServiceInfo> list =
                    am.getEnabledAccessibilityServiceList(
                            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
            if (list == null) {
                return false;
            }
            String name = AccessService.class.getName();
            for (int i = 0; i < list.size(); i++) {
                android.accessibilityservice.AccessibilityServiceInfo info = list.get(i);
                if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null
                        && name.equals(info.getResolveInfo().serviceInfo.name)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class Row {
        final int bucket;
        final int color;
        final String prefix;

        Row(int bucket, int color, String prefix) {
            this.bucket = bucket;
            this.color = color;
            this.prefix = prefix;
        }

        static Row yes(int bucket) {
            return new Row(bucket, GREEN, "выдано");
        }

        static Row no(int bucket) {
            return new Row(bucket, RED, "нет");
        }
    }
}
