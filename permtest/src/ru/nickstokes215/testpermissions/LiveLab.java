package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.usage.UsageStatsManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Живые проверки фона. Кнопки ничего не включают сами, пока их не нажать.
 * Результат пишется в карточку и переживает поворот, пока жив процесс.
 */
public final class LiveLab {

    public static final int REQ_CAM = 8802;
    public static final int REQ_LOC = 8803;
    public static final int REQ_PHOTO = 8804;

    private static final StringBuilder LOG = new StringBuilder();
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static TextView out;
    private static TextView listener;
    private static String pending = "";
    private static View overlay;
    private static CameraDevice camera;
    private static AudioRecord mic;

    private LiveLab() {
    }

    public static void mount(Activity activity, LinearLayout page, boolean detailed) {
        Tr.attach(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        View rule = new View(activity);
        rule.setBackgroundColor(0xFF2A2A2A);
        root.addView(rule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1)));
        TextView title = label(activity, Tr.t("Фоновая активность"), 18, true, 0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(activity, 6));
        root.addView(title);
        root.addView(label(activity, detailed
                ? Tr.t("Это не выдача прав, а проверка, пускает ли система этот пакет в фон. Службы specialUse, dataSync и connectedDevice стартуют на две секунды. Исключение ForegroundServiceStartNotAllowedException и отказ типа пишутся сюда, а не тостом. Точный будильник ставится на +10 секунд, в строке будет фактическая задержка. Рядом читаются корзина App Standby, игнор оптимизации батареи, автоотзыв и флаг гибернации, если прошивка отдаёт его обычному пакету. Полноэкранный интент ждёт 5 секунд: за это время погаси экран. Уведомления ниже другие: тихое, heads-up, закреплённое и с кнопкой. Если слушатель этого пакета включён, мини-лог показывает чужие уведомления. Буфер проверяется сразу и через 4 секунды после сворачивания, из недавних пакет не смахивать. Оверлей — маленькое окно, его можно перетащить. FLAG_SECURE закрывает это окно от скриншота. Запись идёт в /sdcard/Download и в корень /sdcard. Частичные фото — режим Android READ_MEDIA_VISUAL_USER_SELECTED. Геолокация из фона ждёт 10 секунд после сворачивания. Камера и микрофон открываются на полторы секунды, чтобы зажглась зелёная точка.")
                : Tr.t("Службы, будильник +10 с, корзина батареи, полный экран, уведомления, буфер, оверлей, файлы, фон геолокации, камера и микрофон."),
                14, false, 0xFFB5B5B5));
        out = label(activity, LOG.length() == 0 ? Tr.t("Журнал пуст.") : LOG.toString().trim(), 13, false, 0xFFD7E6D4);
        out.setTypeface(android.graphics.Typeface.MONOSPACE);
        out.setTextIsSelectable(true);
        root.addView(out);

        head(activity, root, Tr.t("Службы"));
        if (detailed) {
            hint(activity, root, Tr.t("Каждая кнопка на две секунды поднимает foreground service своего типа. specialUse, dataSync и connectedDevice проверяют, не закрыт ли старт из фона. location, microphone и camera ещё и просят соответствующий тип службы. Отказ пишется в журнал выше, не только тостом."));
        }
        pair(activity, root,
                button(activity, "specialUse", v -> startFg(activity, "specialUse")),
                button(activity, "dataSync", v -> startFg(activity, "dataSync")));
        pair(activity, root,
                button(activity, "connectedDevice", v -> startFg(activity, "connectedDevice")),
                button(activity, activity.getString(R.string.bench_loc), v -> startFg(activity, "location")));
        pair(activity, root,
                button(activity, activity.getString(R.string.bench_mic), v -> startFg(activity, "microphone")),
                button(activity, activity.getString(R.string.bench_cam), v -> startFg(activity, "camera")));

        head(activity, root, Tr.t("Будильник и ограничения"));
        if (detailed) {
            hint(activity, root, Tr.t("«Будильник +10 с» ставит точный alarm и пишет, насколько он опоздал. «Корзина и гибернация» только читает App Standby, игнор батареи, автоотзыв и флаг гибернации. Ничего не включает."));
        }
        pair(activity, root,
                button(activity, Tr.t("Будильник +10 с"), v -> armAlarm(activity)),
                button(activity, Tr.t("Корзина и гибернация"), v -> readLimits(activity)));

        head(activity, root, Tr.t("Полный экран и уведомления"));
        if (detailed) {
            hint(activity, root, Tr.t("«Полный экран через 5 с» даёт время погасить экран и пытается поднять интерфейс поверх блокировки. «Тихое» без звука. Heads-up — высокая важность. «Закреплённое» нельзя смахнуть, пока стенд сам его не снимет. «С кнопкой» добавляет действие. «Лог слушателя» показывает заголовки, если служба доступа к уведомлениям включена."));
        }
        pair(activity, root,
                button(activity, Tr.t("Полный экран через 5 с"), v -> armFullScreen(activity)),
                button(activity, Tr.t("Тихое"), v -> postKind(activity, "silent")));
        pair(activity, root,
                button(activity, "Heads-up", v -> postKind(activity, "heads")),
                button(activity, Tr.t("Закреплённое"), v -> postKind(activity, "ongoing")));
        pair(activity, root,
                button(activity, Tr.t("С кнопкой"), v -> postKind(activity, "action")),
                button(activity, Tr.t("Лог слушателя"), v -> refreshListener()));
        listener = label(activity, ListenService.dump(), 13, false, 0xFFB5B5B5);
        listener.setTextIsSelectable(true);
        root.addView(listener);

        head(activity, root, Tr.t("Буфер, оверлей, захват"));
        if (detailed) {
            hint(activity, root, Tr.t("«Буфер сейчас» читает clipboard сразу. «Буфер через 4 с» — после сворачивания: из недавних стенд не смахивать. Оверлей — маленькое перетаскиваемое окно, ему нужен показ поверх других. FLAG_SECURE прячет это окно от скриншота."));
        }
        pair(activity, root,
                button(activity, Tr.t("Буфер сейчас"), v -> clipNow(activity)),
                button(activity, Tr.t("Буфер через 4 с"), v -> clipLater(activity)));
        pair(activity, root,
                button(activity, Tr.t("Показать оверлей"), v -> showOverlay(activity)),
                button(activity, Tr.t("Убрать оверлей"), v -> hideOverlay(activity)));
        root.addView(wide(activity, button(activity, "FLAG_SECURE", v -> toggleSecure(activity))));

        head(activity, root, Tr.t("Хранилище и фото"));
        if (detailed) {
            hint(activity, root, Tr.t("Запись и чтение в Download и в корень /sdcard проверяют, пускает ли система файл вне своего каталога. «Статус хранилища» показывает, есть ли доступ ко всем файлам. «Частичные фото» смотрит, не урезан ли доступ до выбранных снимков."));
        }
        pair(activity, root,
                button(activity, Tr.t("Запись Download"), v -> writeFile(activity, new File("/sdcard/Download/TestPermissions-live.txt"))),
                button(activity, Tr.t("Чтение Download"), v -> readFile(activity, new File("/sdcard/Download/TestPermissions-live.txt"))));
        pair(activity, root,
                button(activity, Tr.t("Запись /sdcard"), v -> writeFile(activity, new File("/sdcard/TestPermissions-live.txt"))),
                button(activity, Tr.t("Чтение /sdcard"), v -> readFile(activity, new File("/sdcard/TestPermissions-live.txt"))));
        pair(activity, root,
                button(activity, Tr.t("Статус хранилища"), v -> storageStatus(activity)),
                button(activity, Tr.t("Частичные фото"), v -> askPhotos(activity)));

        head(activity, root, Tr.t("Геолокация, камера, микрофон"));
        if (detailed) {
            hint(activity, root, Tr.t("«Геолокация через 10 с» ждёт, пока стенд уйдёт в фон, и пробует точку. «Камера и микрофон» открываются ненадолго: если системе это можно, загорается индикатор. Это проверка доступа, не запись ролика."));
        }
        pair(activity, root,
                button(activity, Tr.t("Геолокация через 10 с"), v -> armLocation(activity)),
                button(activity, Tr.t("Камера и микрофон"), v -> armSensors(activity)));

        head(activity, root, activity.getString(R.string.bench_head));
        pair(activity, root,
                button(activity, activity.getString(R.string.bench_ping1), v -> Bench.start(activity, 1)),
                button(activity, activity.getString(R.string.bench_ping5), v -> Bench.start(activity, 5)));
        pair(activity, root,
                button(activity, activity.getString(R.string.bench_stop), v -> Bench.stop(activity)),
                button(activity, activity.getString(R.string.bench_log), v -> report(Bench.readLog())));
        pair(activity, root,
                button(activity, activity.getString(R.string.bench_bal), v -> Bench.armBal(activity)),
                button(activity, activity.getString(R.string.bench_fsi), v -> Bench.armFsi(activity)));
        pair(activity, root,
                button(activity, activity.getString(R.string.bench_matrix), v -> Bench.matrix(activity)),
                button(activity, activity.getString(R.string.bench_photos), v -> Bench.photos(activity)));
        pair(activity, root,
                button(activity, activity.getString(R.string.bench_snap), v -> Bench.snapshot(activity)),
                button(activity, activity.getString(R.string.bench_diff), v -> Bench.showDiff(activity)));
        root.addView(wide(activity, button(activity, activity.getString(R.string.bench_side), v -> Bench.sideload(activity))));

        page.addView(root, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public static void detach() {
        out = null;
        listener = null;
    }

    public static void onPermission(Activity activity, int code) {
        Tr.attach(activity);
        if (code == REQ_CAM && "cam".equals(pending)) {
            pending = "";
            armSensors(activity);
        } else if (code == REQ_LOC && "loc".equals(pending)) {
            pending = "";
            armLocation(activity);
        } else if (code == REQ_PHOTO) {
            storageStatus(activity);
        }
    }

    public static void notePosted() {
        HANDLER.post(LiveLab::refreshListener);
    }

    public static void report(String line) {
        if (line == null) {
            line = "";
        }
        line = Tr.t(line);
        synchronized (LOG) {
            LOG.append(line).append('\n');
            if (LOG.length() > 6000) {
                LOG.delete(0, LOG.length() - 4000);
            }
        }
        TextView view = out;
        if (view != null) {
            view.post(() -> view.setText(snapshot()));
        }
    }

    private static void refreshListener() {
        TextView view = listener;
        if (view != null) {
            view.setText(ListenService.dump());
        }
    }

    private static String snapshot() {
        synchronized (LOG) {
            return LOG.toString().trim();
        }
    }

    private static void startFg(Activity activity, String kind) {
        Tr.attach(activity);
        if ("specialUse".equals(kind) && Build.VERSION.SDK_INT < 34) {
            report(Tr.t("specialUse: этот тип службы на текущей сборке не стартует."));
            return;
        }
        try {
            Intent intent = new Intent(activity, LiveFgService.class);
            intent.putExtra("kind", kind);
            if (Build.VERSION.SDK_INT >= 26) {
                activity.startForegroundService(intent);
            } else {
                activity.startService(intent);
            }
            report(kind + Tr.t(": startForegroundService принят процессом. Жду, поднимет ли startForeground."));
        } catch (Throwable t) {
            String name = t.getClass().getSimpleName();
            report(kind + Tr.t(": система не дала старт: ") + name
                    + (t.getMessage() == null ? "" : " — " + t.getMessage())
                    + (name.contains("ForegroundServiceStartNotAllowed")
                    ? Tr.t(". Приложение было в фоне или тип службы для этого старта закрыт.")
                    : "."));
        }
    }

    private static void armAlarm(Activity activity) {
        Tr.attach(activity);
        AlarmManager alarms = (AlarmManager) activity.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            report("Будильник: AlarmManager нет.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
            report("Будильник: SCHEDULE_EXACT_ALARM не выдан. Открываю страницу.");
            try {
                activity.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + activity.getPackageName())));
            } catch (Throwable t) {
                report(Tr.t("Страница будильника не открылась: ") + t.getClass().getSimpleName());
            }
            return;
        }
        long when = System.currentTimeMillis() + 10000L;
        activity.getSharedPreferences("probe", Context.MODE_PRIVATE).edit().putLong("alarm_at", when).apply();
        Intent intent = new Intent(activity, LiveAlarm.class);
        PendingIntent pi = PendingIntent.getBroadcast(activity, 61, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            report("Будильник поставлен на +10 с. Не смахивай приложение из недавних.");
        } catch (Throwable t) {
            report(Tr.t("Будильник не встал: ") + t.getClass().getSimpleName() + " — " + t.getMessage());
        }
    }

    private static void readLimits(Activity activity) {
        Tr.attach(activity);
        StringBuilder sb = new StringBuilder();
        UsageStatsManager usage = (UsageStatsManager) activity.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usage != null) {
            int bucket = usage.getAppStandbyBucket();
            sb.append("App Standby Bucket: ").append(bucket).append(" (").append(bucketName(bucket)).append("). ");
        }
        PowerManager power = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
        boolean ignore = power != null && power.isIgnoringBatteryOptimizations(activity.getPackageName());
        sb.append(Tr.t("Игнор оптимизации батареи: ")).append(ignore ? Tr.t("да") : Tr.t("нет")).append(". ");
        if (Build.VERSION.SDK_INT >= 30) {
            AppOpsManager ops = (AppOpsManager) activity.getSystemService(Context.APP_OPS_SERVICE);
            try {
                int mode = ops.unsafeCheckOpNoThrow("android:auto_revoke_permissions_if_unused",
                        Process.myUid(), activity.getPackageName());
                sb.append(Tr.t("Автоотзыв: ")).append(modeName(mode)).append(". ");
            } catch (Throwable t) {
                sb.append(Tr.t("Автоотзыв не прочитался: ")).append(t.getClass().getSimpleName()).append(". ");
            }
        }
        sb.append(Tr.t("Гибернация: ")).append(hibernating(activity)).append(".");
        report(sb.toString());
    }

    private static String hibernating(Activity activity) {
        Tr.attach(activity);
        try {
            Object mgr = activity.getSystemService("app_hibernation");
            if (mgr == null) {
                return Tr.t("службы нет");
            }
            Object value = mgr.getClass().getMethod("isHibernatingForUser", String.class, int.class)
                    .invoke(mgr, activity.getPackageName(), 0);
            return String.valueOf(value);
        } catch (Throwable t) {
            return Tr.t("из процесса не читается (") + t.getClass().getSimpleName()
                    + Tr.t("). Обычному пакету нужен MANAGE_APP_HIBERNATION, смотри автоотзыв");
        }
    }

    private static String bucketName(int bucket) {
        if (bucket == 5) return "exempted";
        if (bucket == 10) return "active";
        if (bucket == 20) return "working_set";
        if (bucket == 30) return "frequent";
        if (bucket == 40) return "rare";
        if (bucket == 45) return "restricted";
        if (bucket == 50) return "never";
        return Tr.t("другое");
    }

    private static String modeName(int mode) {
        if (mode == AppOpsManager.MODE_ALLOWED) return Tr.t("allow, система может отозвать");
        if (mode == AppOpsManager.MODE_IGNORED) return Tr.t("ignore, автоотзыв выключен");
        if (mode == AppOpsManager.MODE_DEFAULT) return "default";
        if (mode == AppOpsManager.MODE_ERRORED) return "deny";
        return String.valueOf(mode);
    }

    private static void armFullScreen(Activity activity) {
        Tr.attach(activity);
        boolean allowed = true;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager) activity.getSystemService(Context.NOTIFICATION_SERVICE);
            allowed = nm != null && nm.canUseFullScreenIntent();
        }
        report(allowed
                ? Tr.t("Полный экран через 5 с. Погаси экран сейчас.")
                : Tr.t("USE_FULL_SCREEN_INTENT не выдан. Уведомление всё равно встанет, но на блокировку может не пробить. Погаси экран."));
        HANDLER.postDelayed(() -> postFullScreen(activity), 5000L);
    }

    private static void postFullScreen(Activity activity) {
        Tr.attach(activity);
        NotificationManager nm = (NotificationManager) activity.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            report("Полный экран: NotificationManager нет.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 9);
            report("Сначала нужно разрешение на уведомления. Нажми полный экран ещё раз.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel("tp_fsi", Tr.t("Полный экран"), NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(channel);
        }
        Intent launch = new Intent(activity, LiveFsiActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent full = PendingIntent.getActivity(activity, 62, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(activity, "tp_fsi")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(Tr.t("Полный экран"))
                .setContentText(Tr.t("Проверка блокировки"))
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setFullScreenIntent(full, true)
                .setAutoCancel(true);
        nm.notify(7701, builder.build());
        report("Уведомление полного экрана поставлено.");
    }

    private static void postKind(Activity activity, String kind) {
        Tr.attach(activity);
        NotificationManager nm = (NotificationManager) activity.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 9);
            report("Сначала разреши уведомления.");
            return;
        }
        int importance = "heads".equals(kind) || "action".equals(kind)
                ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW;
        String channelId = "tp_note_" + kind;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(channelId, Tr.t("Проверка ") + kind, importance);
            if (importance == NotificationManager.IMPORTANCE_LOW) {
                channel.setSound(null, null);
            }
            nm.createNotificationChannel(channel);
        }
        Notification.Builder builder = new Notification.Builder(activity, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(Tr.t("Проверка ") + kind)
                .setContentText(Tr.t("Тестовое приложение"))
                .setAutoCancel(!"ongoing".equals(kind));
        if ("silent".equals(kind)) {
            builder.setPriority(Notification.PRIORITY_MIN);
            if (Build.VERSION.SDK_INT >= 26) {
                builder.setOnlyAlertOnce(true);
            }
        } else if ("heads".equals(kind)) {
            builder.setPriority(Notification.PRIORITY_HIGH);
        } else if ("ongoing".equals(kind)) {
            builder.setOngoing(true);
        } else if ("action".equals(kind)) {
            Intent tap = new Intent(activity, LiveNoteTap.class);
            tap.putExtra("which", "Пауза");
            PendingIntent pi = PendingIntent.getBroadcast(activity, 63, tap,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(android.R.drawable.ic_media_pause, Tr.t("Пауза"), pi);
            builder.setPriority(Notification.PRIORITY_HIGH);
        }
        nm.notify(7800 + kind.hashCode(), builder.build());
        report(Tr.t("Уведомление «") + kind + Tr.t("» поставлено."));
    }

    private static void clipNow(Activity activity) {
        Tr.attach(activity);
        clip(activity, false);
    }

    private static void clipLater(Activity activity) {
        Tr.attach(activity);
        report("Сверни приложение. Через 4 с запишу и прочитаю буфер. Из недавних не смахивай.");
        HANDLER.postDelayed(() -> clip(activity, true), 4000L);
    }

    private static void clip(Activity activity, boolean delayed) {
        Tr.attach(activity);
        String prefix = delayed ? Tr.t("Буфер из фона") : Tr.t("Буфер сейчас");
        try {
            ClipboardManager clips = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clips == null) {
                report(prefix + Tr.t(": службы нет."));
                return;
            }
            String payload = "TestPermissions " + System.currentTimeMillis();
            clips.setPrimaryClip(ClipData.newPlainText("tp", payload));
            ClipData data = clips.getPrimaryClip();
            CharSequence back = data == null || data.getItemCount() == 0 ? null : data.getItemAt(0).getText();
            report(prefix + Tr.t(": записал «") + payload + Tr.t("», прочитал «") + (back == null ? Tr.t("пусто") : back) + "».");
        } catch (Throwable t) {
            report(prefix + ": " + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " — " + t.getMessage()));
        }
    }

    private static void showOverlay(Activity activity) {
        Tr.attach(activity);
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(activity)) {
            report("Показ поверх других окон не выдан. Открываю страницу.");
            try {
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + activity.getPackageName())));
            } catch (Throwable t) {
                report("Страница оверлея не открылась.");
            }
            return;
        }
        hideOverlay(activity);
        WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            return;
        }
        TextView chip = label(activity, Tr.t("Тяни меня"), 15, true, 0xFFFFFFFF);
        chip.setBackgroundColor(0xEE1B3A2A);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(activity, 160),
                dp(activity, 56),
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(activity, 24);
        lp.y = dp(activity, 120);
        chip.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float downRawX;
            private float downRawY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    startX = lp.x;
                    startY = lp.y;
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    lp.x = startX + Math.round(event.getRawX() - downRawX);
                    lp.y = startY + Math.round(event.getRawY() - downRawY);
                    try {
                        wm.updateViewLayout(chip, lp);
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
                return true;
            }
        });
        try {
            wm.addView(chip, lp);
            overlay = chip;
            report("Оверлей висит. Перетащи его. Убрать — соседней кнопкой.");
        } catch (Throwable t) {
            report(Tr.t("Оверлей не встал: ") + t.getClass().getSimpleName() + " — " + t.getMessage());
        }
    }

    private static void hideOverlay(Activity activity) {
        Tr.attach(activity);
        View view = overlay;
        overlay = null;
        if (view == null) {
            return;
        }
        try {
            WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                wm.removeView(view);
            }
            report("Оверлей снят.");
        } catch (Throwable t) {
            report("Оверлей уже был снят.");
        }
    }

    private static void toggleSecure(Activity activity) {
        Tr.attach(activity);
        int flags = activity.getWindow().getAttributes().flags;
        if ((flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            report("FLAG_SECURE снят. Это окно снова можно снять скриншотом.");
        } else {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            report("FLAG_SECURE включён. Скриншот и запись этого окна должны быть чёрными, пока модуль снятия запрета не перехватит флаг.");
        }
    }

    private static void writeFile(Activity activity, File file) {
        Tr.attach(activity);
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            String body = "TestPermissions " + System.currentTimeMillis() + "\n";
            FileOutputStream outStream = new FileOutputStream(file);
            outStream.write(body.getBytes(StandardCharsets.UTF_8));
            outStream.close();
            report(Tr.t("Записал ") + file.getAbsolutePath() + " (" + body.trim() + ").");
        } catch (Throwable t) {
            report(Tr.t("Запись ") + file.getAbsolutePath() + Tr.t(" не вышла: ") + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage()));
        }
    }

    private static void readFile(Activity activity, File file) {
        Tr.attach(activity);
        try {
            FileInputStream in = new FileInputStream(file);
            byte[] buf = new byte[256];
            int n = in.read(buf);
            in.close();
            String text = n <= 0 ? "" : new String(buf, 0, n, StandardCharsets.UTF_8).trim();
            report(Tr.t("Прочитал ") + file.getAbsolutePath() + ": " + text);
        } catch (Throwable t) {
            report(Tr.t("Чтение ") + file.getAbsolutePath() + Tr.t(" не вышло: ") + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage()));
        }
    }

    private static void storageStatus(Activity activity) {
        Tr.attach(activity);
        boolean manager = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        String images = granted(activity, android.Manifest.permission.READ_MEDIA_IMAGES);
        String partial = granted(activity, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        int rows = -1;
        try {
            android.database.Cursor cursor = activity.getContentResolver().query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[] {MediaStore.Images.Media._ID},
                    null, null, null);
            if (cursor != null) {
                rows = cursor.getCount();
                cursor.close();
            }
        } catch (Throwable t) {
            report("MediaStore: " + t.getClass().getSimpleName());
        }
        report(Tr.t("Все файлы: ") + (manager ? Tr.t("да") : Tr.t("нет"))
                + Tr.t(". Фото: ") + images
                + Tr.t(". Частичный выбор: ") + partial
                + Tr.t(". Строк MediaStore: ") + rows + ".");
    }

    private static void askPhotos(Activity activity) {
        Tr.attach(activity);
        if (Build.VERSION.SDK_INT < 34) {
            storageStatus(activity);
            report(Tr.t("Частичный выбор фото на этой сборке не отдельный. Сейчас только статус."));
            return;
        }
        activity.requestPermissions(new String[] {
                android.Manifest.permission.READ_MEDIA_IMAGES,
                "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
        }, REQ_PHOTO);
        report("Открыл запрос фото. Можно выбрать все или отдельные.");
    }

    private static void armLocation(Activity activity) {
        Tr.attach(activity);
        if (activity.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && activity.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            pending = "loc";
            activity.requestPermissions(new String[] {
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOC);
            report("Сначала обычная геолокация. Потом кнопка спросит фон.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 29
                && activity.checkSelfPermission(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            pending = "loc";
            activity.requestPermissions(new String[] {android.Manifest.permission.ACCESS_BACKGROUND_LOCATION}, REQ_LOC);
            report("Фоновая геолокация спрашивается отдельно. После диалога нажми кнопку ещё раз, если отсчёт сам не пошёл.");
            return;
        }
        pending = "";
        report("Сверни приложение. Координаты запрошу через 10 с. Из недавних не смахивай.");
        HANDLER.postDelayed(() -> requestLocation(activity), 10000L);
    }

    private static void requestLocation(Activity activity) {
        Tr.attach(activity);
        try {
            LocationManager lm = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                report("Геолокация: службы нет.");
                return;
            }
            String provider = LocationManager.NETWORK_PROVIDER;
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                provider = LocationManager.GPS_PROVIDER;
            } else if (!lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                provider = LocationManager.PASSIVE_PROVIDER;
            }
            Location last = null;
            try {
                last = lm.getLastKnownLocation(provider);
            } catch (SecurityException se) {
                report(Tr.t("Геолокация: последнее место закрыто — ") + se.getClass().getSimpleName());
            }
            if (last != null) {
                report(Tr.t("Геолокация, последнее: ") + last.getLatitude() + ", " + last.getLongitude()
                        + " ±" + last.getAccuracy() + Tr.t(" м, провайдер ") + provider + ".");
            }
            final String used = provider;
            lm.requestSingleUpdate(provider, new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    report(Tr.t("Геолокация, свежая: ") + location.getLatitude() + ", " + location.getLongitude()
                            + " ±" + location.getAccuracy() + Tr.t(" м (") + used + ").");
                    try {
                        lm.removeUpdates(this);
                    } catch (Throwable ignored) {
                    }
                }

                @Override
                public void onProviderDisabled(String p) {
                    report(Tr.t("Провайдер выключен: ") + p + ".");
                }
            }, Looper.getMainLooper());
            if (last == null) {
                report(Tr.t("Свежей точки ещё нет, жду провайдер ") + provider + ".");
            }
        } catch (Throwable t) {
            report(Tr.t("Геолокация из фона: ") + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage()));
        }
    }

    private static void armSensors(Activity activity) {
        Tr.attach(activity);
        boolean camOk = activity.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        boolean micOk = activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!camOk || !micOk) {
            pending = "cam";
            activity.requestPermissions(new String[] {
                    android.Manifest.permission.CAMERA,
                    android.Manifest.permission.RECORD_AUDIO
            }, REQ_CAM);
            report("Нужны камера и микрофон. После диалога проверка продолжится сама.");
            return;
        }
        pending = "";
        openMic(activity);
        openCam(activity);
    }

    private static void openMic(Activity activity) {
        Tr.attach(activity);
        try {
            int rate = 16000;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) {
                min = 2048;
            }
            AudioRecord record = new AudioRecord(MediaRecorder.AudioSource.MIC, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2);
            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                record.release();
                report("Микрофон не инициализировался.");
                return;
            }
            record.startRecording();
            mic = record;
            report("Микрофон открыт на 1,5 с. Зелёная точка должна зажечься.");
            HANDLER.postDelayed(() -> {
                try {
                    record.stop();
                } catch (Throwable ignored) {
                }
                record.release();
                if (mic == record) {
                    mic = null;
                }
                report("Микрофон закрыт.");
            }, 1500L);
        } catch (Throwable t) {
            report(Tr.t("Микрофон: ") + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " — " + t.getMessage()));
        }
    }

    private static void openCam(Activity activity) {
        Tr.attach(activity);
        try {
            CameraManager manager = activity.getSystemService(CameraManager.class);
            if (manager == null) {
                report("Камеры нет.");
                return;
            }
            String[] ids = manager.getCameraIdList();
            if (ids.length == 0) {
                report("Камер в списке нет.");
                return;
            }
            manager.openCamera(ids[0], new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice device) {
                    camera = device;
                    report("Камера открыта на 1,5 с.");
                    HANDLER.postDelayed(() -> {
                        try {
                            device.close();
                        } catch (Throwable ignored) {
                        }
                        if (camera == device) {
                            camera = null;
                        }
                        report("Камера закрыта.");
                    }, 1500L);
                }

                @Override
                public void onDisconnected(CameraDevice device) {
                    device.close();
                    report("Камера отключилась.");
                }

                @Override
                public void onError(CameraDevice device, int error) {
                    device.close();
                    report(Tr.t("Камера, ошибка ") + error + ".");
                }
            }, HANDLER);
        } catch (Throwable t) {
            report(Tr.t("Камера: ") + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " — " + t.getMessage()));
        }
    }

    private static String granted(Activity activity, String perm) {
        Tr.attach(activity);
        try {
            return activity.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED ? Tr.t("да") : Tr.t("нет");
        } catch (Throwable t) {
            return Tr.t("не читается");
        }
    }

    private static void head(Activity activity, LinearLayout root, String text) {
        Tr.attach(activity);
        TextView view = label(activity, text, 16, true, 0xFFFFFFFF);
        view.setPadding(0, dp(activity, 12), 0, dp(activity, 2));
        root.addView(view);
    }

    private static void hint(Activity activity, LinearLayout root, String text) {
        TextView view = label(activity, text, 12, false, 0xFFB5B5B5);
        view.setPadding(0, dp(activity, 2), 0, dp(activity, 4));
        root.addView(view);
    }

    private static void pair(Activity activity, LinearLayout root, Button left, Button right) {
        Tr.attach(activity);
        int h = dp(activity, 52);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, h, 1f);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, h, 1f);
        rp.leftMargin = dp(activity, 8);
        left.setLayoutParams(lp);
        right.setLayoutParams(rp);
        row.addView(left);
        row.addView(right);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(activity, 6);
        root.addView(row, rowLp);
    }

    private static Button wide(Activity activity, Button button) {
        Tr.attach(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 52));
        lp.topMargin = dp(activity, 6);
        button.setLayoutParams(lp);
        return button;
    }

    private static Button button(Activity activity, String text, View.OnClickListener click) {
        Tr.attach(activity);
        Button view = new Button(activity);
        view.setText(Tr.t(text));
        view.setAllCaps(false);
        view.setTextSize(13 * Look.fontScale);
        view.setTypeface(Look.face);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(false);
        view.setMaxLines(2);
        view.setMinHeight(dp(activity, 52));
        view.setOnClickListener(click);
        return view;
    }

    private static TextView label(Activity activity, String text, int sp, boolean bold, int color) {
        Tr.attach(activity);
        TextView view = new TextView(activity);
        view.setText(Tr.t(text));
        view.setTextSize(sp * Look.fontScale);
        view.setTextColor(color);
        view.setTypeface(bold
                ? android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD)
                : Look.face);
        return view;
    }

    private static int dp(Activity activity, int value) {
        Tr.attach(activity);
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
