package ru.nickstokes215.testpermissions;

import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.MediaStore;
import android.provider.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Полигон стенда. Кнопки сами ничего не включают, пока их не нажать.
 * Счётчик и сверка после ребута пишут файл, а не только строку на экране.
 */
public final class Bench {

    static final String TICK = "ru.nickstokes215.testpermissions.SURVIVE";
    static final String BAL = "ru.nickstokes215.testpermissions.BAL";
    static final String FSI = "ru.nickstokes215.testpermissions.FSI15";
    private static final String LOG = "/sdcard/Download/TestPermissions-survive.log";

    private Bench() {
    }

    static void start(Context context, int minutes) {
        Tr.attach(context);
        context.getSharedPreferences("probe", Context.MODE_PRIVATE).edit()
                .putBoolean("survive_on", true)
                .putInt("survive_every", minutes)
                .putInt("survive_pid", Process.myPid())
                .apply();
        Intent go = new Intent(context, SurviveService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(go);
            } else {
                context.startService(go);
            }
        } catch (Throwable t) {
            LiveLab.report(Tr.t("Счётчик не стартовал: ") + t.getClass().getSimpleName());
            return;
        }
        arm(context, minutes);
        stamp(context, "start " + minutes + " min pid " + Process.myPid());
        LiveLab.report(Tr.t("Счётчик: пинг каждые ") + minutes + Tr.t(" мин. Погаси экран и не смахивай из недавних."));
    }

    static void stop(Context context) {
        Tr.attach(context);
        context.getSharedPreferences("probe", Context.MODE_PRIVATE).edit().putBoolean("survive_on", false).apply();
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) {
            alarms.cancel(tick(context));
        }
        context.stopService(new Intent(context, SurviveService.class));
        stamp(context, "stop");
        LiveLab.report(Tr.t("Счётчик остановлен."));
    }

    static void onTick(Context context) {
        Tr.attach(context);
        boolean on = context.getSharedPreferences("probe", Context.MODE_PRIVATE).getBoolean("survive_on", false);
        int old = context.getSharedPreferences("probe", Context.MODE_PRIVATE).getInt("survive_pid", -1);
        int now = Process.myPid();
        String line = stamp(context, "tick pid " + now + (old == now ? " same" : " NEW was " + old));
        notify(context, "survive", Tr.t("Счётчик фона"), line);
        if (!on) {
            return;
        }
        int minutes = context.getSharedPreferences("probe", Context.MODE_PRIVATE).getInt("survive_every", 1);
        arm(context, minutes);
    }

    static void onBal(Context context) {
        Tr.attach(context);
        Intent open = new Intent(context, ProbeActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("bal", true);
        try {
            context.startActivity(open);
            notify(context, "bal", Tr.t("Окно из фона"), Tr.t("startActivity принят. Если экрана нет, система проглотила запуск."));
            LiveLab.report(Tr.t("BAL: startActivity из приёмника не бросил исключение."));
        } catch (Throwable t) {
            String why = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " " + t.getMessage());
            notify(context, "bal", Tr.t("Окно из фона отказано"), why);
            LiveLab.report(Tr.t("BAL отказ: ") + why);
        }
    }

    static void armBal(Context context) {
        Tr.attach(context);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            LiveLab.report(Tr.t("BAL: AlarmManager нет."));
            return;
        }
        long when = System.currentTimeMillis() + 10000L;
        Intent intent = new Intent(context, SurviveTick.class);
        intent.setAction(BAL);
        PendingIntent pi = PendingIntent.getBroadcast(context, 77, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            LiveLab.report(Tr.t("Окно через 10 с. Сверни стенд сейчас. Уведомление скажет, пустила ли система."));
        } catch (Throwable t) {
            LiveLab.report(Tr.t("BAL будильник не встал: ") + t.getClass().getSimpleName());
        }
    }

    static void armFsi(Context context) {
        Tr.attach(context);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        long when = System.currentTimeMillis() + 15000L;
        Intent intent = new Intent(context, SurviveTick.class);
        intent.setAction(FSI);
        PendingIntent pi = PendingIntent.getBroadcast(context, 78, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            LiveLab.report(Tr.t("Полный экран через 15 с. Погаси экран и не смахивай стенд."));
        } catch (Throwable t) {
            LiveLab.report(Tr.t("FSI будильник не встал: ") + t.getClass().getSimpleName());
        }
    }

    static void onFsi(Context context) {
        Tr.attach(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("tp_fsi15", Tr.t("Полный экран"), NotificationManager.IMPORTANCE_HIGH));
        }
        Intent launch = new Intent(context, LiveFsiActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent full = PendingIntent.getActivity(context, 79, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean can = true;
        if (Build.VERSION.SDK_INT >= 34) {
            can = nm.canUseFullScreenIntent();
        }
        Notification.Builder builder = new Notification.Builder(context, "tp_fsi15")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(Tr.t("Входящий, проверка"))
                .setContentText(can ? Tr.t("USE_FULL_SCREEN_INTENT выдан") : Tr.t("полного экрана нет, это heads-up"))
                .setCategory(Notification.CATEGORY_CALL)
                .setFullScreenIntent(full, true)
                .setContentIntent(full)
                .setAutoCancel(true);
        nm.notify(7815, builder.build());
        LiveLab.report(can ? Tr.t("FSI уведомление поставлено.") : Tr.t("FSI: права нет, уведомление всё равно ушло."));
    }

    static void matrix(android.app.Activity activity) {
        Tr.attach(activity);
        new Thread(() -> {
            StringBuilder left = new StringBuilder();
            left.append("API\n");
            left.append("POST_NOTIFICATIONS ").append(yes(activity, android.Manifest.permission.POST_NOTIFICATIONS)).append('\n');
            left.append("SCHEDULE_EXACT_ALARM ").append(exact(activity)).append('\n');
            left.append("USE_FULL_SCREEN_INTENT ").append(fsi(activity)).append('\n');
            left.append("battery ignore ").append(ignore(activity)).append('\n');
            left.append("standby ").append(bucket(activity)).append('\n');
            left.append("overlay ").append(op(activity, AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW)).append('\n');
            String right = root(rootDump(activity.getPackageName()), 20);
            if (right == null) {
                right = "root не ответил";
            }
            LiveLab.report(left + "\nROOT\n" + clip(right));
        }, "matrix").start();
        LiveLab.report(Tr.t("Матрица считается. Слева API пакета, справа root."));
    }

    static void snapshot(android.app.Activity activity) {
        Tr.attach(activity);
        new Thread(() -> {
            String body = root(rootDump(activity.getPackageName()), 20);
            if (body == null) {
                body = "root не ответил\n";
            }
            String head = "when " + System.currentTimeMillis() + "\n" + body;
            write(new File(activity.getFilesDir(), "rights-before.txt"), head);
            write(new File("/sdcard/Download/TestPermissions-rights.txt"), head);
            LiveLab.report(Tr.t("Эталон прав записан. Перезагрузи телефон и открой стенд: сверка сама подсветит откат."));
        }, "snap").start();
    }

    static void onBoot(Context context) {
        Tr.attach(context);
        File file = new File(context.getFilesDir(), "rights-before.txt");
        if (!file.isFile()) {
            return;
        }
        String before;
        try {
            before = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return;
        }
        String now = root(rootDump(context.getPackageName()), 25);
        if (now == null) {
            now = "";
        }
        String diff = differ(before, now);
        write(new File(context.getFilesDir(), "rights-diff.txt"), diff);
        if (diff.contains("ОТКАТ")) {
            notify(context, "diff", Tr.t("После ребута права откатились"), clip(diff));
        }
    }

    static void showDiff(android.app.Activity activity) {
        Tr.attach(activity);
        File file = new File(activity.getFilesDir(), "rights-diff.txt");
        if (!file.isFile()) {
            LiveLab.report(Tr.t("Сверки ещё нет. Сними эталон и перезагрузи телефон."));
            return;
        }
        try {
            LiveLab.report(new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (Throwable t) {
            LiveLab.report(Tr.t("Сверку не прочитал: ") + t.getClass().getSimpleName());
        }
    }

    static void photos(android.app.Activity activity) {
        Tr.attach(activity);
        int images = count(activity, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        int videos = count(activity, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        String imagesPerm = yes(activity, android.Manifest.permission.READ_MEDIA_IMAGES);
        String partial = yes(activity, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        String mode = op(activity, "android:read_media_visual_user_selected");
        String verdict;
        if ("да".equals(imagesPerm) && !"да".equals(partial)) {
            verdict = Tr.t("Похоже на полный доступ: READ_MEDIA_IMAGES есть, выборочное не выдано.");
        } else if ("да".equals(partial) && !"да".equals(imagesPerm)) {
            verdict = Tr.t("Ловушка: выборочные фото. Счётчик ниже — только то, что пользователь отметил.");
        } else {
            verdict = Tr.t("Смотри пару разрешений: полный и выборочный не должны быть выданы вместе как «вся галерея».");
        }
        LiveLab.report(Tr.t("Фото в MediaStore: ") + images + Tr.t(", видео: ") + videos
                + "\nREAD_MEDIA_IMAGES " + imagesPerm
                + "\nREAD_MEDIA_VISUAL_USER_SELECTED " + partial
                + "\nappop " + mode + "\n" + verdict);
    }

    static void sideload(android.app.Activity activity) {
        Tr.attach(activity);
        String installer = "?";
        String originating = "";
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                InstallSourceInfo info = activity.getPackageManager().getInstallSourceInfo(activity.getPackageName());
                installer = String.valueOf(info.getInstallingPackageName());
                originating = String.valueOf(info.getOriginatingPackageName());
            } else {
                installer = String.valueOf(activity.getPackageManager().getInstallerPackageName(activity.getPackageName()));
            }
        } catch (Throwable t) {
            installer = t.getClass().getSimpleName();
        }
        String restricted = op(activity, "android:access_restricted_settings");
        boolean play = "com.android.vending".equals(installer);
        LiveLab.report(Tr.t("Установщик: ") + installer
                + (originating.length() == 0 ? "" : "\n" + Tr.t("источник: ") + originating)
                + "\nACCESS_RESTRICTED_SETTINGS " + restricted
                + "\n" + (play
                ? Tr.t("Пакет числится из Play. Экран спецвозможностей обычно открыт.")
                : Tr.t("Sideload. Пока appop не allow, спецвозможности и слушатель уведомлений система режет."))
                + "\n" + Tr.t("Слушатель: ") + Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                + "\n" + Tr.t("Спецвозможности: ") + Settings.ACTION_ACCESSIBILITY_SETTINGS);
    }

    static String readLog() {
        File file = new File(LOG);
        if (!file.isFile()) {
            return Tr.t("Меток ещё нет.");
        }
        try {
            String all = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            return all.length() > 1800 ? all.substring(all.length() - 1800) : all;
        } catch (Throwable t) {
            return t.getClass().getSimpleName();
        }
    }

    private static void arm(Context context, int minutes) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        long when = System.currentTimeMillis() + minutes * 60_000L;
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, tick(context));
        } catch (Throwable t) {
            LiveLab.report(Tr.t("Пинг не встал: ") + t.getClass().getSimpleName());
        }
    }

    private static PendingIntent tick(Context context) {
        Intent intent = new Intent(context, SurviveTick.class);
        intent.setAction(TICK);
        return PendingIntent.getBroadcast(context, 76, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String stamp(Context context, String what) {
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                + " " + what;
        write(new File(LOG), line + "\n");
        return line;
    }

    private static void write(File file, String text) {
        try {
            File parent = file.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            boolean append = file.getName().endsWith(".log");
            FileOutputStream raw = new FileOutputStream(file, append);
            raw.write(text.getBytes(StandardCharsets.UTF_8));
            raw.close();
        } catch (Throwable ignored) {
        }
    }

    private static String root(String script, int timeoutSec) {
        String[] bins = {"su", "/system/bin/su", "/debug_ramdisk/su", "/data/adb/ksu/bin/su", "/data/adb/magisk/su"};
        for (int i = 0; i < bins.length; i++) {
            try {
                java.lang.Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                StringBuilder buf = new StringBuilder();
                Thread reader = new Thread(() -> {
                    try {
                        byte[] raw = new byte[2048];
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
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(Math.max(5, timeoutSec), java.util.concurrent.TimeUnit.SECONDS);
                reader.join(1200);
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
        return "root не ответил\n";
    }

    private static String rootDump(String pkg) {
        return "set +e\npkg=" + pkg + "\n"
                + "echo PKG $pkg\n"
                + "id\n"
                + "for op in SCHEDULE_EXACT_ALARM USE_FULL_SCREEN_INTENT SYSTEM_ALERT_WINDOW "
                + "AUTO_REVOKE_PERMISSIONS_IF_UNUSED ACCESS_RESTRICTED_SETTINGS RUN_ANY_IN_BACKGROUND "
                + "READ_MEDIA_VISUAL_USER_SELECTED; do\n"
                + "  echo \"OP $op $(cmd appops get \"$pkg\" $op 2>&1 | tr '\\n' ' ')\"\n"
                + "done\n"
                + "dumpsys deviceidle whitelist 2>/dev/null | grep -F \"$pkg\" || echo whitelist нет\n"
                + "dumpsys package \"$pkg\" 2>/dev/null | grep -E 'android.permission.(POST_NOTIFICATIONS|SCHEDULE_EXACT_ALARM|USE_FULL_SCREEN_INTENT|SYSTEM_ALERT_WINDOW|READ_MEDIA_IMAGES)[: ].*granted=' | head -n 12\n"
                + "exit 0\n";
    }

    private static String differ(String before, String now) {
        String[] lines = before.split("\n");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (!line.startsWith("OP ") && !line.startsWith("whitelist") && !line.contains("granted=")) {
                continue;
            }
            if (!now.contains(line)) {
                out.append("ОТКАТ ").append(line).append('\n');
            }
        }
        if (out.length() == 0) {
            out.append("совпало с эталоном\n");
        }
        return out.toString();
    }

    private static String yes(Context context, String perm) {
        try {
            return context.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED ? "да" : "нет";
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String exact(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return "?";
        }
        if (Build.VERSION.SDK_INT >= 31) {
            return alarms.canScheduleExactAlarms() ? "да" : "нет";
        }
        return "да";
    }

    private static String fsi(Context context) {
        if (Build.VERSION.SDK_INT < 34) {
            return "да";
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.canUseFullScreenIntent() ? "да" : "нет";
    }

    private static String ignore(Context context) {
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return power != null && power.isIgnoringBatteryOptimizations(context.getPackageName()) ? "да" : "нет";
    }

    private static String bucket(Context context) {
        UsageStatsManager usage = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usage == null) {
            return "?";
        }
        return String.valueOf(usage.getAppStandbyBucket());
    }

    private static String op(Context context, String name) {
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            int mode = ops.unsafeCheckOpNoThrow(name, Process.myUid(), context.getPackageName());
            if (mode == AppOpsManager.MODE_ALLOWED) return "allow";
            if (mode == AppOpsManager.MODE_IGNORED) return "ignore";
            if (mode == AppOpsManager.MODE_ERRORED) return "deny";
            if (mode == AppOpsManager.MODE_DEFAULT) return "default";
            return String.valueOf(mode);
        } catch (Throwable t) {
            return "?";
        }
    }

    private static int count(Context context, Uri uri) {
        android.database.Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(uri, new String[] {"_id"}, null, null, null);
            return cursor == null ? -1 : cursor.getCount();
        } catch (Throwable t) {
            return -1;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 900 ? text.substring(0, 900) : text;
    }

    private static void notify(Context context, String channel, String title, String body) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(channel, title, NotificationManager.IMPORTANCE_HIGH));
        }
        Notification.Builder builder = new Notification.Builder(context, channel)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true);
        nm.notify(7900 + Math.abs(channel.hashCode() % 40), builder.build());
    }
}
