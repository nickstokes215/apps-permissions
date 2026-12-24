package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * Просит права, которые обычное приложение вообще может получить.
 * Красное — система отказала в том, что приложение само запрашивает.
 * Серое — подпись системы: тестер это право не просит и красным его не красит.
 * Жёлтое — режим объявлен, но этот экран его не читает. Это не отказ.
 * Версия 1.2.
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(8));
        root.addView(line("Тестовое приложение", 22, true, 0xFFFFFFFF));
        TextView lead = line("Пакет ru.nickstokes215.testpermissions, версия 1.2. Сначала «Запросить все»: всплывут диалоги опасных прав и, если VPN ещё не разрешён, диалог VPN. Потом в модуле «Выдача привилегий» отметь это приложение и нажми «Выдать выбранным». Вернись сюда.", 14, false, 0xFFB5B5B5);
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
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, AdminRecv.class);
        special("Администратор", dpm != null && dpm.isAdminActive(admin));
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
        boolean signature = level == PermissionInfo.PROTECTION_SIGNATURE;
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
