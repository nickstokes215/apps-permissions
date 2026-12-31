package ru.nickstokes215.testpermissions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import java.util.ArrayList;

import androidx.core.app.ServiceCompat;

/**
 * Живая трансляция. getMediaProjection только после startForeground.
 * registerCallback только до createVirtualDisplay.
 */
public final class ScreenCastService extends Service {

    public static final String ACTION_STOP = "ru.nickstokes215.testpermissions.CAST_STOP";
    private static final String TAG = "ScreenCast";
    private static final String CHANNEL = "cast_live";
    private static final int NOTIF_ID = 71;

    public interface Listener {
        void onCastStatus(String status);
        void onCastError(String text, boolean critical);
    }

    private static volatile Listener listener;
    private static volatile boolean running;
    private static volatile int frames;
    private static final ArrayList<String> PENDING = new ArrayList<String>();
    private static final ArrayList<Boolean> PENDING_CRIT = new ArrayList<Boolean>();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private MediaProjection.Callback callback;
    private VirtualDisplay display;
    private ImageReader reader;
    private boolean stopping;
    private int epoch;

    public static void setListener(Listener next) {
        listener = next;
    }

    public static boolean running() {
        return running;
    }

    public static int frames() {
        return frames;
    }

    public static void drain(Listener target) {
        if (target == null) {
            return;
        }
        synchronized (PENDING) {
            for (int i = 0; i < PENDING.size(); i++) {
                target.onCastError(PENDING.get(i), PENDING_CRIT.get(i).booleanValue());
            }
            PENDING.clear();
            PENDING_CRIT.clear();
        }
        if (running) {
            target.onCastStatus(Tr.t("Трансляция активна • кадров: ") + frames);
        }
    }

    public static void noteError(String text, boolean critical) {
        Log.e(TAG, text);
        Listener current = listener;
        if (current != null) {
            current.onCastError(text, critical);
            return;
        }
        synchronized (PENDING) {
            PENDING.add(text);
            PENDING_CRIT.add(Boolean.valueOf(critical));
        }
    }

    public static String describe(Throwable t) {
        if (t == null) {
            return Tr.t("пустая ошибка");
        }
        String name = t.getClass().getSimpleName();
        String message = t.getMessage();
        return name + (message == null || message.length() == 0 ? "" : ": " + message);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Tr.attach(this);
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            return START_NOT_STICKY;
        }
        epoch++;
        final int mine = epoch;
        stopping = false;
        try {
            // Шаг 3. Сначала передний план, иначе Android 14 не отдаст проекцию.
            Notification note = buildNote();
            ServiceCompat.startForeground(this, NOTIF_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } catch (Throwable t) {
            noteError(describe(t), true);
            stopSelf();
            return START_NOT_STICKY;
        }
        int code = intent == null ? 0 : intent.getIntExtra("code", 0);
        Intent data = readData(intent);
        if (code != android.app.Activity.RESULT_OK || data == null) {
            noteError("Служба запущена без свежего согласия. Старый интент не используется.", true);
            shutdown();
            return START_NOT_STICKY;
        }
        try {
            freeCapture();
            // Шаг 4. Только после startForeground.
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(code, data);
            if (projection == null) {
                throw new IllegalStateException(Tr.t("getMediaProjection вернул пусто"));
            }
            callback = new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    handler.post(() -> {
                        if (epoch == mine) {
                            shutdown();
                        }
                    });
                }
            };
            // Шаг 5. Колбэк строго до виртуального экрана.
            projection.registerCallback(callback, handler);
            DisplayMetrics metrics = metrics();
            int width = Math.max(2, metrics.widthPixels / 2);
            int height = Math.max(2, metrics.heightPixels / 2);
            width -= width % 2;
            height -= height % 2;
            if (width < 2) {
                width = 2;
            }
            if (height < 2) {
                height = 2;
            }
            int dpi = metrics.densityDpi > 0 ? metrics.densityDpi : 160;
            frames = 0;
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(imageReader -> {
                android.media.Image image = null;
                try {
                    image = imageReader.acquireLatestImage();
                    if (image != null) {
                        frames++;
                        if (frames == 1 || frames % 10 == 0) {
                            publish(Tr.t("Трансляция активна • кадров: ") + frames);
                        }
                    }
                } catch (Throwable t) {
                    noteError(describe(t), false);
                } finally {
                    if (image != null) {
                        image.close();
                    }
                }
            }, handler);
            display = projection.createVirtualDisplay(
                    "TestAnyDeskCast",
                    width,
                    height,
                    dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.getSurface(),
                    null,
                    handler);
            running = true;
            publish(Tr.t("Трансляция активна • кадров: ") + frames);
        } catch (Throwable t) {
            noteError(describe(t), true);
            shutdown();
        }
        return START_NOT_STICKY;
    }

    private Intent readData(Intent intent) {
        if (intent == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra("data", Intent.class);
        }
        return intent.getParcelableExtra("data");
    }

    private DisplayMetrics metrics() {
        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealMetrics(metrics);
        }
        if (metrics.widthPixels <= 0) {
            metrics.setTo(getResources().getDisplayMetrics());
        }
        return metrics;
    }

    private Notification buildNote() {
        Tr.attach(this);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, Tr.t("Трансляция"), NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(Tr.t("Индикатор тестовой трансляции экрана"));
            nm.createNotificationChannel(channel);
        }
        Intent stop = new Intent(this, ScreenCastService.class);
        stop.setAction(ACTION_STOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent stopPi = PendingIntent.getService(this, 71, stop, flags);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle(Tr.t("Тестовая трансляция"))
                .setContentText(Tr.t("Идёт захват кадров"))
                .setOngoing(true)
                .addAction(0, Tr.t("Остановить трансляцию"), stopPi)
                .build();
    }

    private void publish(String status) {
        Listener current = listener;
        if (current != null) {
            current.onCastStatus(status);
        }
    }

    private void shutdown() {
        if (stopping) {
            return;
        }
        stopping = true;
        epoch++;
        running = false;
        freeCapture();
        publish(Tr.t("Не активна"));
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ignored) {
        }
        stopSelf();
    }

    /** Порядок: экран, читатель кадров, колбэк, проекция. */
    private void freeCapture() {
        try {
            if (display != null) {
                display.release();
            }
        } catch (Throwable ignored) {
        }
        display = null;
        try {
            if (reader != null) {
                reader.close();
            }
        } catch (Throwable ignored) {
        }
        reader = null;
        try {
            if (projection != null && callback != null) {
                projection.unregisterCallback(callback);
            }
        } catch (Throwable ignored) {
        }
        callback = null;
        try {
            if (projection != null) {
                projection.stop();
            }
        } catch (Throwable ignored) {
        }
        projection = null;
    }

    @Override
    public void onDestroy() {
        freeCapture();
        running = false;
        super.onDestroy();
    }

    public static Intent stopIntent(Context context) {
        Intent stop = new Intent(context, ScreenCastService.class);
        stop.setAction(ACTION_STOP);
        return stop;
    }
}
