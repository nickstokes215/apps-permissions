package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Window;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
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
import android.view.ViewParent;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Просит права, которые обычное приложение вообще может получить.
 * Красное — система отказала в том, что приложение само запрашивает.
 * Серое — подпись системы: тестер это право не просит и красным его не красит.
 * Жёлтое — режим объявлен, но этот экран его не читает. Это не отказ.
 * Версия 1.27. «Запросить все» идёт по каждому диалогу опасных прав, затем шаги, пульс и тренировки через root. Окно Health Connect не открывается. VPN эта кнопка не открывает.
 * Уже включённый VPN этот экран сам не гасит: VpnService.prepare на старте не вызывается.
 * Серое «подпись» — право в манифесте есть, прошивка его обычному пакету не сохраняет.
 */
public final class ProbeActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(wrapLang(base));
    }

    /** Русский по умолчанию. Английский — только если выбран в сегменте языка. */
    private static android.content.Context wrapLang(android.content.Context base) {
        android.content.SharedPreferences prefs = base.getSharedPreferences("probe", MODE_PRIVATE);
        String lang = prefs.getString("lang_mode", "ru");
        android.content.res.Configuration config = new android.content.res.Configuration(
                base.getResources().getConfiguration());
        if (!"system".equals(lang)) {
            config.setLocale("en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru"));
        }
        return base.createConfigurationContext(config);
    }

    private static final int ASK = 7;
    private static final int GREEN = 0xFF7DCEA0;
    private static final int RED = 0xFFE74C3C;
    private static final int AMBER = 0xFFF6C445;
    private static final int GRAY = 0xFF8A8A8A;

    private LinearLayout list;
    private LinearLayout accessBox;
    private static boolean asking;
    private static ProbeActivity probeLive;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView speedView;
    private EditText noteTitle;
    private EditText noteBody;
    private EditText noteDelay;
    private EditText toastBody;
    private EditText callNumber;
    private EditText smsNumber;
    private EditText smsBody;
    private static final ArrayList<String> rootLines = new ArrayList<String>();
    private static final ArrayList<Integer> rootColors = new ArrayList<Integer>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(android.R.style.Theme_DeviceDefault);
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        probeLive = this;
        Look.apply(this);
        if (savedInstanceState != null && savedInstanceState.containsKey("ui_frac")) {
            keptFrac = savedInstanceState.getFloat("ui_frac", keptFrac);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, dp(24));
        TextView title = line(Tr.t("Тестовое приложение"), 22, true, 0xFFFFFFFF);
        title.setGravity(android.view.Gravity.CENTER);
        root.addView(title);
        boolean detailed = detailed();
        TextView lead = line(detailed
                ? Tr.t("Зелёное — запись принята. Красное — отказ. Серое «подпись» — право в манифесте, прошивка его обычному пакету не сохраняет. Жёлтое — режим объявлен, экран его не читает. Полное описание, версия и ссылка — в блоке «О приложении» в самом низу.")
                : Tr.t("Зелёное — принято. Красное — отказ. Серое — подпись. Описание и ссылка — внизу, в «О приложении»."),
                14, false, 0xFFB5B5B5);
        lead.setPadding(0, dp(8), 0, dp(4));
        root.addView(lead);
        root.addView(modeRow(detailed));
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button ask = button(Tr.t("Запросить все"));
        ask.setOnClickListener(v -> {
            asking = true;
            askNext();
        });
        buttons.addView(ask, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(buttons);
        LinearLayout extra2 = new LinearLayout(this);
        extra2.setOrientation(LinearLayout.HORIZONTAL);
        extra2.setPadding(0, dp(8), 0, 0);
        Button screens = button(Tr.t("Экраны прав"));
        screens.setOnClickListener(v -> openScreens());
        Button order = button(Tr.t("Порядок сегментов"));
        order.setOnClickListener(v -> openOrder());
        extra2.addView(screens, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams extra2Gap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        extra2Gap.leftMargin = dp(8);
        extra2.addView(order, extra2Gap);
        root.addView(extra2);
        LinearLayout segments = new LinearLayout(this);
        segments.setOrientation(LinearLayout.VERTICAL);
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        Fold fold = Fold.read(this);
        boolean split = fold.sideBySide() || fold.stacked();
        placeSegments(segments, split ? side : null, detailed);
        addAbout(split ? side : segments, detailed);
        if (!split) {
            root.addView(segments);
            root.addView(side);
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.setClipToPadding(true);
            scroll.setNestedScrollingEnabled(true);
            scroll.addView(root, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            scroll.setBackgroundColor(Look.bg);
            applyBars(scroll);
            setContentView(scroll);
        } else {
            root.addView(segments);
            ScrollView left = new ScrollView(this);
            left.setFillViewport(true);
            left.setNestedScrollingEnabled(true);
            left.addView(root);
            ScrollView right = new ScrollView(this);
            right.setFillViewport(true);
            right.setNestedScrollingEnabled(true);
            right.addView(side);
            sideScroll = right;
            LinearLayout frame = new LinearLayout(this);
            frame.setBackgroundColor(Look.bg);
            if (fold.stacked()) {
                Fold.fillStack(this, frame, left, right);
            } else {
                Fold.fillRow(this, frame, left, right, true);
            }
            applyBars(frame);
            setContentView(frame);
            if (keptRight >= 0f) {
                final float frac = keptRight;
                right.post(() -> right.post(() -> {
                    View child = right.getChildAt(0);
                    int range = child == null ? 0 : child.getHeight() - right.getHeight();
                    if (range > 0) {
                        right.scrollTo(0, Math.round(frac * range));
                    }
                }));
            }
        }
        bindScroll(getWindow().getDecorView());
        showOpened(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showOpened(intent);
    }

    /** Внутренний экран складного. Внешний узкий и flex через шарнир — одна колонка, иначе жест застревает. */
    private boolean wideInner() {
        android.content.res.Configuration configuration = getResources().getConfiguration();
        int width = configuration.screenWidthDp;
        int height = configuration.screenHeightDp;
        return width >= 600 && height >= 520;
    }

    /** Шапка на всю ширину, сегменты двумя колонками внутри одной прокрутки. Вложенных списков нет: на складном так не застревает жест. */
    private View foldPage(LinearLayout header, LinearLayout segments) {
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        int count = segments.getChildCount();
        int mid = (count + 1) / 2;
        for (int i = 0; i < count; i++) {
            View child = segments.getChildAt(0);
            segments.removeViewAt(0);
            (i < mid ? left : right).addView(child);
        }
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rightLp.leftMargin = dp(16);
        columns.addView(right, rightLp);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(columns, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Look.bg);
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        applyBars(scroll);
        return scroll;
    }

    private static final String[] SEGMENT_IDS = {
            "notes", "look", "lang", "root", "lsp", "calls", "speed", "cast", "toasts", "shot", "asks", "links", "detail", "live", "canary", "install"
    };

    private void placeSegments(LinearLayout host, LinearLayout side, boolean detailed) {
        java.util.ArrayList<String> order = segmentOrder();
        for (int i = 0; i < order.size(); i++) {
            String id = order.get(i);
            LinearLayout target = host;
            if (side != null && ("root".equals(id) || "detail".equals(id))) {
                target = side;
            }
            if ("root".equals(id)) {
                addRootDiag(target, detailed);
            } else if ("lsp".equals(id)) {
                addLsp(target, detailed);
            } else if ("calls".equals(id)) {
                addCalls(target, detailed);
            } else if ("speed".equals(id)) {
                addSpeed(target, detailed);
            } else if ("cast".equals(id)) {
                addCast(target, detailed);
            } else if ("notes".equals(id)) {
                addNotes(target, detailed);
            } else if ("look".equals(id)) {
                addLookSeg(target, detailed);
            } else if ("lang".equals(id)) {
                addLangSeg(target, detailed);
            } else if ("toasts".equals(id)) {
                addToasts(target, detailed);
            } else if ("shot".equals(id)) {
                addSnapshotCard(target, detailed);
            } else if ("asks".equals(id)) {
                addCatalog(target, detailed);
            } else if ("links".equals(id)) {
                addLinks(target, detailed);
            } else if ("detail".equals(id)) {
                addDetail(target, detailed);
            } else if ("live".equals(id)) {
                LiveLab.mount(this, target, detailed);
            } else if ("canary".equals(id)) {
                addCanary(target, detailed);
            } else if ("install".equals(id)) {
                addInstall(target, detailed);
            }
        }
    }

    private java.util.ArrayList<String> segmentOrder() {
        java.util.ArrayList<String> order = new java.util.ArrayList<String>();
        String raw = getSharedPreferences("probe", MODE_PRIVATE).getString("segment_order", "");
        if (raw == null || raw.length() == 0) {
            for (int i = 0; i < SEGMENT_IDS.length; i++) {
                order.add(SEGMENT_IDS[i]);
            }
            return order;
        }
        String[] parts = raw.split(",");
        for (int i = 0; i < parts.length; i++) {
            String id = parts[i].trim();
            if (segmentKnown(id) && !order.contains(id)) {
                order.add(id);
            }
        }
        if (!order.contains("shot")) {
            int afterToasts = order.indexOf("toasts");
            if (afterToasts >= 0) {
                order.add(afterToasts + 1, "shot");
            } else {
                int asks = order.indexOf("asks");
                if (asks >= 0) {
                    order.add(asks, "shot");
                } else {
                    order.add("shot");
                }
            }
        }
        for (int i = 0; i < SEGMENT_IDS.length; i++) {
            String id = SEGMENT_IDS[i];
            if (!order.contains(id) && !"install".equals(id)) {
                int at = order.indexOf("install");
                if (at >= 0) {
                    order.add(at, id);
                } else {
                    order.add(id);
                }
            }
        }
        if (!order.contains("install")) {
            order.add("install");
        }
        if (!getSharedPreferences("probe", MODE_PRIVATE).getBoolean("order_look_v2", false)) {
            order.remove("notes");
            order.remove("look");
            order.remove("lang");
            order.add(0, "notes");
            order.add(1, "look");
            order.add(2, "lang");
            saveSegmentOrder(order);
            getSharedPreferences("probe", MODE_PRIVATE).edit().putBoolean("order_look_v2", true).apply();
        }
        return order;
    }

    private boolean segmentKnown(String id) {
        for (int i = 0; i < SEGMENT_IDS.length; i++) {
            if (SEGMENT_IDS[i].equals(id)) {
                return true;
            }
        }
        return false;
    }

    private String segmentName(String id) {
        if ("root".equals(id)) return Tr.t("Диагностика root");
        if ("lsp".equals(id)) return Tr.t("Проверка LSPosed");
        if ("calls".equals(id)) return Tr.t("Пропущенный вызов и SMS-сообщение");
        if ("speed".equals(id)) return Tr.t("Скорость сети");
        if ("cast".equals(id)) return Tr.t("Трансляция экрана");
        if ("notes".equals(id)) return Tr.t("Уведомления");
        if ("look".equals(id)) return Tr.t("Оформление");
        if ("lang".equals(id)) return Tr.t("Язык");
        if ("toasts".equals(id)) return Tr.t("Toast-уведомления");
        if ("shot".equals(id)) return Tr.t("Снимок устройства");
        if ("asks".equals(id)) return Tr.t("Запросы по одному");
        if ("links".equals(id)) return Tr.t("Поддерживаемые ссылки");
        if ("detail".equals(id)) return Tr.t("Детальная проверка");
        if ("live".equals(id)) return Tr.t("Фоновая активность");
        if ("canary".equals(id)) return Tr.t("Стресс-тест");
        if ("install".equals(id)) return Tr.t("Установка");
        return id;
    }

    private void saveSegmentOrder(java.util.ArrayList<String> order) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(order.get(i));
        }
        getSharedPreferences("probe", MODE_PRIVATE).edit().putString("segment_order", sb.toString()).apply();
    }

    private void openOrder() {
        Dialog dialog = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(24), dp(16), dp(24));
        TextView title = line(Tr.t("Порядок сегментов"), 22, true, 0xFFFFFFFF);
        title.setGravity(android.view.Gravity.CENTER);
        box.addView(title);
        box.addView(line(Tr.t("Зажми ⋮⋮ и перетащи. Меню не закрывается, пока не нажмёшь «Закрыть». Тогда экран соберётся в новом порядке."), 14, false, 0xFFB5B5B5));
        java.util.ArrayList<String> order = segmentOrder();
        for (int i = 0; i < order.size(); i++) {
            box.addView(orderRow(order.get(i), box));
        }
        Button reset = button(Tr.t("Вернуть порядок по умолчанию"));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.topMargin = dp(16);
        reset.setOnClickListener(v -> {
            getSharedPreferences("probe", MODE_PRIVATE).edit().remove("segment_order").apply();
            for (int i = box.getChildCount() - 1; i >= 0; i--) {
                if (box.getChildAt(i).getTag() instanceof String) {
                    box.removeViewAt(i);
                }
            }
            java.util.ArrayList<String> fresh = segmentOrder();
            int at = box.indexOfChild(reset);
            if (at < 0) {
                at = box.getChildCount();
            }
            for (int i = 0; i < fresh.size(); i++) {
                box.addView(orderRow(fresh.get(i), box), at + i);
            }
            Toast.makeText(this, Tr.t("Порядок сброшен"), Toast.LENGTH_SHORT).show();
        });
        box.addView(reset, resetLp);
        Button close = button(Tr.t("Закрыть"));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(12);
        close.setOnClickListener(v -> {
            dialog.dismiss();
            recreate();
        });
        box.addView(close, closeLp);
        scroll.addView(box);
        dialog.setContentView(scroll);
        dialog.show();
    }

    private LinearLayout orderRow(String id, LinearLayout box) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        row.setTag(id);
        TextView handle = line("⋮⋮", 20, true, 0xFFB5B5B5);
        handle.setPadding(dp(4), 0, dp(12), 0);
        handle.setOnLongClickListener(v -> {
            row.startDragAndDrop(android.content.ClipData.newPlainText("id", id),
                    new android.view.View.DragShadowBuilder(row), id, 0);
            return true;
        });
        row.addView(handle);
        row.addView(line(segmentName(id), 16, false, 0xFFFFFFFF),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnDragListener((v, event) -> {
            int action = event.getAction();
            if (action == android.view.DragEvent.ACTION_DRAG_STARTED) {
                return event.getLocalState() instanceof String;
            }
            if (action == android.view.DragEvent.ACTION_DRAG_ENTERED) {
                v.setAlpha(0.45f);
                return true;
            }
            if (action == android.view.DragEvent.ACTION_DRAG_EXITED
                    || action == android.view.DragEvent.ACTION_DRAG_ENDED) {
                v.setAlpha(1f);
                return true;
            }
            if (action == android.view.DragEvent.ACTION_DROP) {
                String from = String.valueOf(event.getLocalState());
                android.view.View fromView = box.findViewWithTag(from);
                if (fromView == null || from.equals(id)) {
                    return true;
                }
                int index = box.indexOfChild(row);
                box.removeView(fromView);
                box.addView(fromView, Math.max(0, Math.min(index, box.getChildCount())));
                saveOrderFrom(box);
                return true;
            }
            return false;
        });
        return row;
    }

    private void saveOrderFrom(LinearLayout box) {
        java.util.ArrayList<String> order = new java.util.ArrayList<String>();
        for (int i = 0; i < box.getChildCount(); i++) {
            Object tag = box.getChildAt(i).getTag();
            if (tag instanceof String) {
                order.add((String) tag);
            }
        }
        if (!order.isEmpty()) {
            saveSegmentOrder(order);
        }
    }

    private void moveSegment(int index, int dir, Dialog dialog) {
        java.util.ArrayList<String> order = segmentOrder();
        int to = index + dir;
        if (to < 0 || to >= order.size()) {
            return;
        }
        String id = order.remove(index);
        order.add(to, id);
        saveSegmentOrder(order);
        dialog.dismiss();
        recreate();
    }

    /** Рамка сегмента: черта и заголовок по центру. Тело дописывает вызывающий. */
    private LinearLayout openSegment(String title) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(divider());
        TextView view = line(title, 18, true, 0xFFFFFFFF);
        view.setGravity(android.view.Gravity.CENTER);
        view.setPadding(0, 0, 0, dp(6));
        box.addView(view);
        return box;
    }

    private void mount(LinearLayout page, LinearLayout segment) {
        page.addView(segment, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Две кнопки в одной строке. Длинная подпись переносится, а не выталкивает соседнюю за край. */
    private void pair(LinearLayout root, Button left, Button right) {
        left.setTextSize(13);
        right.setTextSize(13);
        left.setMinHeight(dp(48));
        right.setMinHeight(dp(48));
        left.setGravity(android.view.Gravity.CENTER);
        right.setGravity(android.view.Gravity.CENTER);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        rightLp.leftMargin = dp(8);
        right.setLayoutParams(rightLp);
        row.addView(left);
        row.addView(right);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(4);
        root.addView(row, rowLp);
    }

    /** Три одинаковые кнопки в одной строке. */
    private void triple(LinearLayout root, Button a, Button b, Button c) {
        Button[] all = {a, b, c};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < all.length; i++) {
            all[i].setTextSize(12);
            all[i].setMinHeight(dp(48));
            all[i].setGravity(android.view.Gravity.CENTER);
            all[i].setSingleLine(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(6);
            }
            all[i].setLayoutParams(lp);
            row.addView(all[i]);
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(4);
        root.addView(row, rowLp);
    }

    private void stackPairs(LinearLayout root, java.util.ArrayList<Button> buttons) {
        for (int i = 0; i < buttons.size(); i += 2) {
            if (i + 1 < buttons.size()) {
                pair(root, buttons.get(i), buttons.get(i + 1));
            } else {
                root.addView(buttons.get(i));
            }
        }
    }

    private View splitFold(LinearLayout root) {
        ViewParent parent = root.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(root);
        }
        int at = root.getChildCount();
        for (int i = 0; i < root.getChildCount(); i++) {
            if ("fold-split".equals(String.valueOf(root.getChildAt(i).getTag()))) {
                at = i;
                break;
            }
        }
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(0, 0, 0, dp(24));
        if (at < root.getChildCount() && "fold-split".equals(String.valueOf(root.getChildAt(at).getTag()))) {
            root.removeViewAt(at);
        }
        while (root.getChildCount() > at) {
            View child = root.getChildAt(at);
            root.removeViewAt(at);
            right.addView(child);
        }
        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setFillViewport(true);
        leftScroll.addView(root);
        ScrollView rightScroll = new ScrollView(this);
        rightScroll.setFillViewport(true);
        rightScroll.addView(right);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundColor(Look.bg);
        row.addView(leftScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        rightLp.leftMargin = dp(12);
        row.addView(rightScroll, rightLp);
        applyBars(row);
        return row;
    }

    private void applyBars(View target) {
        target.setPadding(dp(16), statusBar() + dp(8), dp(16), dp(16));
        target.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = 0;
            int bottom = 0;
            int left = 0;
            int right = 0;
            if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = bars.top;
                bottom = bars.bottom;
                left = bars.left;
                right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (top < statusBar()) {
                top = statusBar();
            }
            v.setPadding(left + dp(16), top + dp(8), right + dp(16), Math.max(dp(16), bottom));
            return insets;
        });
        target.requestApplyInsets();
    }

    @Override
    protected void onResume() {
        super.onResume();
        inFront = true;
        ScreenCastService.setListener(castListener);
        ScreenCastService.drain(castListener);
        if (castStatus != null && castWait <= 0) {
            castStatus.setText(ScreenCastService.running()
                    ? Tr.t("Трансляция активна • кадров: ") + ScreenCastService.frames()
                    : Tr.t("Не активна"));
        }
        show();
        refreshInstallLine();
        if (A11yKeep.wanted(this) && !isAccessibilityRunning() && !a11yBusy) {
            restoreA11y(false);
        }
    }

    @Override
    protected void onPause() {
        inFront = false;
        rememberFraction();
        super.onPause();
    }

    private void askVpn() {
        if (foreignVpnUp()) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle(Tr.t("Сейчас работает VPN"))
                    .setMessage(Tr.t("Системный запрос на этой прошивке может оборвать уже включённый VPN. Запуск приложения этого не делает. Открыть запрос всё равно?"))
                    .setNegativeButton(Tr.t("Не трогать"), null)
                    .setPositiveButton(Tr.t("Открыть запрос"), (dialog, which) -> openVpnDialog())
                    .show();
            return;
        }
        openVpnDialog();
    }

    /** Диалог согласия. Вызывается только с кнопки и только после проверки, что туннель не рвать молча. */
    private void openVpnDialog() {
        Intent prepare = VpnService.prepare(this);
        if (prepare == null) {
            Toast.makeText(this, Tr.t("VPN уже разрешён этому пакету"), Toast.LENGTH_SHORT).show();
            show();
            return;
        }
        try {
            startActivity(prepare);
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Диалог VPN не открылся"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Чужой или любой активный VPN. Сам prepare здесь не вызывается. */
    private boolean foreignVpnUp() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            android.net.Network[] nets = cm.getAllNetworks();
            if (nets == null) {
                return false;
            }
            for (int i = 0; i < nets.length; i++) {
                android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(nets[i]);
                if (caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Режим appops, без VpnService.prepare. На OxygenOS prepare обрывает чужой туннель. */
    private boolean vpnAllowed() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (ops == null) {
                return false;
            }
            int mode = ops.unsafeCheckOpNoThrow("android:activate_vpn", Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    private static final java.util.ArrayList<String[]> askBatches = new java.util.ArrayList<String[]>();
    private static int askAt;

    /** По одному диалогу на группу. Следующий запрос ставится после возврата экрана, иначе система глотает его. */
    private void beginAskAll() {
        asking = true;
        askBatches.clear();
        askAt = 0;
        java.util.LinkedHashMap<String, java.util.ArrayList<String>> groups =
                new java.util.LinkedHashMap<String, java.util.ArrayList<String>>();
        java.util.ArrayList<String> alone = new java.util.ArrayList<String>();
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (perm.startsWith("android.permission.health.")) {
                        continue;
                    }
                    if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
                        continue;
                    }
                    PermissionInfo meta;
                    try {
                        meta = pm.getPermissionInfo(perm, 0);
                    } catch (Throwable missing) {
                        continue;
                    }
                    boolean dangerous = meta.getProtection() == PermissionInfo.PROTECTION_DANGEROUS
                            || "android.permission.ADD_VOICEMAIL".equals(perm);
                    if (!dangerous) {
                        continue;
                    }
                    if ("android.permission.ACCESS_BACKGROUND_LOCATION".equals(perm)
                            || "android.permission.BODY_SENSORS_BACKGROUND".equals(perm)) {
                        alone.add(perm);
                        continue;
                    }
                    String group = meta.group == null || meta.group.length() == 0 ? perm : meta.group;
                    java.util.ArrayList<String> bucket = groups.get(group);
                    if (bucket == null) {
                        bucket = new java.util.ArrayList<String>();
                        groups.put(group, bucket);
                    }
                    bucket.add(perm);
                }
            }
        } catch (Throwable ignored) {
        }
        for (java.util.ArrayList<String> bucket : groups.values()) {
            askBatches.add(bucket.toArray(new String[bucket.size()]));
        }
        for (int i = 0; i < alone.size(); i++) {
            askBatches.add(new String[] {alone.get(i)});
        }
        askBatches.add(new String[] {"@health"});
        Toast.makeText(this, Tr.t("Диалогов: ") + (askBatches.size() - 1) + Tr.t(". Дальше шаги, пульс и тренировки."), Toast.LENGTH_LONG).show();
        handler.post(this::askStep);
    }

    private void askStep() {
        if (!asking || isFinishing()) {
            return;
        }
        while (askAt < askBatches.size()) {
            String[] batch = askBatches.get(askAt);
            askAt++;
            if (batch.length == 1 && "@health".equals(batch[0])) {
                openHealthConnect(true);
                return;
            }
            java.util.ArrayList<String> still = new java.util.ArrayList<String>();
            for (int i = 0; i < batch.length; i++) {
                if (checkSelfPermission(batch[i]) != PackageManager.PERMISSION_GRANTED) {
                    still.add(batch[i]);
                }
            }
            if (still.isEmpty()) {
                continue;
            }
            if (still.size() == 1
                    && "android.permission.ACCESS_BACKGROUND_LOCATION".equals(still.get(0))
                    && checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, Tr.t("Фоновая геолокация идёт отдельным диалогом после обычной. Обычную этот проход не получил."), Toast.LENGTH_LONG).show();
                continue;
            }
            if (still.size() == 1
                    && "android.permission.BODY_SENSORS_BACKGROUND".equals(still.get(0))
                    && checkSelfPermission("android.permission.BODY_SENSORS") != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, Tr.t("Фоновые датчики тела идут отдельным диалогом после обычных."), Toast.LENGTH_LONG).show();
                continue;
            }
            try {
                requestPermissions(still.toArray(new String[still.size()]), ASK);
                return;
            } catch (Throwable t) {
                Toast.makeText(this, Tr.t("Диалог пропущен: ") + shortName(still.get(0)), Toast.LENGTH_SHORT).show();
            }
        }
        asking = false;
        Toast.makeText(this, Tr.t("Диалоги закончились. VPN и экраны спецдоступа — на своих кнопках."), Toast.LENGTH_LONG).show();
        show();
    }

    private void askNext() {
        beginAskAll();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code == LiveLab.REQ_CAM || code == LiveLab.REQ_LOC || code == LiveLab.REQ_PHOTO) {
            LiveLab.onPermission(this, code);
            return;
        }
        if (code == 78) {
            openHealthConnect(false);
            show();
            return;
        }
        if (asking) {
            handler.post(this::askStep);
        } else {
            show();
        }
    }

    private void show() {
        if (list == null) {
            return;
        }
        list.removeAllViews();
        if (rootLines.isEmpty()) {
            TextView wait = line(Tr.t("Ещё не запускалась. Кнопка над этим списком просит суперпользователя и читает то, чего этому экрану без root не видно."), 13, false, GRAY);
            wait.setPadding(0, dp(4), 0, dp(4));
            list.addView(wait);
        } else {
            for (int i = 0; i < rootLines.size(); i++) {
                TextView row = line(rootLines.get(i), 13, false, rootColors.get(i).intValue());
                row.setPadding(0, dp(3), 0, dp(3));
                list.addView(row);
            }
        }
        fillAccess();
        list.addView(head(Tr.t("Проверки, которые экран умеет читать")));
        addReadable();
        ArrayList<TextView> runtime = new ArrayList<TextView>();
        ArrayList<TextView> specials = new ArrayList<TextView>();
        ArrayList<TextView> signature = new ArrayList<TextView>();
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions == null) {
                list.addView(line(Tr.t("Манифест пуст"), 14, false, RED));
                return;
            }
            for (int i = 0; i < info.requestedPermissions.length; i++) {
                String perm = info.requestedPermissions[i];
                Row row = classify(pm, perm);
                String label = shortName(perm);
                int color = row.color;
                String prefix = row.prefix;
                if ("android.permission.ADD_VOICEMAIL".equals(perm) && row.color != GREEN) {
                    // Не красный отказ приложения. Право оператора, прошивка обычному пакету его не пишет.
                    color = 0xFF5DADE2;
                    prefix = "оператор";
                    label = "ADD_VOICEMAIL — не выдано: это право оператора, не ошибка приложения";
                }
                TextView view = line(prefix + "  " + label, 13, false, color);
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
            list.addView(line(Tr.t("Список прав не прочитался"), 14, false, RED));
            return;
        }
        if (!runtime.isEmpty()) {
            list.addView(head(Tr.t("Обычные и опасные. Красное здесь — отказ")));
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
            list.addView(head("Подпись системы. Право в манифесте есть, pm grant его пробует. Серое — прошивка тип не сохраняет. Красным не считается"));
            for (int i = 0; i < signature.size(); i++) {
                list.addView(signature.get(i));
            }
        }
    }

    private void fillAccess() {
        // Отдельный блок из четырёх строк убран: те же пункты есть в общем списке и в «Экранах прав».
    }

    private TextView specialLine(String name, boolean on) {
        TextView row = line((on ? Tr.t("выдано  ") : Tr.t("нет  ")) + name, 16, true, on ? GREEN : RED);
        row.setPadding(0, dp(4), 0, dp(4));
        return row;
    }

    private void addReadable() {
        special(Tr.t("Поверх других окон"), Settings.canDrawOverlays(this));
        special(Tr.t("Изменение настроек"), Settings.System.canWrite(this));
        special(Tr.t("Все файлы"), Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager());
        AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        special(Tr.t("Точные будильники"), alarms != null && Build.VERSION.SDK_INT >= 31 && alarms.canScheduleExactAlarms());
        special(Tr.t("Будильники и напоминания"), alarms != null && Build.VERSION.SDK_INT >= 31 && alarms.canScheduleExactAlarms());
        special(Tr.t("Управление Wi-Fi"), opAllowed("android:change_wifi_state"));
        special(Tr.t("Премиум-SMS"), opAllowed("android:sms_financial_transactions"));
        named(Tr.t("Запуск NFC-меткой"), nfcState(), nfcReady());
        NotificationManager notes = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean full = notes != null && Build.VERSION.SDK_INT >= 34 && notes.canUseFullScreenIntent();
        special(Tr.t("Полный экран уведомления"), full);
        special(Tr.t("Не беспокоить"), notes != null && notes.isNotificationPolicyAccessGranted());
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        special(Tr.t("Без оптимизации батареи"), power != null && power.isIgnoringBatteryOptimizations(getPackageName()));
        boolean installs = Build.VERSION.SDK_INT >= 26 && getPackageManager().canRequestPackageInstalls();
        special(Tr.t("Установка пакетов"), installs);
        special("VPN", vpnAllowed());
        special(Tr.t("Слушатель уведомлений"), secureHas("enabled_notification_listeners", ListenService.class));
        special(Tr.t("Специальные возможности"), secureHas("enabled_accessibility_services", AccessService.class));
        special(Tr.t("Служба активна"), isAccessibilityRunning());
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, AdminRecv.class);
        special(Tr.t("Администратор"), dpm != null && dpm.isAdminActive(admin));
        if (Build.VERSION.SDK_INT >= 28) {
            UsageStatsManager usage = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
            int bucket = usage == null ? -1 : usage.getAppStandbyBucket();
            named(Tr.t("Корзина простоя"), bucketName(bucket), bucket >= 0 && bucket <= 10);
        }
        named(Tr.t("Простой снят"), idleRevokeOff() ? "ignore" : Tr.t("не ignore"), idleRevokeOff());
        named(Tr.t("Фон без ограничений"), opAllowed("android:run_any_in_background") ? "allow" : Tr.t("не allow"),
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
        if (meta == null) {
            return new Row(2, GRAY, "владелец не установлен");
        }
        Boolean op = readOp(perm);
        if (op != null) {
            return op.booleanValue() ? Row.yes(1) : Row.no(1);
        }
        Boolean named = settingsProbe(perm);
        if (named != null) {
            return named.booleanValue() ? Row.yes(1) : Row.no(1);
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

    /** То, что permissionToOp на этой прошивке не знает, но экран умеет спросить у системы. */
    private Boolean settingsProbe(String perm) {
        try {
            if ("android.permission.SYSTEM_ALERT_WINDOW".equals(perm)) {
                return Settings.canDrawOverlays(this);
            }
            if ("android.permission.WRITE_SETTINGS".equals(perm)) {
                return Settings.System.canWrite(this);
            }
            if ("android.permission.MANAGE_EXTERNAL_STORAGE".equals(perm) && Build.VERSION.SDK_INT >= 30) {
                return android.os.Environment.isExternalStorageManager();
            }
            if ("android.permission.REQUEST_INSTALL_PACKAGES".equals(perm) && Build.VERSION.SDK_INT >= 26) {
                return getPackageManager().canRequestPackageInstalls();
            }
            if (("android.permission.SCHEDULE_EXACT_ALARM".equals(perm) || "android.permission.USE_EXACT_ALARM".equals(perm))
                    && Build.VERSION.SDK_INT >= 31) {
                AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
                return alarms != null && alarms.canScheduleExactAlarms();
            }
            if ("android.permission.ACCESS_NOTIFICATION_POLICY".equals(perm)) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                return nm != null && nm.isNotificationPolicyAccessGranted();
            }
            if ("android.permission.USE_FULL_SCREEN_INTENT".equals(perm) && Build.VERSION.SDK_INT >= 34) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                return nm != null && nm.canUseFullScreenIntent();
            }
            if ("android.permission.PACKAGE_USAGE_STATS".equals(perm)) {
                return opAllowed("android:get_usage_stats");
            }
            if ("android.permission.TURN_SCREEN_ON".equals(perm)) {
                return opAllowed("android:turn_screen_on");
            }
            if ("android.permission.MANAGE_MEDIA".equals(perm)) {
                return opAllowed("android:manage_media");
            }
        } catch (Throwable ignored) {
        }
        return null;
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
        if ("android.permission.SYSTEM_ALERT_WINDOW".equals(perm)) {
            return "android:system_alert_window";
        }
        if ("android.permission.WRITE_SETTINGS".equals(perm)) {
            return "android:write_settings";
        }
        if ("android.permission.REQUEST_INSTALL_PACKAGES".equals(perm)) {
            return "android:request_install_packages";
        }
        if ("android.permission.PACKAGE_USAGE_STATS".equals(perm)) {
            return "android:get_usage_stats";
        }
        if ("android.permission.MANAGE_EXTERNAL_STORAGE".equals(perm)) {
            return "android:manage_external_storage";
        }
        if ("android.permission.SCHEDULE_EXACT_ALARM".equals(perm)) {
            return "android:schedule_exact_alarm";
        }
        if ("android.permission.USE_FULL_SCREEN_INTENT".equals(perm)) {
            return "android:use_full_screen_intent";
        }
        if ("android.permission.TURN_SCREEN_ON".equals(perm)) {
            return "android:turn_screen_on";
        }
        if ("android.permission.ACCESS_NOTIFICATION_POLICY".equals(perm)) {
            return "android:access_notification_policy";
        }
        if ("android.permission.MANAGE_MEDIA".equals(perm)) {
            return "android:manage_media";
        }
        if ("android.permission.RECEIVE_BOOT_COMPLETED".equals(perm)) {
            return "android:receive_boot_completed";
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
        TextView row = line((on ? Tr.t("выдано  ") : Tr.t("нет  ")) + name, 16, true, on ? GREEN : RED);
        row.setPadding(0, dp(6), 0, dp(6));
        list.addView(row);
    }

    private void named(String name, String value, boolean ok) {
        TextView row = line((ok ? Tr.t("выдано  ") : Tr.t("нет  ")) + name + "  " + value, 16, true, ok ? GREEN : AMBER);
        row.setPadding(0, dp(6), 0, dp(6));
        list.addView(row);
    }

    private static String bucketName(int bucket) {
        if (bucket < 0) {
            return Tr.t("не прочиталась");
        }
        if (bucket <= 5) {
            return bucket + Tr.t(" исключение");
        }
        if (bucket <= 10) {
            return bucket + Tr.t(" активная");
        }
        if (bucket <= 20) {
            return bucket + Tr.t(" рабочий набор");
        }
        if (bucket <= 30) {
            return bucket + Tr.t(" частая");
        }
        if (bucket <= 40) {
            return bucket + Tr.t(" редкая");
        }
        return bucket + Tr.t(" ограниченная");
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
        Toast.makeText(this, Tr.t("Запрос root. Если KernelSU спросит — разреши."), Toast.LENGTH_SHORT).show();
        final String script = rootScript();
        new Thread(() -> {
            String out = runSu(script);
            ProbeActivity target = probeLive != null ? probeLive : ProbeActivity.this;
            target.runOnUiThread(() -> {
                ProbeActivity now = probeLive != null ? probeLive : target;
                rootLines.clear();
                rootColors.clear();
                now.parseRoot(out);
                now.show();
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
            addRoot(Tr.t("Root не запустился или оборвался. Разреши пакет в KernelSU и нажми ещё раз."), RED);
            if (out != null && out.length() > 0) {
                String tail = out.length() > 180 ? out.substring(0, 180) : out;
                addRoot(tail.replace('\n', ' '), GRAY);
            }
            return;
        }
        boolean rooted = out.contains("uid=0");
        addRoot(rooted ? Tr.t("Root есть, чтение прошло от uid 0.") : Tr.t("Root не дали. Строки ниже могут быть пустыми."),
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
                addRoot(yes ? Tr.t("Белый список батареи: да") : Tr.t("Белый список батареи: нет"), yes ? GREEN : AMBER);
            } else if (line.startsWith("BUCKET ")) {
                addRoot(Tr.t("Корзина через am: ") + line.substring("BUCKET ".length()), GREEN);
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
        addRoot(Tr.t("dumpsys: выдано ") + sigYes + Tr.t(", не выдано ") + sigNo, sigYes > 0 ? GREEN : AMBER);
        if (mismatch == 0) {
            addRoot("Расхождений dumpsys и API нет: что выдано, то экран тоже видит.", GREEN);
        } else {
            StringBuilder msg = new StringBuilder();
            msg.append(Tr.t("API ещё не видит ")).append(mismatch).append(": ");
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
            return mode.contains("ignore") ? Tr.t("Простой через root: снят") : Tr.t("Простой через root: не снят");
        }
        boolean allow = mode.contains(": allow") || mode.contains(":allow");
        return (allow ? Tr.t("режим allow  ") : Tr.t("режим не allow  ")) + name;
    }

    private static boolean opOk(String line) {
        if (line.contains("AUTO_REVOKE_PERMISSIONS_IF_UNUSED")) {
            return line.contains("ignore");
        }
        return line.contains(": allow") || line.contains(":allow");
    }

    private static String oxyLine(String line) {
        if (line.startsWith("OXY yes ")) {
            return Tr.t("Oxygen содержит пакет: ") + line.substring("OXY yes ".length());
        }
        if (line.startsWith("OXY miss ")) {
            return Tr.t("Файла нет, это не Oxygen: ") + line.substring("OXY miss ".length());
        }
        return Tr.t("Oxygen без пакета: ") + line.substring("OXY no ".length());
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
        return runSu(script, 25);
    }

    private String runSu(String script, int seconds) {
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
                boolean finished = process.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS);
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

    private String nfcState() {
        try {
            android.nfc.NfcAdapter adapter = android.nfc.NfcAdapter.getDefaultAdapter(this);
            if (adapter == null) {
                return Tr.t("на телефоне нет NFC, пункт в Настройках не появится");
            }
            return adapter.isEnabled()
                    ? Tr.t("фильтр метки объявлен, NFC включён")
                    : Tr.t("фильтр метки объявлен, NFC выключен");
        } catch (Throwable ignored) {
            return Tr.t("не прочиталось");
        }
    }

    private boolean nfcReady() {
        try {
            android.nfc.NfcAdapter adapter = android.nfc.NfcAdapter.getDefaultAdapter(this);
            return adapter != null && adapter.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Magisk сам показывает запрос. KernelSU и APatch — нет, их менеджер решает заранее. */
    private void askRootKind() {
        Toast.makeText(this, Tr.t("Пробую su. Если менеджер Magisk спросит — разреши."), Toast.LENGTH_LONG).show();
        new Thread(() -> {
            String out = runSu("echo ROOT_UID $(id -u 2>/dev/null)\n"
                    + "if [ -d /data/adb/magisk ] || [ -x /debug_ramdisk/magisk ] || command -v magisk >/dev/null 2>&1; then echo ROOT_KIND magisk; fi\n"
                    + "if [ -d /data/adb/ksu ] || [ -x /data/adb/ksu/bin/ksud ]; then echo ROOT_KIND kernelsu; fi\n"
                    + "if [ -d /data/adb/ap ] || [ -x /data/adb/apd ]; then echo ROOT_KIND apatch; fi\n"
                    + "exit 0\n");
            String kind = "не опознан";
            boolean rooted = out.contains("ROOT_UID 0");
            if (out.contains("ROOT_KIND magisk")) {
                kind = "Magisk";
            }
            if (out.contains("ROOT_KIND kernelsu")) {
                kind = "KernelSU";
            }
            if (out.contains("ROOT_KIND apatch")) {
                kind = "APatch";
            }
            if (out.contains("ROOT_KIND magisk") && out.contains("ROOT_KIND kernelsu")) {
                kind = "Magisk и KernelSU";
            }
            final String message;
            if (rooted && (kind.equals("KernelSU") || kind.equals("APatch") || kind.contains("KernelSU"))) {
                message = kind + Tr.t(": root уже выдан. Эти менеджеры сами окно не показывают, право ставится у них.");
            } else if (rooted) {
                message = kind + Tr.t(": root есть, su ответил uid 0.");
            } else if (kind.equals("KernelSU") || kind.equals("APatch")) {
                message = kind + Tr.t(" найден, но su не дал uid 0. Открой менеджер и разреши этот пакет. Сам он не спросит.");
            } else if (kind.equals("Magisk")) {
                message = "Magisk найден, но root не дан. Разреши запрос Magisk и нажми ещё раз.";
            } else if (out.length() == 0) {
                message = "su не ответил. Root-менеджер не найден или запретил вызов.";
            } else {
                message = "Root не опознан. Ответ su есть, uid 0 нет.";
            }
            final String shownKind = kind;
            final boolean tell = shownKind.contains("KernelSU") || "APatch".equals(shownKind)
                    || (!rooted && ("не опознан".equals(shownKind) || out.length() == 0));
            runOnUiThread(() -> {
                addRoot(message, rooted ? GREEN : AMBER);
                show();
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                if (tell) {
                    notifyRoot(message);
                }
            });
        }).start();
    }

    /** Уведомление, потому что KernelSU и APatch сами диалог не показывают. */
    private void notifyRoot(String message) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(
                        "root", "Root", NotificationManager.IMPORTANCE_DEFAULT);
                channel.setDescription(Tr.t("Запрос root у Magisk, KernelSU и APatch"));
                nm.createNotificationChannel(channel);
            }
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, "root")
                    : new Notification.Builder(this);
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(Tr.t("Тестовое приложение: root"))
                    .setContentText(message)
                    .setStyle(new Notification.BigTextStyle().bigText(message))
                    .setAutoCancel(true);
            nm.notify(7, builder.build());
        } catch (Throwable ignored) {
        }
    }

    private boolean detailed() {
        return "detail".equals(getSharedPreferences("probe", MODE_PRIVATE).getString("mode", "simple"));
    }

    private LinearLayout modeRow(boolean detailed) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(8));
        Button simple = button(Tr.t("Простой"));
        Button full = button(Tr.t("Подробный"));
        simple.setOnClickListener(v -> {
            getSharedPreferences("probe", MODE_PRIVATE).edit().putString("mode", "simple").apply();
            recreate();
        });
        full.setOnClickListener(v -> {
            getSharedPreferences("probe", MODE_PRIVATE).edit().putString("mode", "detail").apply();
            recreate();
        });
        markMode(detailed ? full : simple);
        row.addView(simple, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gap.leftMargin = dp(8);
        row.addView(full, gap);
        return row;
    }

    private void markMode(Button chosen) {
        chosen.setTextColor(Look.onAccent);
        GradientDrawable mark = new GradientDrawable();
        mark.setColor(Look.accent);
        mark.setCornerRadius(dp(16));
        chosen.setBackground(mark);
    }

    private void addLookSeg(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Оформление"));
        if (detailed) {
            root.addView(line(Tr.t("Системная тема повторяет тёмную или светлую схему Android. Светлая и тёмная фиксируют палитру этого стенда и не следуют за шторкой. Material You берёт цвета с обоев и по умолчанию выключен: без него остаются чёрный, белый и красный. Шрифт меняет подписи стенда. Журнал root остаётся моноширинным."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Тема, цвета с обоев и шрифт. Material You по умолчанию выключен."), 14, false, 0xFFB5B5B5));
        }
        root.addView(themeRow());
        android.content.SharedPreferences prefs = getSharedPreferences("probe", MODE_PRIVATE);
        root.addView(line(Tr.t("Шрифт"), 15, true, 0xFFFFFFFF));
        root.addView(choiceProbe(new String[] {"sans", "serif", "mono"}, new String[] {
                Tr.t("Гротеск"), Tr.t("Антиква"), Tr.t("Моно")
        }, prefs.getString("font_family", "sans"), "font_family"));
        root.addView(choiceProbe(new String[] {"s", "m", "l", "xl"}, new String[] {
                Tr.t("Мелкий"), Tr.t("Обычный"), Tr.t("Крупный"), Tr.t("Очень крупный")
        }, prefs.getString("font_scale", "m"), "font_scale"));
        mount(page, root);
    }

    private void addLangSeg(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Язык"));
        if (detailed) {
            root.addView(line(Tr.t("Русский стоит по умолчанию, даже если система на английском. English переводит подписи кнопок и пояснения. Имена прав, пакеты, команды root и протокол OxygenOS не переводятся: по ним стенд узнаёт ответ системы."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Русский по умолчанию. English — перевод подписей."), 14, false, 0xFFB5B5B5));
        }
        android.content.SharedPreferences prefs = getSharedPreferences("probe", MODE_PRIVATE);
        root.addView(choiceProbe(new String[] {"ru", "en"}, new String[] {
                "Русский", "English"
        }, prefs.getString("lang_mode", "ru"), "lang_mode"));
        mount(page, root);
    }

    private LinearLayout choiceProbe(String[] values, String[] labels, String current, String key) {
        android.content.SharedPreferences prefs = getSharedPreferences("probe", MODE_PRIVATE);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, 0);
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            Button choice = button(labels[i]);
            if (value.equals(current)) {
                markMode(choice);
            }
            choice.setOnClickListener(v -> {
                if (value.equals(prefs.getString(key, ""))) {
                    return;
                }
                prefs.edit().putString(key, value).apply();
                recreate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(6);
            }
            row.addView(choice, lp);
        }
        return row;
    }

    private void addAbout(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("О приложении"));
        TextView name = line(Tr.t("Тестовое приложение"), 22, true, 0xFFFFFFFF);
        name.setGravity(android.view.Gravity.CENTER);
        root.addView(name);
        TextView ver = line(Tr.t("Версия ") + versionName(), 16, false, 0xFFB5B5B5);
        ver.setGravity(android.view.Gravity.CENTER);
        root.addView(ver);
        root.addView(linkLine(Tr.t("Ссылка: "), "GitHub", "https://github.com/nickstokes215/apps-permissions"));
        TextView author = line(Tr.t("Автор: Константин Смирнов"), 15, false, 0xFFB5B5B5);
        author.setGravity(android.view.Gravity.CENTER);
        author.setPadding(0, dp(6), 0, dp(8));
        root.addView(author);
        root.addView(line(detailed
                ? Tr.t("Стенд читает, что система записала пакету ru.nickstokes215.testpermissions, и умеет сам пройти диалоги. Зелёное — запись принята и этот экран её увидел. Красное — отказ в том, что пакет просит диалогом, appops или pm grant. Серое «подпись» — право лежит в манифесте, прошивка обычному пакету его не сохраняет. Жёлтое — режим объявлен, экран его не читает. Серое и жёлтое в отказы не входят. ADD_VOICEMAIL синий: это право оператора. «Запросить все» открывает по очереди каждый диалог опасных прав, затем через root пишет шаги, пульс и тренировки. Экраны спецдоступа и VPN остаются на своих кнопках. Сегмент «Фоновая активность» проверяет службы, будильник, корзину, полный экран, буфер, оверлей и датчики на практике. Права сам стенд никому не раздаёт.")
                : Tr.t("Стенд проверяет, что система записала этому пакету. Права никому не раздаёт. «Запросить все» идёт по диалогам, потом шаги, пульс и тренировки через root."),
                14, false, 0xFFB5B5B5));
        mount(page, root);
    }

    private String versionName() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (name != null && name.length() > 0) {
                return name;
            }
        } catch (Throwable ignored) {
        }
        return "1.27";
    }

    private TextView linkLine(String prefix, String word, String url) {
        TextView view = new TextView(this);
        view.setGravity(android.view.Gravity.CENTER);
        view.setTextSize(16 * Look.fontScale);
        view.setTextColor(Look.text);
        view.setPadding(0, dp(8), 0, 0);
        String full = prefix + word;
        android.text.SpannableString span = new android.text.SpannableString(full);
        int start = prefix.length();
        span.setSpan(new android.text.style.UnderlineSpan(), start, full.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new android.text.style.ClickableSpan() {
            @Override
            public void onClick(android.view.View widget) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Throwable t) {
                    Toast.makeText(ProbeActivity.this, Tr.t("Ссылка не открылась"), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void updateDrawState(android.text.TextPaint paint) {
                paint.setColor(Look.accent);
                paint.setUnderlineText(true);
            }
        }, start, full.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(span);
        view.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        return view;
    }

    /** Системная, светлая, тёмная и тумблер Material You. По умолчанию тёмная, без динамических цветов. */
    private LinearLayout themeRow() {
        android.content.SharedPreferences prefs = getSharedPreferences("probe", MODE_PRIVATE);
        String mode = prefs.getString("theme_mode", "dark");
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] values = {"system", "light", "dark"};
        String[] labels = {Tr.t("Системная"), Tr.t("Светлая"), Tr.t("Тёмная")};
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            Button choice = button(labels[i]);
            if (value.equals(mode)) {
                choice.setTextColor(Look.onAccent);
                GradientDrawable mark = new GradientDrawable();
                mark.setColor(Look.accent);
                mark.setCornerRadius(dp(16));
                choice.setBackground(mark);
            }
            choice.setOnClickListener(v -> {
                if (value.equals(prefs.getString("theme_mode", "dark"))) {
                    return;
                }
                prefs.edit().putString("theme_mode", value).apply();
                recreate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(6);
            }
            row.addView(choice, lp);
        }
        wrap.addView(row);
        Switch dynamic = new Switch(this);
        dynamic.setText(Tr.t("Динамические цвета Material You"));
        dynamic.setTextColor(Look.text);
        dynamic.setChecked(prefs.getBoolean("theme_dynamic", false));
        dynamic.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean("theme_dynamic", checked).apply();
            recreate();
        });
        wrap.addView(dynamic);
        return wrap;
    }

    private EditText field(String value, String hint) {
        EditText edit = new EditText(this);
        edit.setText(Tr.t(value));
        edit.setHint(Tr.t(hint));
        edit.setSingleLine(true);
        edit.setTextColor(Look.text);
        edit.setHintTextColor(Look.muted);
        return edit;
    }

    private void addNotes(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Уведомления"));
        if (detailed) {
            root.addView(line(Tr.t("Здесь собираются все виды уведомлений, которые умеет поднять этот стенд, и тонкая настройка каждого. Канал создаётся заново под выбранные флаги: Android не даёт переписать звук уже созданного канала, поэтому смена тумблера — это новый канал, а не тишина «ничего не произошло». «Как настроено» берёт тумблеры ниже. «Тихое» глушит звук и вибрацию и ставит низкую важность. «Heads-up» — высокая важность, всплывает поверх. «Закреплённое» нельзя смахнуть, пока не нажмёшь «Убрать тестовые». «С кнопкой» добавляет действие, по нажатию тост. «С задержкой» ждёт секунды из поля и живёт только пока процесс жив: Job и точный будильник здесь не ставятся, их проверка в «Фоновой активности». «Все виды» ставит шесть разных уведомлений сразу. Пустой заголовок берёт «Проверка». Сначала нужно POST_NOTIFICATIONS, иначе кнопка спросит право и ничего не поставит. На заблокированном экране «Текст на блокировке» показывает текст, без него система прячет содержимое."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Тумблеры задают звук, вибрацию и вид. Кнопки ниже отправляют уведомление."), 14, false, 0xFFB5B5B5));
        }
        root.addView(line(Tr.t("Заголовок"), 15, true, 0xFFFFFFFF));
        noteTitle = field("", "Например: Проверка");
        root.addView(noteTitle);
        root.addView(line(Tr.t("Текст"), 15, true, 0xFFFFFFFF));
        noteBody = field("", "Например: Тестовое уведомление");
        root.addView(noteBody);
        root.addView(line(Tr.t("Секунды"), 15, true, 0xFFFFFFFF));
        noteDelay = field("5", "Например: 5");
        root.addView(noteDelay);
        noteSwitch(root, "note_sound", Tr.t("Звук"), true);
        noteSwitch(root, "note_vibrate", Tr.t("Вибрация"), true);
        noteSwitch(root, "note_lights", Tr.t("Индикатор"), false);
        noteSwitch(root, "note_heads", Tr.t("Heads-up, высокая важность"), true);
        noteSwitch(root, "note_ongoing", Tr.t("Не смахивать"), false);
        noteSwitch(root, "note_action", Tr.t("Кнопка действия"), false);
        noteSwitch(root, "note_public", Tr.t("Текст на блокировке"), true);
        noteSwitch(root, "note_badge", Tr.t("Значок на иконке"), true);
        pair(root,
                requestButton(Tr.t("Как настроено"), v -> sendTuned(8801, false)),
                requestButton(Tr.t("Тихое"), v -> sendPreset(8802, NotificationManager.IMPORTANCE_LOW, false, false, false, false)));
        pair(root,
                requestButton(Tr.t("Heads-up"), v -> sendPreset(8803, NotificationManager.IMPORTANCE_HIGH, false, true, true, false)),
                requestButton(Tr.t("Закреплённое"), v -> sendPreset(8804, NotificationManager.IMPORTANCE_LOW, true, false, false, false)));
        pair(root,
                requestButton(Tr.t("С кнопкой"), v -> sendPreset(8805, NotificationManager.IMPORTANCE_DEFAULT, false, true, false, true)),
                requestButton(Tr.t("С задержкой"), v -> {
                    int sec = readDelay();
                    Toast.makeText(this, Tr.t("Уведомление через ") + sec + Tr.t(" с"), Toast.LENGTH_SHORT).show();
                    handler.postDelayed(() -> sendTuned(8806, false), sec * 1000L);
                }));
        pair(root,
                requestButton(Tr.t("Все виды"), v -> sendAllKinds()),
                requestButton(Tr.t("Убрать тестовые"), v -> cancelNotes()));
        mount(page, root);
    }

    private void noteSwitch(LinearLayout root, String key, String label, boolean def) {
        android.content.SharedPreferences prefs = getSharedPreferences("probe", MODE_PRIVATE);
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(Look.text);
        sw.setTypeface(Look.face);
        sw.setTextSize(15 * Look.fontScale);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean(key, checked).apply());
        sw.setPadding(0, dp(4), 0, dp(2));
        root.addView(sw);
    }

    private boolean noteOn(String key, boolean def) {
        return getSharedPreferences("probe", MODE_PRIVATE).getBoolean(key, def);
    }

    private int readDelay() {
        int sec = 5;
        try {
            sec = Integer.parseInt(noteDelay.getText().toString().trim());
        } catch (Throwable ignored) {
        }
        if (sec < 1) {
            sec = 1;
        }
        if (sec > 600) {
            sec = 600;
        }
        return sec;
    }

    private void sendTuned(int id, boolean silentToast) {
        boolean heads = noteOn("note_heads", true);
        postNote(id,
                heads ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW,
                noteOn("note_ongoing", false),
                noteOn("note_sound", true),
                noteOn("note_vibrate", true),
                noteOn("note_lights", false),
                noteOn("note_action", false),
                noteOn("note_public", true),
                noteOn("note_badge", true),
                silentToast);
    }

    private void sendPreset(int id, int importance, boolean ongoing, boolean sound, boolean vibrate, boolean action) {
        postNote(id, importance, ongoing, sound, vibrate, false, action, true, true, false);
    }

    private void sendAllKinds() {
        postNote(8811, NotificationManager.IMPORTANCE_HIGH, false, true, true, false, false, true, true, true);
        postNote(8812, NotificationManager.IMPORTANCE_LOW, false, false, false, false, false, true, true, true);
        postNote(8813, NotificationManager.IMPORTANCE_LOW, true, false, false, false, false, true, false, true);
        postNote(8814, NotificationManager.IMPORTANCE_DEFAULT, false, true, false, false, true, true, true, true);
        postNote(8815, NotificationManager.IMPORTANCE_HIGH, false, true, true, false, true, true, true, true);
        postNote(8816, NotificationManager.IMPORTANCE_DEFAULT, false, false, true, true, false, false, true, true);
        Toast.makeText(this, Tr.t("Поставлены все виды"), Toast.LENGTH_SHORT).show();
    }

    private void cancelNotes() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        int[] ids = {8801, 8802, 8803, 8804, 8805, 8806, 8811, 8812, 8813, 8814, 8815, 8816};
        for (int i = 0; i < ids.length; i++) {
            nm.cancel(ids[i]);
        }
        Toast.makeText(this, Tr.t("Тестовые уведомления сняты"), Toast.LENGTH_SHORT).show();
    }

    private void postNote(int id, int importance, boolean ongoing, boolean sound, boolean vibrate,
                          boolean lights, boolean action, boolean publicLock, boolean badge, boolean quietToast) {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 9);
            Toast.makeText(this, Tr.t("Сначала разреши уведомления и нажми ещё раз"), Toast.LENGTH_LONG).show();
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        String channel = "tp" + id + "i" + importance
                + (sound ? "s" : "q")
                + (vibrate ? "v" : "n")
                + (lights ? "l" : "d")
                + (ongoing ? "o" : "x");
        String channelName = (sound ? Tr.t("со звуком") : Tr.t("без звука"))
                + (vibrate ? Tr.t(", вибрация") : "")
                + (ongoing ? Tr.t(", закреплено") : "");
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel made = new NotificationChannel(channel, channelName, importance);
            if (!sound) {
                made.setSound(null, null);
            }
            made.enableVibration(vibrate);
            made.enableLights(lights);
            made.setShowBadge(badge);
            if (Build.VERSION.SDK_INT >= 29) {
                made.setLockscreenVisibility(publicLock
                        ? Notification.VISIBILITY_PUBLIC
                        : Notification.VISIBILITY_SECRET);
            }
            nm.createNotificationChannel(made);
        }
        String title = noteTitle.getText() == null || noteTitle.getText().toString().trim().length() == 0
                ? Tr.t("Проверка") : noteTitle.getText().toString();
        String text = noteBody.getText() == null ? "" : noteBody.getText().toString();
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, channel)
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(!ongoing)
                .setOngoing(ongoing)
                .setVisibility(publicLock ? Notification.VISIBILITY_PUBLIC : Notification.VISIBILITY_SECRET);
        if (vibrate) {
            builder.setVibrate(new long[] {0, 180, 80, 180});
        }
        if (lights) {
            builder.setLights(0xFFEB0028, 400, 400);
        }
        if (action) {
            PendingIntent tap = PendingIntent.getActivity(this, id, new Intent(this, ProbeActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(new Notification.Action.Builder(null, Tr.t("Проверка"), tap).build());
        }
        nm.notify(id, builder.build());
        if (!quietToast) {
            Toast.makeText(this, Tr.t("Уведомление поставлено"), Toast.LENGTH_SHORT).show();
        }
    }

    private void addToasts(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Toast-уведомления"));
        if (detailed) {
            root.addView(line(Tr.t("«Короткий» и «Длинный» — обычный Toast. На Android 11 и новее угол выбирает система, почти всегда низ экрана. «Три подряд» ставит три коротких с паузой, очередь системная. «Сверху», «По центру» и «Снизу» рисуют своё окно TYPE_APPLICATION_OVERLAY. Оно встаёт только если уже выдан показ поверх других окон. Иначе будет обычный тост внизу, без ошибки в журнале. Текст берётся из поля. Своё окно не переживает смену приложения так, как системный тост: его гасит таймер."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Короткий и длинный — системный тост. Позиции — своё окно, если разрешён показ поверх."), 14, false, 0xFFB5B5B5));
        }
        toastBody = field("Проверка тоста", "Текст тоста");
        root.addView(toastBody);
        triple(root,
                requestButton(Tr.t("Короткий"), v -> showProbeToast(false, 1, 0)),
                requestButton(Tr.t("Длинный"), v -> showProbeToast(true, 1, 0)),
                requestButton(Tr.t("Три подряд"), v -> showProbeToast(false, 3, 0)));
        triple(root,
                requestButton(Tr.t("Сверху"), v -> showProbeToast(true, 1, android.view.Gravity.TOP)),
                requestButton(Tr.t("По центру"), v -> showProbeToast(true, 1, android.view.Gravity.CENTER)),
                requestButton(Tr.t("Снизу"), v -> showProbeToast(false, 1, android.view.Gravity.BOTTOM)));
        mount(page, root);
    }

    private void showProbeToast(boolean longToast, int count, int gravity) {
        String text = toastBody.getText() == null ? "" : toastBody.getText().toString();
        if (text.length() == 0) {
            text = "Проверка тоста";
        }
        final String shown = text;
        for (int i = 0; i < count; i++) {
            handler.postDelayed(() -> {
                if (gravity != 0 && Settings.canDrawOverlays(this)) {
                    overlayToast(shown, gravity, longToast ? 3200 : 1600);
                } else {
                    Toast.makeText(this, shown, longToast ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
                }
            }, i * 700L);
        }
    }

    private void overlayToast(String text, int gravity, int ms) {
        try {
            TextView view = line(text, 15, false, 0xFFFFFFFF);
            view.setBackgroundColor(0xEE222222);
            view.setPadding(dp(16), dp(10), dp(16), dp(10));
            android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
            android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Build.VERSION.SDK_INT >= 26
                            ? android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : android.view.WindowManager.LayoutParams.TYPE_PHONE,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = gravity | android.view.Gravity.CENTER_HORIZONTAL;
            if (gravity == android.view.Gravity.TOP) {
                lp.y = dp(48);
            }
            wm.addView(view, lp);
            handler.postDelayed(() -> {
                try {
                    wm.removeView(view);
                } catch (Throwable ignored) {
                }
            }, ms);
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Своё окно не встало: ") + t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
        }
    }

    private void addSpeed(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Скорость сети"));
        if (detailed) {
            root.addView(line(Tr.t("Сначала короткий HEAD к ya.ru: это задержка до первого ответа, не скорость канала. Потом один поток качает файл около 6 МБ, не дольше 20 секунд. Если первый адрес не открылся, берётся запасной. Это не рейтинг оператора и не несколько серверов: один поток через ту сеть, которая сейчас у процесса, включая уже включённый VPN. Цифра — мегабиты в секунду по фактически пришедшим байтам. Мало данных строка не называет скоростью."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Задержка и одна загрузка через текущую сеть."), 14, false, 0xFFB5B5B5));
        }
        speedView = line(Tr.t("Ещё не мерили."), 14, false, 0xFFB5B5B5);
        root.addView(speedView);
        root.addView(requestButton(Tr.t("Проверить скорость"), v -> runSpeed()));
        mount(page, root);
    }

    private void runSpeed() {
        speedView.setText(Tr.t("Меряю…"));
        speedView.setTextColor(0xFFF6C445);
        new Thread(() -> {
            StringBuilder report = new StringBuilder();
            try {
                long t0 = SystemClock.elapsedRealtime();
                java.net.HttpURLConnection ping = (java.net.HttpURLConnection) new java.net.URL("https://ya.ru").openConnection();
                ping.setConnectTimeout(8000);
                ping.setReadTimeout(8000);
                ping.setRequestMethod("HEAD");
                ping.setInstanceFollowRedirects(true);
                int code = ping.getResponseCode();
                long latency = SystemClock.elapsedRealtime() - t0;
                ping.disconnect();
                report.append(Tr.t("Задержка ya.ru: ")).append(latency).append(Tr.t(" мс, ответ ")).append(code).append(".\n");
            } catch (Throwable t) {
                report.append(Tr.t("Задержка не прочиталась: ")).append(t.getClass().getSimpleName()).append(".\n");
            }
            String[] urls = {
                    "https://speed.cloudflare.com/__down?bytes=6000000",
                    "https://proof.ovh.net/files/10Mb.dat"
            };
            boolean got = false;
            for (int i = 0; i < urls.length && !got; i++) {
                java.net.HttpURLConnection conn = null;
                try {
                    conn = (java.net.HttpURLConnection) new java.net.URL(urls[i]).openConnection();
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(20000);
                    conn.setRequestProperty("User-Agent", "TestPermissions/1.27");
                    java.io.InputStream in = conn.getInputStream();
                    byte[] buf = new byte[16384];
                    long bytes = 0;
                    long start = SystemClock.elapsedRealtime();
                    int n;
                    while ((n = in.read(buf)) > 0 && SystemClock.elapsedRealtime() - start < 20000L) {
                        bytes += n;
                    }
                    in.close();
                    long ms = Math.max(1L, SystemClock.elapsedRealtime() - start);
                    if (bytes < 100000L) {
                        report.append(Tr.t("Мало данных с ")).append(urls[i]).append(" (").append(bytes).append(Tr.t(" байт).\n"));
                        continue;
                    }
                    double mbps = (bytes * 8.0 / 1000000.0) / (ms / 1000.0);
                    report.append(String.format(java.util.Locale.US, "Загрузка: %.2f Мбит/с, %d КБ за %d мс.",
                            mbps, bytes / 1024L, ms));
                    got = true;
                } catch (Throwable t) {
                    report.append(Tr.t("Адрес не открылся: ")).append(t.getClass().getSimpleName()).append(".\n");
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
            if (!got) {
                report.append(Tr.t("Скорость не посчитана: оба адреса недоступны."));
            }
            String text = report.toString();
            handler.post(() -> {
                speedView.setText(text);
                speedView.setTextColor(0xFF7DCEA0);
            });
        }, "speed").start();
    }

    private void addCatalog(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Запросы по одному"));
        if (detailed) {
            root.addView(line(Tr.t("Каждая кнопка открывает свой запрос. «Запросить все» наверху идёт отдельно: группа за группой, потом root пишет шаги, пульс и тренировки и не открывает экран «Требуется обновление». Чужое право (Termux, Shizuku, Tasker) рисует диалог, когда на телефоне стоит владелец этого права. Спецдоступ открывает системную страницу и включает пункт там. Кнопка VPN вызывает системный запрос туннеля. Если VPN уже работает, сначала вопрос: на OxygenOS этот запрос может оборвать текущее подключение. Живой прогон служб, будильника, буфера и датчиков — в сегменте «Фоновая активность», эти кнопки его не подменяют."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Один запрос на кнопку. «Запросить все» идёт сверху, по диалогам."), 14, false, 0xFFB5B5B5));
        }
        java.util.ArrayList<Button> compact = detailed ? null : new java.util.ArrayList<Button>();
        catalog(root, compact, "Поверх других окон",
                "Страница «поверх других окон». Система пишет флаг, и пакет может рисовать своё окно над чужими. Тосты сверху и по центру встают после этой галочки. Обычного диалога «разрешить» у этого права нет: включается именно здесь.",
                this::askOverlay);
        catalog(root, compact, "Изменение системных настроек",
                "WRITE_SETTINGS. Страница разрешает пакету писать системные настройки: яркость, таймаут экрана и соседние поля. Запись идёт через Settings.System, одна страница на этот пакет.",
                this::askWriteSettings);
        catalog(root, compact, "Все файлы",
                "Доступ ко всему хранилищу: любой каталог, не только свои файлы и выбранные фото. С Android 11 это отдельная страница «все файлы». READ_EXTERNAL_STORAGE её не заменяет.",
                this::askAllFiles);
        catalog(root, compact, "Будильники и напоминания",
                "Страница точных будильников. Кнопка открывает список, галочку ставишь там. Система показывает пакет в списке, когда он не спрятан правилом батареи. Точный будильник потом будит процесс в назначенную секунду.",
                this::askAlarms);
        catalog(root, compact, "Управление Wi-Fi",
                "CHANGE_WIFI_STATE. Страница разрешает этому пакету включать и выключать Wi-Fi и менять его состояние. Имя сети, пароль и сохранённые точки здесь не выдаются: они живут в других правах. Если на OxygenOS отдельного экрана нет, откроется общий Wi-Fi. Право в манифесте уже есть. Галочку ставит система на своей странице, обычного диалога «разрешить» у этого пункта нет.",
                this::askWifi);
        catalog(root, compact, "Премиум-SMS",
                "SMS_FINANCIAL_TRANSACTIONS, платные короткие номера. Пакет появляется в списке, только если право объявлено в манифесте. Галочку ставит эта страница, обычный pm grant её часто не заменяет. Чужие пакеты список не чистит. Пока галочки нет, отправка на платный номер этим пакетом будет отказана.",
                this::askPremium);
        catalog(root, compact, "NFC-метка",
                "Страница NFC. Фильтр метки уже объявлен в манифесте: text/plain, TECH и TAG. В списке «запуск меткой» пакет появляется после отдельной записи системы. Эта кнопка открывает страницу, где эту запись включают.",
                this::askNfc);
        catalog(root, compact, "Данные об использовании",
                "PACKAGE_USAGE_STATS. Статистика: сколько какое приложение было на экране и когда его открывали. Лаунчеры и экономия батареи читают её отсюда. Это не доступ к файлам и не корзина App Standby: корзину своего пакета читает сегмент «Фоновая активность». Включается в общем списке. Без галочки UsageStatsManager для чужих пакетов пустой.",
                this::askUsage);
        catalog(root, compact, "Установка пакетов",
                "REQUEST_INSTALL_PACKAGES. Страница «неизвестные приложения» пишет разрешение ставить APK именно этому пакету. Дальше установка идёт его запросом, не через магазин. Это не INSTALL_PACKAGES подписи системы и не запись установщика com.android.vending: ту делает сегмент «Установка» через root, команда там написана целиком.",
                this::askInstall);
        catalog(root, compact, Tr.t("Энергосбережение"),
                "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS. Диалог «не экономить батарею» для этого пакета. Если он уже в белом списке, окно закрывается сразу, а в детальной проверке строка уже зелёная. Это не App Standby Bucket и не гибернация: их смотрит сегмент «Фоновая активность». Чужие пакеты из белого списка не выкидываются.",
                this::askBattery);
        catalog(root, compact, Tr.t("Не беспокоить"),
                "ACCESS_NOTIFICATION_POLICY. После включения пакет читает и меняет правила «Не беспокоить»: режим тишины, исключения, приоритет. Это не слушатель чужих уведомлений. Слушатель включается соседней кнопкой и пишет службу в enabled_notification_listeners. Без этой галочки смена политики вернёт отказ.",
                this::askDnd);
        catalog(root, compact, "Слушатель уведомлений",
                "Список доступа к уведомлениям. Служба ListenService этого пакета объявлена и сама по себе пустая, кроме кольца последних заголовков для сегмента «Фоновая активность». Включение пишет её в enabled_notification_listeners. Чужие службы список не трогает. На Android 13–15 sideload без ACCESS_RESTRICTED_SETTINGS в этот список часто не пускают: флаг ставит «Выдача привилегий», не эта кнопка.",
                this::askListener);
        catalog(root, compact, Tr.t("Специальные возможности"),
                "Список служб. Служба этого пакета пустая: события она не разбирает, пункт нужен, чтобы его включили и строка в детальной проверке стала зелёной. Обновление пакета снимает галочку. Ниже в этом сегменте кнопка через root пишет её обратно.",
                () -> openFirst(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        catalog(root, compact, "Администратор устройства",
                "Запрос администратора, которого этот пакет объявил в манифесте. Первый раз открывается согласие, дальше — список «Приложения администратора», где переключатель уже стоит. Чужого администратора кнопка не включает. Снять потом можно только из того списка или из самого приложения. Обычный отзыв прав администратора не снимает, данные пакета при этом не стираются.",
                () -> openScreen(0));
        catalog(root, compact, "Полный экран уведомления",
                "USE_FULL_SCREEN_INTENT. Право показать уведомление на весь экран, как входящий, в том числе на блокировке. С Android 14 его перестали давать всем подряд: кнопка открывает страницу именно этого пакета, галочка пишется туда. Живой пробой с паузой 5 секунд, чтобы успеть погасить экран, лежит в «Фоновой активности». Без галочки интент схлопывается в обычную шторку.",
                this::askFullScreen);
        catalog(root, compact, "VPN",
                "Системный запрос туннеля. Служба VPN у пакета пустая: согласие записывается, свой туннель она не поднимает. Если другой VPN уже работает, сначала вопрос, потому что на OxygenOS этот запрос может оборвать текущее подключение. Зелёная строка в детальной проверке — режим android:activate_vpn уже allow.",
                this::askVpn);
        catalog(root, compact, "Приложение для отладки",
                "Пишет этот пакет в debug_app — пункт «приложение для отладки». Рядом открываются параметры разработчика. Запись встаёт, если есть право менять защищённые настройки. Иначе строка в проверке останется отказом.",
                this::askDebug);
        catalog(root, compact, Tr.t("Запись экрана"),
                "Диалог трансляции. После согласия служба поднимает индикатор и считает кадры. Остановка — в карточке трансляции или в уведомлении. Каждый запуск берёт новое согласие.",
                this::beginCastConsent);
        catalog(root, compact, "Роль SMS",
                "Просит сделать этот пакет приложением SMS по умолчанию. Роль переключается сразу, обработчик сообщений меняется. Своей программы для приёма SMS у пакета нет, после проверки роль удобно вернуть своему приложению. В цепочку «Запросить все» эта кнопка не входит.",
                this::askSmsRole);
        catalog(root, compact, "Отпечаток",
                "Системное окно биометрии. Палец сверяется с тем, что уже лежит в системе, в пакет отпечаток не копируется. Результат приходит тостом. Если отпечаток не настроен, система скажет об этом сама. USE_BIOMETRIC и USE_FINGERPRINT в манифесте уже есть. Это не администратор и не доступ к чужим данным.",
                this::askBiometric);
        catalog(root, compact, "Здоровье и спорт",
                "Сначала обычный диалог ACTIVITY_RECOGNITION: это распознавание активности, его пишет сама система. Дальше три права Health Connect — READ_STEPS, READ_HEART_RATE и READ_EXERCISE. Их нельзя честно получить окном «Здоровье и спорт»: контроллер сейчас в бете и на стороннем пакете показывает «Требуется обновление», хотя обновлять тут нечего, пакет он просто не принимает. Поэтому кнопка не открывает этот экран второй раз. Шаги, пульс и тренировки пишутся через root командой pm grant, теми же битами, которые записал бы контроллер. Если root не ответил или прошивка не сохранила право, в детальной проверке строка останется красной, и это честный отказ, а не забытый диалог.",
                this::askHealth);
        catalog(root, compact, "Управление медиа",
                "MANAGE_MEDIA. Страница управления чужими медиа без выбора каждого файла. Это не «все файлы» и не частичный доступ к фото Android 14: режим READ_MEDIA_VISUAL_USER_SELECTED проверяется в «Фоновой активности», там же виден счётчик строк MediaStore. Если экрана на сборке нет, тост скажет об этом, строка права в манифесте останется.",
                () -> openSpecial("android.settings.REQUEST_MANAGE_MEDIA", true));
        catalog(root, compact, "Включение экрана",
                "TURN_SCREEN_ON. Страница права включать экран из фона, без полноэкранного уведомления входящего. На сборках, где пункт есть, галочка пишется там. Если экрана нет, тост скажет об этом. Живой полный экран с паузой 5 секунд — другая проверка, она в «Фоновой активности».",
                () -> openSpecial("android.settings.TURN_SCREEN_ON_SETTINGS", true));
        catalog(root, compact, "Termux: RUN_COMMAND",
                "Право com.termux.permission.RUN_COMMAND. Диалог рисует система, только когда Termux установлен и владеет этим правом. Строка уже лежит в манифесте этого пакета. Без Termux окна не будет, и это не отказ Android, а отсутствие владельца права. Модуль выдачи сам Termux не ставит.",
                () -> askOwned("com.termux.permission.RUN_COMMAND", "Termux"), "com.termux");
        catalog(root, compact, "Terminal Emulator: RUN_SCRIPT",
                "Право запускать скрипт в Terminal Emulator, jackpal.androidterm.permission.RUN_SCRIPT. Диалог открывает установленный владелец. Без него кнопка ничего не покажет. Это не root и не команда su.",
                () -> askOwned("jackpal.androidterm.permission.RUN_SCRIPT", "Terminal Emulator"), "jackpal.androidterm");
        catalog(root, compact, "Terminal Emulator: APPEND_TO_PATH",
                "Право дописать каталог в конец PATH терминала. Владелец — Terminal Emulator. От RUN_SCRIPT это отдельная строка: можно разрешить путь и не разрешать запуск, и наоборот.",
                () -> askOwned("jackpal.androidterm.permission.APPEND_TO_PATH", "Terminal Emulator"), "jackpal.androidterm");
        catalog(root, compact, "Terminal Emulator: PREPEND_TO_PATH",
                "Право дописать каталог в начало PATH терминала, раньше системных каталогов. Владелец — Terminal Emulator. Без установленного приложения диалога нет.",
                () -> askOwned("jackpal.androidterm.permission.PREPEND_TO_PATH", "Terminal Emulator"), "jackpal.androidterm");
        catalog(root, compact, "TermOne Plus: RUN_SCRIPT",
                "То же назначение, что RUN_SCRIPT у Terminal Emulator, но владелец другой: TermOne Plus, право com.termoneplus.permission.RUN_SCRIPT. Галочка одного терминала второму не передаётся.",
                () -> askOwned("com.termoneplus.permission.RUN_SCRIPT", "TermOne Plus"), "com.termoneplus");
        catalog(root, compact, "NetHunter: RUN_SCRIPT",
                "Скрипт в терминале NetHunter без отдельного su. Диалог только если NetHunter установлен и владеет правом com.offsec.nhterm.permission.RUN_SCRIPT. Root эта строка сама не выдаёт.",
                () -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT", "NetHunter"), "com.offsec.nhterm");
        catalog(root, compact, "NetHunter: RUN_SCRIPT_SU",
                "Скрипт NetHunter от имени оболочки. Диалог открывает установленный NetHunter. Это не выдача root менеджером Magisk или KernelSU: su по-прежнему спрашивает свой менеджер. Без NetHunter окна нет.",
                () -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT_SU", "NetHunter"), "com.offsec.nhterm");
        catalog(root, compact, "NetHunter: RUN_SCRIPT_NH",
                "Скрипт в окружении NetHunter, отдельно от обычного RUN_SCRIPT. Нужен установленный NetHunter. Чужие терминалы это право не показывают.",
                () -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT_NH", "NetHunter"), "com.offsec.nhterm");
        catalog(root, compact, "NetHunter: RUN_SCRIPT_NH_LOGIN",
                "Скрипт NetHunter с входом в оболочку. Тоже только при установленном владельце. От RUN_SCRIPT_NH отличается тем, что просит сессию входа, а не разовый запуск.",
                () -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT_NH_LOGIN", "NetHunter"), "com.offsec.nhterm");
        catalog(root, compact, "Shizuku: API_V23",
                "Право звать API Shizuku, moe.shizuku.manager.permission.API_V23. Диалог показывает установленный менеджер Shizuku. Это не root: Shizuku ходит через adb или свой сервис, а допуск su остаётся у менеджера root. Без Shizuku диалога нет.",
                () -> askOwned("moe.shizuku.manager.permission.API_V23", "Shizuku"), "moe.shizuku.privileged.api");
        catalog(root, compact, "Tasker: RUN_TASKS",
                "Право запускать задачи Tasker, net.dinglisch.android.tasker.PERMISSION_RUN_TASKS. Без установленного Tasker система диалог не рисует. Само по себе это право задачи не создаёт, только разрешает их вызов из этого пакета.",
                () -> askOwned("net.dinglisch.android.tasker.PERMISSION_RUN_TASKS", "Tasker"), "net.dinglisch.android.taskerm");
        catalog(root, compact, "Голосовая почта",
                "ADD_VOICEMAIL — право оператора, com.android.voicemail.permission.ADD_VOICEMAIL. Обычный пакет его не получает, в детальной проверке строка синяя, не красная: это не отказ диалога, а чужая подпись. Кнопка всё равно пробует диалог, если на телефоне стоит приложение голосовой почты, которое владеет правом.",
                () -> askOwned("com.android.voicemail.permission.ADD_VOICEMAIL", "приложение голосовой почты"));
        if (compact != null) {
            stackPairs(root, compact);
        }
        addA11yHold(root, detailed);
        mount(page, root);
    }

    private void catalog(LinearLayout root, java.util.ArrayList<Button> compact, String title, String about, Runnable action) {
        catalog(root, compact, title, about, action, null);
    }

    private void catalog(LinearLayout root, java.util.ArrayList<Button> compact, String title, String about, Runnable action, String find) {
        if (compact != null && find == null) {
            compact.add(requestButton(title, v -> action.run()));
            return;
        }
        TextView name = line(title, 16, true, 0xFFFFFFFF);
        name.setPadding(0, dp(10), 0, 0);
        if (find != null) {
            underlineFind(name, find);
        }
        root.addView(name);
        root.addView(line(about, 13, false, 0xFFB5B5B5));
        root.addView(requestButton(Tr.t("Запросить") + ": " + title, v -> action.run()));
    }

    /** Подчёркнутое имя ищет пакет в Google. Нажатие на название, не на кнопку запроса. */
    private void underlineFind(TextView name, String query) {
        String shown = String.valueOf(name.getText());
        android.text.SpannableString span = new android.text.SpannableString(shown);
        span.setSpan(new android.text.style.UnderlineSpan(), 0, shown.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        name.setText(span);
        name.setTextColor(Look.accent);
        name.setOnClickListener(v -> {
            try {
                String url = "https://www.google.com/search?q=" + Uri.encode(query + " android");
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Throwable t) {
                Toast.makeText(this, Tr.t("Поиск не открылся"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void askOverlay() {
        openFirst(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
    }

    private void askWriteSettings() {
        openFirst(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private void askAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) {
            openFirst(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else {
            Toast.makeText(this, Tr.t("На этой версии Android отдельной страницы нет"), Toast.LENGTH_SHORT).show();
        }
    }

    private void askUsage() {
        openFirst(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
    }

    private void askInstall() {
        if (Build.VERSION.SDK_INT >= 26) {
            openFirst(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
        }
    }

    private void askBattery() {
        openFirst(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())),
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    private void askDnd() {
        openFirst(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
    }

    private void askListener() {
        openFirst(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    private void askFullScreen() {
        if (Build.VERSION.SDK_INT >= 34) {
            openFirst(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
        } else {
            Toast.makeText(this, Tr.t("Отдельная страница полного экрана есть с Android 14"), Toast.LENGTH_SHORT).show();
        }
    }

    private void askDebug() {
        final String pkg = getPackageName();
        Toast.makeText(this, Tr.t("Пишу приложение для отладки через root"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String out = runSu("settings put global debug_app " + pkg + "\n"
                    + "settings put global wait_for_debugger 0\n"
                    + "echo DEBUG_APP $(settings get global debug_app)\nexit 0\n", 20);
            final boolean ok = out != null && out.contains(pkg);
            runOnUiThread(() -> {
                Toast.makeText(this, ok
                        ? Tr.t("Пакет записан как приложение для отладки")
                        : Tr.t("Root не записал debug_app"), Toast.LENGTH_LONG).show();
                openFirst(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            });
        }, "debug-app").start();
    }

    private void askSmsRole() {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, Tr.t("Роли приложений есть с Android 10"), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            android.app.role.RoleManager roles = (android.app.role.RoleManager) getSystemService(android.app.role.RoleManager.class);
            if (roles == null || !roles.isRoleAvailable(android.app.role.RoleManager.ROLE_SMS)) {
                Toast.makeText(this, Tr.t("Роль SMS на этой прошивке недоступна"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (roles.isRoleHeld(android.app.role.RoleManager.ROLE_SMS)) {
                Toast.makeText(this, Tr.t("Роль SMS уже у этого пакета"), Toast.LENGTH_SHORT).show();
                return;
            }
            startActivityForResult(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_SMS), 43);
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Запрос роли не открылся"), Toast.LENGTH_SHORT).show();
        }
    }

    private void askBiometric() {
        try {
            android.os.CancellationSignal signal = new android.os.CancellationSignal();
            android.hardware.biometrics.BiometricPrompt prompt = new android.hardware.biometrics.BiometricPrompt.Builder(this)
                    .setTitle(Tr.t("Проверка отпечатка"))
                    .setDescription(Tr.t("Только тест. Отпечаток никуда не уходит."))
                    .setNegativeButton(Tr.t("Отмена"), command -> handler.post(command), (dialog, which) ->
                            Toast.makeText(this, Tr.t("Отмена"), Toast.LENGTH_SHORT).show())
                    .build();
            prompt.authenticate(signal, command -> handler.post(command),
                    new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result) {
                            Toast.makeText(ProbeActivity.this, Tr.t("Отпечаток принят"), Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            Toast.makeText(ProbeActivity.this, Tr.t("Отпечаток: ") + errString, Toast.LENGTH_SHORT).show();
                        }
                    });
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Окно отпечатка не открылось"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 81 || requestCode == 82) {
            takeContact(requestCode, resultCode, data);
            return;
        }
        if (requestCode == 93) {
            deliverCastConsent(resultCode, data);
            return;
        }
        if (requestCode == 79) {
            show();
            if (asking) {
                handler.post(this::askStep);
            }
            return;
        }
        if (requestCode == 43) {
            Toast.makeText(this, resultCode == RESULT_OK ? Tr.t("Роль SMS принята") : Tr.t("Роль SMS не принята"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openScreens() {
        final String[] labels = {
                "Администратор устройства",
                Tr.t("Специальные возможности"),
                "Служба этого приложения",
                "Слушатель уведомлений",
                "Поверх других окон",
                "Все файлы",
                Tr.t("Энергосбережение"),
                "Будильники и напоминания",
                Tr.t("Не беспокоить"),
                "Изменение настроек",
                "Данные об использовании",
                "Запуск NFC-меткой",
                "Премиум-SMS",
                "Управление Wi-Fi"
        };
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF121212);
        box.setPadding(dp(12), dp(12), dp(12), dp(8));
        TextView title = line(Tr.t("Экраны прав"), 18, true, 0xFFFFFFFF);
        title.setPadding(dp(8), dp(4), dp(8), dp(8));
        box.addView(title);
        TextView note = line(Tr.t("Пункт открывает системную страницу и остаётся на ней. Список показывает то, что пакет реально может запросить или куда система его пускает."), 13, false, 0xFFB5B5B5);
        note.setPadding(dp(8), 0, dp(8), dp(8));
        box.addView(note);
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            TextView row = line(labels[i], 16, false, 0xFFFFFFFF);
            row.setPadding(dp(8), dp(12), dp(8), dp(12));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                openScreen(which);
            });
            box.addView(row);
        }
        scroll.addView(box);
        scroll.setBackgroundColor(0xFF121212);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0xFF121212));
        }
        dialog.show();
    }

    private Intent adminList() {
        Intent intent = new Intent();
        intent.setClassName("com.android.settings", "com.android.settings.Settings$DeviceAdminSettingsActivity");
        return intent;
    }

    private void openFirst(Intent... intents) {
        for (int i = 0; i < intents.length; i++) {
            try {
                startActivity(intents[i]);
                return;
            } catch (Throwable ignored) {
            }
        }
        Toast.makeText(this, Tr.t("Этот экран прошивка не открыла"), Toast.LENGTH_SHORT).show();
    }

    private void openScreen(int which) {
        try {
            Intent intent;
            Uri pkg = Uri.parse("package:" + getPackageName());
            switch (which) {
                case 0:
                    DevicePolicyManager policy = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
                    ComponentName mine = new ComponentName(this, AdminRecv.class);
                    boolean already = policy != null && policy.isAdminActive(mine);
                    if (already) {
                        openFirst(
                                new Intent("android.settings.DEVICE_ADMIN_SETTINGS"),
                                adminList(),
                                new Intent().setClassName("com.android.settings",
                                        "com.oplus.settings.feature.security.OplusDeviceAdminSettings"),
                                new Intent(Settings.ACTION_SECURITY_SETTINGS));
                    } else {
                        openFirst(
                                new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, mine)
                                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                                "Тестовое приложение. Нужно только чтобы пункт администратора можно было включить руками."),
                                new Intent("android.settings.DEVICE_ADMIN_SETTINGS"),
                                adminList());
                    }
                    return;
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
                    openFirst(
                            new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    .setPackage("com.android.settings"),
                            new Intent().setClassName("com.android.settings",
                                    "com.android.settings.Settings$HighPowerApplicationsActivity"),
                            new Intent().setClassName("com.oplus.battery",
                                    "com.oplus.powermanager.fuelgaue.PowerConsumptionActivity"),
                            new Intent("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL")
                                    .putExtra("android.provider.extra.APP_PACKAGE", getPackageName())
                                    .setPackage("com.android.settings"),
                            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
                    return;
                case 7:
                    openFirst(
                            new Intent().setClassName("com.android.settings",
                                    "com.android.settings.Settings$AlarmsAndRemindersActivity"),
                            new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg),
                            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
                    return;
                case 8:
                    intent = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
                    break;
                case 9:
                    intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg);
                    break;
                case 10:
                    intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                    break;
                case 11:
                    intent = new Intent(Settings.ACTION_NFC_SETTINGS);
                    break;
                case 12:
                    openFirst(
                            new Intent().setClassName("com.android.settings",
                                    "com.android.settings.Settings$PremiumSmsAccessActivity"),
                            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
                    return;
                case 13:
                    openFirst(
                            new Intent().setClassName("com.android.settings",
                                    "com.android.settings.Settings$ChangeWifiStateActivity"),
                            new Intent(Settings.ACTION_WIFI_SETTINGS));
                    return;
                default:
                    intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                    break;
            }
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Этот экран прошивка не открыла"), Toast.LENGTH_SHORT).show();
        }
    }

    private TextView head(String text) {
        TextView view = line(text, 15, true, 0xFFFFFFFF);
        view.setPadding(0, dp(14), 0, dp(4));
        return view;
    }

    private TextView line(String text, int sp, boolean bold, int color) {
        if (color == 0xFFFFFFFF) {
            color = Look.text;
        } else if (color == 0xFFB5B5B5) {
            color = Look.body;
        }
        TextView view = new TextView(this);
        view.setText(Tr.t(text));
        view.setTextSize((sp + 2) * Look.fontScale);
        view.setTextColor(color);
        view.setTypeface(bold
                ? android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD)
                : Look.face);
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setText(Tr.t(label));
        view.setAllCaps(false);
        view.setTextSize(16 * Look.fontScale);
        view.setTypeface(Look.face);
        view.setTextColor(Look.text);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        bg.setStroke(Math.max(1, dp(1)), Look.line);
        view.setBackground(bg);
        return view;
    }

    private Button requestButton(String label, android.view.View.OnClickListener click) {
        Button view = button(label);
        view.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        view.setLayoutParams(lp);
        return view;
    }

    private void askAlarms() {
        openFirst(
                new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())),
                new Intent().setClassName("com.android.settings",
                        "com.android.settings.Settings$AlarmsAndRemindersActivity"));
    }

    private void askWifi() {
        openFirst(
                new Intent().setClassName("com.android.settings",
                        "com.android.settings.Settings$ChangeWifiStateActivity"),
                new Intent(Settings.ACTION_WIFI_SETTINGS));
    }

    private void askPremium() {
        openFirst(
                new Intent().setClassName("com.android.settings",
                        "com.android.settings.Settings$PremiumSmsAccessActivity"),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private void askNfc() {
        openFirst(new Intent(Settings.ACTION_NFC_SETTINGS));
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

    private void askSnapshot() {
        Toast.makeText(this, Tr.t("Читаю через root… Это не скриншот."), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String out = runSu(snapshotScript());
            runOnUiThread(() -> {
                StringBuilder shown = new StringBuilder();
                if (out == null || out.trim().length() == 0) {
                    shown.append(Tr.t("Root не ответил. Разреши пакет и нажми ещё раз."));
                } else {
                    String[] lines = out.split("\n");
                    int count = 0;
                    for (int i = 0; i < lines.length && count < 80; i++) {
                        String row = lines[i].trim();
                        if (row.length() == 0) {
                            continue;
                        }
                        if (shown.length() > 0) {
                            shown.append('\n');
                        }
                        shown.append(row);
                        count++;
                    }
                }
                android.widget.ScrollView scroll = new android.widget.ScrollView(this);
                TextView body = line(shown.toString(), 13, false, 0xFFE8E8E8);
                body.setPadding(dp(16), dp(12), dp(16), dp(12));
                scroll.addView(body);
                new android.app.AlertDialog.Builder(this)
                        .setTitle(Tr.t("Снимок устройства"))
                        .setView(scroll)
                        .setNeutralButton(Tr.t("Скопировать"), (d, w) -> {
                            android.content.ClipboardManager clipboard =
                                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("snapshot", shown.toString()));
                                Toast.makeText(this, Tr.t("Снимок скопирован."), Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setPositiveButton(Tr.t("Закрыть"), null)
                        .show();
            });
        }).start();
    }

    private String snapshotScript() {
        return "set +e\n"
                + "echo \"id $(id)\"\n"
                + "echo \"uname $(uname -a)\"\n"
                + "echo \"selinux $(getenforce 2>/dev/null)\"\n"
                + "echo \"verified $(getprop ro.boot.verifiedbootstate)\"\n"
                + "echo \"flash $(getprop ro.boot.flash.locked)\"\n"
                + "echo \"vbmeta $(getprop ro.boot.vbmeta.device_state)\"\n"
                + "echo \"patch $(getprop ro.build.version.security_patch)\"\n"
                + "echo \"magisk $(magisk -v 2>/dev/null)\"\n"
                + "echo \"ksu $(ksud -V 2>/dev/null)\"\n"
                + "echo \"modules $(ls /data/adb/modules 2>/dev/null | tr '\\n' ' ')\"\n"
                + "if [ -d /data/adb/modules/zygisksu ] || [ -d /data/adb/modules/zygisk_lsposed ] || getprop persist.sys.zygisk 2>/dev/null | grep -q 1; then echo zygisk да; else echo zygisk нет; fi\n"
                + "echo \"native_bridge $(getprop ro.dalvik.vm.native.bridge)\"\n"
                + "wm size; wm density\n"
                + "dumpsys display | grep -m1 -i refresh\n"
                + "dumpsys battery | head -n 12\n"
                + "dumpsys deviceidle | head -n 8\n"
                + "ip -o link 2>/dev/null | head -n 12\n"
                + "echo \"sms $(cmd role get-role-holders android.app.role.SMS 2>/dev/null | tr '\\n' ' ')\"\n"
                + "echo \"dialer $(cmd role get-role-holders android.app.role.DIALER 2>/dev/null | tr '\\n' ' ')\"\n"
                + "dumpsys deviceidle whitelist 2>/dev/null | head -n 8\n"
                + "dumpsys nfc 2>/dev/null | head -n 6\n"
                + "uptime\n"
                + "head -n 6 /proc/meminfo\n"
                + "dumpsys thermalservice 2>/dev/null | head -n 8\n"
                + "echo SNAP_END\n";
    }

    private TextView lspLog;
    private android.content.BroadcastReceiver lspPong;
    private Runnable lspFinish;
    private final ArrayList<String> lspSeen = new ArrayList<String>();
    private final ArrayList<String> lspLines = new ArrayList<String>();

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        rememberFraction();
        if (keptFrac >= 0f) {
            out.putFloat("ui_frac", keptFrac);
        }
    }

    /** Доля прокрутки. Сырые пиксели на складном после поворота уезжают. */
    private static float keptFrac = -1f;
    private static float keptRight = -1f;
    private ScrollView pageScroll;
    private ScrollView sideScroll;

    private void bindScroll(View content) {
        pageScroll = findScroll(content);
        if (pageScroll == null) {
            return;
        }
        final float frac = keptFrac;
        if (frac < 0f) {
            return;
        }
        pageScroll.post(() -> pageScroll.post(() -> {
            View child = pageScroll.getChildAt(0);
            int range = child == null ? 0 : child.getHeight() - pageScroll.getHeight();
            if (range > 0) {
                pageScroll.scrollTo(0, Math.round(frac * range));
            }
        }));
    }

    private void rememberFraction() {
        if (pageScroll == null) {
            return;
        }
        View child = pageScroll.getChildAt(0);
        int range = child == null ? 0 : child.getHeight() - pageScroll.getHeight();
        if (range > 8) {
            keptFrac = pageScroll.getScrollY() / (float) range;
        }
        if (sideScroll != null) {
            View sideChild = sideScroll.getChildAt(0);
            int sideRange = sideChild == null ? 0 : sideChild.getHeight() - sideScroll.getHeight();
            if (sideRange > 8) {
                keptRight = sideScroll.getScrollY() / (float) sideRange;
            }
        }
    }

    private ScrollView findScroll(View view) {
        if (view instanceof ScrollView) {
            return (ScrollView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScroll(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Override
    protected void onDestroy() {
        if (probeLive == this) {
            probeLive = null;
        }
        stopLspWait();
        handler.removeCallbacks(castTick);
        inFront = false;
        ScreenCastService.setListener(null);
        LiveLab.detach();
        super.onDestroy();
    }

    private void addLsp(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Проверка LSPosed"));
        if (detailed) {
            root.addView(line(Tr.t("Первая строка смотрит, загружен ли модуль в самом тестовом приложении. Для этого в LSPosed нужно отметить и его, и com.android.systemui. Без второй галочки строка останется «не активен», даже если Интерфейс уже отмечен. Кнопка проверки шлёт один запрос и 1,5 секунды собирает ответы отмеченных процессов, без повтора одной пары пакет+pid. Перезапуск SystemUI через root нужен, чтобы новая галочка заработала без перезагрузки. SMS и пропущенный вызов к этой проверке не привязаны: они идут только через root."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Активен ли модуль в этом процессе и кто ответил на один запрос."), 14, false, 0xFFB5B5B5));
        }
        boolean alive = false;
        int api = -1;
        try {
            alive = LspStatus.isSelfHooked();
            api = LspStatus.getXposedApiVersion();
        } catch (Throwable ignored) {
            alive = false;
        }
        root.addView(line(alive
                ? Tr.t("Модуль LSPosed: активен (API ") + api + ")"
                : Tr.t("Модуль LSPosed: не активен"),
                16, true, alive ? GREEN : GRAY));
        lspLog = line(Tr.t("Ответ ещё не запрашивался."), 14, false, 0xFFB5B5B5);
        root.addView(lspLog);
        pair(root,
                requestButton(Tr.t("Проверить LSPosed"), v -> pingLsp()),
                requestButton(Tr.t("Перезапустить SystemUI"), v -> restartSystemUi()));
        root.addView(requestButton(Tr.t("Скопировать отчёт"), v -> copyLspReport()));
        mount(page, root);
    }

    private Button rootButton;
    private android.widget.ProgressBar rootProgress;
    private TextView rootStatus;
    private TextView rootDetail;
    private static String rootReport = "";
    private static String keptRootHeadline = "";
    private static String keptRootBody = "";
    private static int keptRootColor;
    private static boolean rootBusyFlag;
    private boolean rootBusy;
    private boolean a11yBusy;
    private TextView a11yLine;
    private TextView installLine;

    private void addRootDiag(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Диагностика root"));
        if (detailed) {
            root.addView(line(Tr.t("Сначала осмотр без su: пути бинарника, пакеты менеджеров и свойства загрузки. Потом один процесс su и один скрипт в stdin. Отдельные команды по одной не шлются. Если менеджер спросит разрешение, есть 12 секунд. «Запросить root» только будит su и показывает, какой менеджер ответил: Magisk рисует своё окно, KernelSU и APatch окно не поднимают. «Проверить root» пишет отчёт ниже. В отчёт входят провайдер, способ, демон, сессия, SELinux, CapEff, пространство имён, ядро, Zygisk, SuSFS и активные модули. Отказ, таймаут и stderr пишутся в карточку, короткий тост вместо отчёта не подменяет текст. «Скопировать отчёт» кладёт в буфер всё, что уже собрано."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("«Запросить root» будит su. «Проверить root» пишет отчёт."), 14, false, 0xFFB5B5B5));
        }
        rootStatus = line(Tr.t("Проверка ещё не запускалась."), 18, true, 0xFFFFFFFF);
        root.addView(rootStatus);
        rootProgress = new android.widget.ProgressBar(this);
        rootProgress.setIndeterminate(true);
        rootProgress.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        progressLp.topMargin = dp(8);
        root.addView(rootProgress, progressLp);
        rootButton = requestButton(Tr.t("Проверить root"), v -> runRootDiag());
        pair(root, requestButton(Tr.t("Запросить root"), v -> askRootKind()), rootButton);
        root.addView(requestButton(Tr.t("Скопировать отчёт"), v -> copyRootReport()));
        rootDetail = line(Tr.t("Нажми «Проверить root»."), 13, false, 0xFFB5B5B5);
        rootDetail.setTypeface(android.graphics.Typeface.MONOSPACE);
        rootDetail.setTextIsSelectable(true);
        root.addView(rootDetail);
        if (keptRootHeadline.length() > 0) {
            rootStatus.setText(keptRootHeadline);
            rootStatus.setTextColor(keptRootColor == 0 ? Look.text : keptRootColor);
            rootDetail.setText(keptRootBody.length() == 0 ? Tr.t("Нажми «Проверить root».") : keptRootBody);
        }
        if (rootBusyFlag) {
            rootButton.setEnabled(false);
            rootButton.setText(Tr.t("Проверяю…"));
            rootProgress.setVisibility(android.view.View.VISIBLE);
            rootStatus.setText(Tr.t("Идёт проверка. Если менеджер спросит разрешение, нажми «Разрешить». Жду до 12 с."));
            rootStatus.setTextColor(AMBER);
        }
        mount(page, root);
    }

    private void runRootDiag() {
        if (rootBusy || rootBusyFlag) {
            return;
        }
        rootBusy = true;
        rootBusyFlag = true;
        rootButton.setEnabled(false);
        rootButton.setText(Tr.t("Проверяю…"));
        rootProgress.setVisibility(android.view.View.VISIBLE);
        rootStatus.setText(Tr.t("Идёт проверка. Если менеджер спросит разрешение, нажми «Разрешить». Жду до 12 с."));
        rootStatus.setTextColor(AMBER);
        new Thread(() -> {
            RootDiag.Report report;
            try {
                report = RootDiag.check(this);
            } catch (Throwable t) {
                String text = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
                report = new RootDiag.Report(Tr.t("Root не получен • ошибка проверки"), text, RED);
            }
            final RootDiag.Report ready = report;
            ProbeActivity target = probeLive != null ? probeLive : ProbeActivity.this;
            target.runOnUiThread(() -> {
                ProbeActivity now = probeLive != null ? probeLive : target;
                now.applyRootReport(ready);
            });
        }).start();
    }

    private void applyRootReport(RootDiag.Report ready) {
        rootBusy = false;
        rootBusyFlag = false;
        keptRootHeadline = ready.headline == null ? "" : ready.headline;
        keptRootBody = ready.body == null ? "" : ready.body;
        keptRootColor = ready.color;
        rootReport = ready.full();
        if (rootButton != null) {
            rootButton.setEnabled(true);
            rootButton.setText(Tr.t("Проверить root"));
        }
        if (rootProgress != null) {
            rootProgress.setVisibility(android.view.View.GONE);
        }
        if (rootStatus != null) {
            rootStatus.setText(keptRootHeadline);
            rootStatus.setTextColor(ready.color);
        }
        if (rootDetail != null) {
            rootDetail.setText(keptRootBody);
        }
    }

    private void copyRootReport() {
        boolean empty = rootReport.length() == 0;
        String text = empty ? Tr.t("Отчёт ещё не собран.") : rootReport;
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            rootDetail.setText(rootDetail.getText() + Tr.t("\nБуфер обмена недоступен."));
            return;
        }
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("root", text));
        rootDetail.setText(empty ? text : text + Tr.t("\n\nСкопировано."));
    }

    private void copyLspReport() {
        StringBuilder text = new StringBuilder();
        boolean alive = false;
        int api = -1;
        try {
            alive = LspStatus.isSelfHooked();
            api = LspStatus.getXposedApiVersion();
        } catch (Throwable ignored) {
        }
        text.append(alive ? Tr.t("Модуль LSPosed: активен (API ") + api + ")" : Tr.t("Модуль LSPosed: не активен"));
        if (lspLog != null && lspLog.getText() != null) {
            text.append('\n').append(lspLog.getText());
        }
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("lsposed", text.toString()));
        }
        if (lspLog != null) {
            lspLog.setText(text + Tr.t("\n\nСкопировано."));
        }
    }

    private void pingLsp() {
        stopLspWait();
        lspSeen.clear();
        lspLines.clear();
        final String nonce = java.util.UUID.randomUUID().toString();
        final long started = SystemClock.elapsedRealtime();
        lspPong = new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(android.content.Context context, Intent intent) {
                if (intent == null || !nonce.equals(intent.getStringExtra("nonce"))) {
                    return;
                }
                String pkg = intent.getStringExtra("packageName");
                if (pkg == null || pkg.length() == 0) {
                    pkg = "?";
                }
                int pid = intent.getIntExtra("pid", -1);
                String key = pkg + "#" + pid;
                if (lspSeen.contains(key)) {
                    return;
                }
                lspSeen.add(key);
                int uid = intent.getIntExtra("uid", -1);
                long ms = SystemClock.elapsedRealtime() - started;
                lspLines.add(Tr.t("Мост живой: ") + pkg + " (PID " + pid + ", UID " + uid + ", " + ms + Tr.t(" мс)"));
            }
        };
        IntentFilter filter = new IntentFilter(LspStatus.ACTION_PONG);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(lspPong, filter, android.content.Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(lspPong, filter);
            }
        } catch (Throwable t) {
            lspPong = null;
            lspLog.setText(Tr.t("Приёмник ответа не встал: ") + t.getClass().getSimpleName());
            return;
        }
        lspLog.setText(Tr.t("Жду ответы 1,5 с."));
        Intent ping = new Intent(LspStatus.ACTION_PING);
        ping.putExtra("nonce", nonce);
        ping.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        sendBroadcast(ping);
        lspFinish = () -> {
            stopLspWait();
            if (lspLines.isEmpty()) {
                lspLog.setText(Tr.t("Ответ не получен. Убедитесь, что модуль включён в LSPosed, в области видимости отмечен com.android.systemui и SystemUI перезапущен"));
                lspLog.setTextColor(AMBER);
            } else {
                StringBuilder text = new StringBuilder();
                for (int i = 0; i < lspLines.size(); i++) {
                    if (i > 0) {
                        text.append('\n');
                    }
                    text.append(lspLines.get(i));
                }
                lspLog.setText(text.toString());
                lspLog.setTextColor(GREEN);
            }
        };
        handler.postDelayed(lspFinish, 1500L);
    }

    private void stopLspWait() {
        if (lspFinish != null) {
            handler.removeCallbacks(lspFinish);
            lspFinish = null;
        }
        if (lspPong != null) {
            try {
                unregisterReceiver(lspPong);
            } catch (Throwable ignored) {
            }
            lspPong = null;
        }
    }

    private void restartSystemUi() {
        Toast.makeText(this, Tr.t("SystemUI перезапускается через root. Шторка на секунду пропадёт."), Toast.LENGTH_LONG).show();
        new Thread(() -> {
            SuDump dump = runSuCmd("kill $(pidof com.android.systemui) || pkill -x com.android.systemui\necho EXIT:$?\n");
            final String note = dump.code == 0 || (dump.out != null && dump.out.contains("EXIT:0"))
                    ? Tr.t("Команда перезапуска SystemUI ушла.")
                    : Tr.t("Root не перезапустил SystemUI. Код ") + dump.code;
            runOnUiThread(() -> Toast.makeText(this, note, Toast.LENGTH_LONG).show());
        }).start();
    }

    private void addCalls(LinearLayout page, boolean detailed) {
        android.content.SharedPreferences prefs = getSharedPreferences("probe", MODE_PRIVATE);
        LinearLayout root = openSegment(Tr.t("Пропущенный вызов и SMS-сообщение"));
        if (detailed) {
            root.addView(line(Tr.t("Номер берётся из поля. Пустое поле возвращает запас: 00000 для звонка и 89990001122 для SMS. «Выбрать из контактов» открывает системный список и читает только тот номер, который указан. Отдельное право на всю книгу не запрашивается. «Пропущенный сразу» пишет в журнал Телефона сейчас, затем root просит значок у самого Телефона. «Пропущенный через 5 секунд» ждёт и просит не закрывать приложение. Ниже, между чертами, отдельно имитация. После второй черты уже SMS: входящий PDU отдаётся службе isms от root. Плюс и цифры — международный номер, одни цифры — национальный, буквы — имя до 11 символов. Текст длиннее 70 символов в одно SMS не влезает, уйдёт начало."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Пропущенный — в журнал. Имитация между чертами. Ниже SMS."), 14, false, 0xFFB5B5B5));
        }
        root.addView(line(Tr.t("Номер пропущенного"), 15, true, 0xFFFFFFFF));
        callNumber = field(prefOr(prefs, "call_number", "00000"), "00000");
        callNumber.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        root.addView(callNumber);
        root.addView(requestButton(Tr.t("Выбрать из контактов"), v -> pickContact(81)));
        pair(root,
                requestButton(Tr.t("Пропущенный сразу"), v -> writeMissed(0)),
                requestButton(Tr.t("Пропущенный через 5 секунд"), v -> writeMissed(5)));
        root.addView(divider());
        if (detailed) {
            root.addView(line(Tr.t("Имитация рисует входящий на весь экран: кружок с буквой, имя «Тестовый звонок», номер из поля выше и мелодия рингтона по умолчанию. Журнал Телефона и значок шторки остаются как были. Красный и зелёный кружки закрывают картинку. Линия при этом свободна."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Картинка входящего и мелодия. Журнал Телефона остаётся как был."), 14, false, 0xFFB5B5B5));
        }
        root.addView(requestButton(Tr.t("Имитация звонка"), v -> fakeRing()));
        root.addView(divider());
        root.addView(line(Tr.t("Номер SMS"), 15, true, 0xFFFFFFFF));
        smsNumber = field(prefOr(prefs, "sms_number", "89990001122"), "89990001122");
        root.addView(smsNumber);
        root.addView(requestButton(Tr.t("Выбрать из контактов"), v -> pickContact(82)));
        root.addView(line(Tr.t("Текст SMS"), 15, true, 0xFFFFFFFF));
        smsBody = field(prefOr(prefs, "sms_body", "Тестовое сообщение. Ответить нельзя."), "Тестовое сообщение. Ответить нельзя.");
        root.addView(smsBody);
        pair(root,
                requestButton(Tr.t("SMS сразу"), v -> writeSms(0)),
                requestButton(Tr.t("SMS через 5 секунд"), v -> writeSms(5)));
        mount(page, root);
    }

    private void writeMissed(int delaySec) {
        final String number = takenCall();
        if (delaySec > 0) {
            Toast.makeText(this, Tr.t("Пропущенный через ") + delaySec + Tr.t(" с, номер ") + number + Tr.t(". Не закрывай приложение."), Toast.LENGTH_LONG).show();
            handler.postDelayed(() -> deliverMissed(number), delaySec * 1000L);
            return;
        }
        deliverMissed(number);
    }

    private void deliverMissed(String number) {
        boolean local = false;
        try {
            android.content.ContentValues values = new android.content.ContentValues();
            values.put("number", number);
            values.put("type", 3);
            values.put("date", System.currentTimeMillis());
            values.put("new", 1);
            values.put("name", "Тестовый звонок");
            values.put("duration", 0);
            local = getContentResolver().insert(android.provider.CallLog.Calls.CONTENT_URI, values) != null;
        } catch (Throwable ignored) {
            local = false;
        }
        final boolean wrote = local;
        final long when = System.currentTimeMillis();
        final String quoted = shQuote(number);
        new Thread(() -> {
            String script = "set +e\n"
                    + "num=" + quoted + "\n"
                    + (wrote ? "echo CALL_LOCAL\n" : "out=$(content insert --uri content://call_log/calls --bind number:s:\"$num\" --bind type:i:3 --bind date:l:"
                    + when + " --bind new:i:1 --bind duration:i:0 --bind name:s:Тестовый_звонок 2>&1); echo \"CALL $out\"\n")
                    + "dialer=$(cmd role get-role-holders android.app.role.DIALER 2>/dev/null | tr -d '[:space:]')\n"
                    + "echo \"DIALER $dialer\"\n"
                    + "echo \"NUMBER $num\"\n"
                    + "send() {\n"
                    + "  am broadcast --user 0 -a android.telecom.action.SHOW_MISSED_CALLS_NOTIFICATION -p \"$1\" "
                    + "--ei android.telecom.extra.NOTIFICATION_COUNT 1 --es android.telecom.extra.NOTIFICATION_PHONE_NUMBER \"$num\" >/dev/null 2>&1\n"
                    + "  echo \"BCAST $1 $?\"\n"
                    + "}\n"
                    + "if [ -n \"$dialer\" ]; then send \"$dialer\"; fi\n"
                    + "for p in com.google.android.dialer com.android.dialer com.oplus.dialer com.android.contacts com.google.android.contacts com.android.incallui com.android.server.telecom; do\n"
                    + "  send \"$p\"\n"
                    + "done\n"
                    + "if [ -n \"$dialer\" ]; then su 1000 -c \"am broadcast --user 0 -a android.telecom.action.SHOW_MISSED_CALLS_NOTIFICATION -p $dialer --ei android.telecom.extra.NOTIFICATION_COUNT 1 --es android.telecom.extra.NOTIFICATION_PHONE_NUMBER \\\"$num\\\"\" >/dev/null 2>&1; echo BCAST_SYSTEM; fi\n"
                    + "echo CALL_BROADCAST\n";
            String out = runSu(script);
            String low = out == null ? "" : out.toLowerCase(java.util.Locale.ROOT);
            boolean inserted = wrote || low.contains("content://");
            boolean rejected = !inserted && (out == null || low.contains("exception") || low.contains("error") || low.contains("security"));
            runOnUiThread(() -> {
                if (rejected) {
                    Toast.makeText(this, Tr.t("Журнал звонков не принял запись ") + number + Tr.t(". Значок от этого приложения не ставился."), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, Tr.t("Строка ") + number + Tr.t(" в журнале Телефона. Запрос значка ушёл самому Телефону."), Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void writeSms(int delaySec) {
        final String sender = takenSmsSender();
        final String text = takenSmsBody();
        final SmsPdu pdu;
        try {
            pdu = SmsPdu.deliver(sender, text);
        } catch (Throwable t) {
            showSmsLog(Tr.t("Номер не подошёл, отправка отменена.\n") + (t.getMessage() == null ? Tr.t("пустой номер") : t.getMessage()));
            return;
        }
        String parsed = checkPdu(pdu);
        if (parsed != null) {
            showSmsLog(Tr.t("PDU не распарсился, отправка отменена.\n") + parsed + Tr.t("\nномер ") + pdu.sender + "\nhex " + pdu.hex());
            return;
        }
        if (!sender.equals(pdu.sender)) {
            smsNumber.setText(pdu.sender);
            getSharedPreferences("probe", MODE_PRIVATE).edit().putString("sms_number", pdu.sender).apply();
        }
        if (text.length() > pdu.body.length()) {
            Toast.makeText(this, Tr.t("Текст длиннее 70 символов. В одно SMS уйдёт начало."), Toast.LENGTH_LONG).show();
        }
        if (delaySec > 0) {
            Toast.makeText(this, Tr.t("SMS через ") + delaySec + Tr.t(" с, номер ") + pdu.sender + Tr.t(". Можно свернуть."), Toast.LENGTH_LONG).show();
            handler.postDelayed(() -> injectSms(pdu), delaySec * 1000L);
            return;
        }
        injectSms(pdu);
    }

    private void injectSms(SmsPdu pdu) {
        final int subId = smsSubId();
        Toast.makeText(this, Tr.t("SMS собирается, ") + pdu.kind + ", subId " + subId, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String apk = getApplicationInfo().sourceDir;
            String command = "CLASSPATH=" + shQuote(apk) + " app_process /system/bin "
                    + "ru.nickstokes215.testpermissions.SmsRootInjector " + subId + " " + pdu.hex()
                    + "\ncode=$?\necho EXIT:$code\nexit $code\n";
            SuDump dump = runSuCmd(command);
            StringBuilder report = new StringBuilder();
            report.append(Tr.t("Отправитель ")).append(pdu.sender).append(" (").append(pdu.kind).append(")\n");
            report.append(Tr.t("Текст ")).append(pdu.body).append('\n');
            report.append("subId ").append(subId).append('\n');
            report.append(Tr.t("Самопроверка PDU прошла, ")).append(pdu.bytes.length).append(Tr.t(" байт.\n"));
            report.append("stdout:\n").append(empty(dump.out));
            report.append("\nstderr:\n").append(empty(dump.err));
            report.append(Tr.t("\nкод возврата ")).append(dump.code).append('\n');
            final String shown = report.toString();
            runOnUiThread(() -> showSmsLog(shown));
        }).start();
    }

    /** null — PDU живой. Иначе текст ошибки. */
    private String checkPdu(SmsPdu pdu) {
        try {
            android.telephony.SmsMessage message = android.telephony.SmsMessage.createFromPdu(pdu.bytes, "3gpp");
            if (message == null) {
                return Tr.t("номер или PDU не разобрались");
            }
            String body = message.getMessageBody();
            if (body == null || !body.equals(pdu.body)) {
                return Tr.t("текст после разбора: ") + body;
            }
            String from = message.getOriginatingAddress();
            if (from == null) {
                from = message.getDisplayOriginatingAddress();
            }
            if (from == null || from.length() == 0) {
                return Tr.t("номер после разбора пустой");
            }
            if (!sameSender(pdu, from)) {
                return Tr.t("номер после разбора: ") + from;
            }
            return null;
        } catch (Throwable t) {
            return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
        }
    }

    private static boolean sameSender(SmsPdu pdu, String from) {
        if (pdu.alphanumeric) {
            return pdu.sender.equals(from);
        }
        String want = pdu.sender.startsWith("+") ? pdu.sender.substring(1) : pdu.sender;
        String got = from.startsWith("+") ? from.substring(1) : from;
        return want.equals(got);
    }

    private static String prefOr(android.content.SharedPreferences prefs, String key, String fallback) {
        String value = prefs.getString(key, fallback);
        if (value == null || value.trim().length() == 0) {
            return fallback;
        }
        return value;
    }

    private void remember(String key, String value) {
        getSharedPreferences("probe", MODE_PRIVATE).edit().putString(key, value).apply();
    }

    private String takenCall() {
        String raw = callNumber.getText() == null ? "" : callNumber.getText().toString();
        String clean = digitsPlus(raw);
        if (clean.length() == 0) {
            clean = "00000";
        }
        callNumber.setText(clean);
        remember("call_number", clean);
        return clean;
    }

    private String takenSmsSender() {
        String raw = smsNumber.getText() == null ? "" : smsNumber.getText().toString();
        String clean = stripDecor(raw);
        if (clean.length() == 0) {
            clean = "89990001122";
        }
        smsNumber.setText(clean);
        remember("sms_number", clean);
        return clean;
    }

    private String takenSmsBody() {
        String raw = smsBody.getText() == null ? "" : smsBody.getText().toString().trim();
        if (raw.length() == 0) {
            raw = "Тестовое сообщение. Ответить нельзя.";
        }
        smsBody.setText(raw);
        remember("sms_body", raw);
        return raw;
    }

    private String shownCall() {
        if (callNumber == null || callNumber.getText() == null) {
            return "00000";
        }
        String clean = digitsPlus(callNumber.getText().toString());
        return clean.length() == 0 ? "00000" : clean;
    }

    /** Пробелы, скобки и дефисы убираются. Буквы остаются: это имя отправителя SMS. */
    private static String stripDecor(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == ' ' || ch == '\u00a0' || ch == '(' || ch == ')' || ch == '-' || ch == '\u2014' || ch == '\u2013') {
                continue;
            }
            out.append(ch);
        }
        return out.toString().trim();
    }

    /** Для звонка остаются цифры и плюс только в начале. */
    private static String digitsPlus(String raw) {
        String text = stripDecor(raw);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '+' && out.length() == 0) {
                out.append(ch);
                continue;
            }
            if (ch >= '0' && ch <= '9') {
                out.append(ch);
            }
        }
        return out.toString();
    }

    private static String shQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private void pickContact(int request) {
        try {
            Intent intent = new Intent(Intent.ACTION_PICK,
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
            startActivityForResult(intent, request);
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Список контактов не открылся"), Toast.LENGTH_SHORT).show();
        }
    }

    private void takeContact(int requestCode, int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        String number = null;
        android.database.Cursor cursor = null;
        try {
            cursor = getContentResolver().query(data.getData(),
                    new String[] {android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                number = cursor.getString(0);
            }
        } catch (Throwable ignored) {
            number = null;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        if (number == null || number.trim().length() == 0) {
            Toast.makeText(this, Tr.t("Номер из контакта не прочитался"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (requestCode == 81) {
            callNumber.setText(number);
            remember("call_number", number);
        } else {
            smsNumber.setText(number);
            remember("sms_number", number);
        }
    }

    private int smsSubId() {
        try {
            int id = android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId();
            if (id >= 0) {
                return id;
            }
        } catch (Throwable ignored) {
        }
        try {
            android.telephony.SubscriptionManager manager = android.telephony.SubscriptionManager.from(this);
            java.util.List<android.telephony.SubscriptionInfo> list = manager.getActiveSubscriptionInfoList();
            if (list != null && !list.isEmpty()) {
                return list.get(0).getSubscriptionId();
            }
        } catch (Throwable ignored) {
        }
        return 1;
    }

    private void showSmsLog(String text) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        TextView body = line(text == null ? "" : text, 13, false, 0xFFE8E8E8);
        body.setPadding(dp(16), dp(12), dp(16), dp(12));
        scroll.addView(body);
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Входящее SMS"))
                .setView(scroll)
                .setPositiveButton(Tr.t("Закрыть"), null)
                .show();
    }

    private static String empty(String value) {
        if (value == null || value.trim().length() == 0) {
            return Tr.t("(пусто)");
        }
        return value;
    }

    private static final class SuDump {
        String out = "";
        String err = "";
        int code = -1;
    }

    /** stdout и stderr по отдельности. Ненулевой код не прячет текст. */
    private SuDump runSuCmd(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        StringBuilder misses = new StringBuilder();
        for (int i = 0; i < bins.length; i++) {
            SuDump dump = execSu(bins[i], script);
            if (heard(dump)) {
                return dump;
            }
            SuDump stdin = execSuStdin(bins[i], script);
            if (heard(stdin)) {
                return stdin;
            }
            misses.append(bins[i]).append(Tr.t(" не запустился\n"));
        }
        SuDump fail = new SuDump();
        fail.out = misses.toString();
        fail.err = "root не ответил";
        fail.code = -1;
        return fail;
    }

    private SuDump execSu(String bin, String script) {
        try {
            java.lang.Process process = new ProcessBuilder(bin, "-c", script).redirectErrorStream(false).start();
            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            Thread outThread = pump(process.getInputStream(), out);
            Thread errThread = pump(process.getErrorStream(), err);
            boolean finished = process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
            outThread.join(1000);
            errThread.join(1000);
            if (!finished) {
                process.destroyForcibly();
                return null;
            }
            SuDump dump = new SuDump();
            dump.out = out.toString();
            dump.err = err.toString();
            dump.code = process.exitValue();
            return dump;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean heard(SuDump dump) {
        if (dump == null) {
            return false;
        }
        String all = dump.out + dump.err;
        return all.contains("EXIT:") || all.contains("STEP") || all.contains("INJECT") || all.contains("ERR");
    }

    private SuDump execSuStdin(String bin, String script) {
        try {
            java.lang.Process process = new ProcessBuilder(bin).redirectErrorStream(false).start();
            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            Thread outThread = pump(process.getInputStream(), out);
            Thread errThread = pump(process.getErrorStream(), err);
            java.io.OutputStream raw = process.getOutputStream();
            raw.write(script.getBytes(StandardCharsets.UTF_8));
            raw.flush();
            raw.close();
            boolean finished = process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
            outThread.join(1000);
            errThread.join(1000);
            if (!finished) {
                process.destroyForcibly();
                return null;
            }
            SuDump dump = new SuDump();
            dump.out = out.toString();
            dump.err = err.toString();
            dump.code = process.exitValue();
            return dump;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Thread pump(java.io.InputStream in, StringBuilder buf) {
        Thread thread = new Thread(() -> {
            try {
                byte[] raw = new byte[1024];
                int n;
                while ((n = in.read(raw)) >= 0) {
                    buf.append(new String(raw, 0, n, StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        });
        thread.start();
        return thread;
    }

    private void addRare(LinearLayout root, boolean detailed) {
        root.addView(head(Tr.t("Редкие и специальный доступ")));
        root.addView(requestButton(Tr.t("Здоровье и спорт"), v -> askHealth()));
        if (detailed) {
            root.addView(line(Tr.t("Чужое право система показывает в диалоге, только если на телефоне стоит приложение-владелец. Иначе тост честно скажет, что владельца нет, и в списке проверок будет «владелец не установлен», а не «нет проверки». Специальный доступ открывает системный экран, не диалог «разрешить». Зелёное в списке — система уже записала это право. Красное — отказ. Серое «подпись» обычному пакету не хранится."), 14, false, 0xFFB5B5B5));
        }
        root.addView(requestButton("Termux: RUN_COMMAND", v -> askOwned("com.termux.permission.RUN_COMMAND", "Termux")));
        root.addView(requestButton("Terminal Emulator: RUN_SCRIPT", v -> askOwned("jackpal.androidterm.permission.RUN_SCRIPT", "Terminal Emulator")));
        root.addView(requestButton("Terminal Emulator: APPEND_TO_PATH", v -> askOwned("jackpal.androidterm.permission.APPEND_TO_PATH", "Terminal Emulator")));
        root.addView(requestButton("Terminal Emulator: PREPEND_TO_PATH", v -> askOwned("jackpal.androidterm.permission.PREPEND_TO_PATH", "Terminal Emulator")));
        root.addView(requestButton("TermOne Plus: RUN_SCRIPT", v -> askOwned("com.termoneplus.permission.RUN_SCRIPT", "TermOne Plus")));
        root.addView(requestButton("NetHunter: RUN_SCRIPT", v -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT", "NetHunter")));
        root.addView(requestButton("NetHunter: RUN_SCRIPT_SU", v -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT_SU", "NetHunter")));
        root.addView(requestButton("NetHunter: RUN_SCRIPT_NH", v -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT_NH", "NetHunter")));
        root.addView(requestButton("NetHunter: RUN_SCRIPT_NH_LOGIN", v -> askOwned("com.offsec.nhterm.permission.RUN_SCRIPT_NH_LOGIN", "NetHunter")));
        root.addView(requestButton("Shizuku: API_V23", v -> askOwned("moe.shizuku.manager.permission.API_V23", "Shizuku")));
        root.addView(requestButton("Tasker: RUN_TASKS", v -> askOwned("net.dinglisch.android.tasker.PERMISSION_RUN_TASKS", "Tasker")));
        root.addView(requestButton(Tr.t("Голосовая почта ADD_VOICEMAIL"), v -> askOwned("com.android.voicemail.permission.ADD_VOICEMAIL", "приложение голосовой почты")));
        root.addView(requestButton(Tr.t("Спецдоступ: все файлы"), v -> openSpecial(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, true)));
        root.addView(requestButton(Tr.t("Спецдоступ: поверх окон"), v -> openSpecial(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true)));
        root.addView(requestButton(Tr.t("Спецдоступ: изменение настроек"), v -> openSpecial(Settings.ACTION_MANAGE_WRITE_SETTINGS, true)));
        root.addView(requestButton(Tr.t("Спецдоступ: установка пакетов"), v -> openSpecial(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, true)));
        root.addView(requestButton(Tr.t("Спецдоступ: статистика использования"), v -> openSpecial(Settings.ACTION_USAGE_ACCESS_SETTINGS, false)));
        root.addView(requestButton(Tr.t("Спецдоступ: доступ к уведомлениям"), v -> openSpecial(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, false)));
        root.addView(requestButton(Tr.t("Спецдоступ: не беспокоить"), v -> openSpecial(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, false)));
        root.addView(requestButton(Tr.t("Спецдоступ: точные будильники"), v -> openSpecial(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, true)));
        root.addView(requestButton(Tr.t("Спецдоступ: управление медиа"), v -> openSpecial("android.settings.REQUEST_MANAGE_MEDIA", true)));
        root.addView(requestButton(Tr.t("Спецдоступ: полноэкранные уведомления"), v -> openSpecial("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", true)));
        root.addView(requestButton(Tr.t("Спецдоступ: включение экрана"), v -> openSpecial("android.settings.TURN_SCREEN_ON_SETTINGS", true)));
    }

    private void askOwned(String perm, String owner) {
        boolean known = false;
        try {
            getPackageManager().getPermissionInfo(perm, 0);
            known = true;
        } catch (Throwable ignored) {
            known = false;
        }
        if (!known) {
            Toast.makeText(this, Tr.t("Владелец «") + owner + Tr.t("» не установлен. Диалог не появится: система показывает такое право только если приложение-владелец есть. В манифесте строка уже записана."), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            requestPermissions(new String[] {perm}, 77);
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Запрос не открылся."), Toast.LENGTH_LONG).show();
        }
    }

    private void openSpecial(String action, boolean withPackage) {
        try {
            Intent intent = new Intent(action);
            if (withPackage) {
                intent.setData(Uri.parse("package:" + getPackageName()));
            }
            startActivity(intent);
        } catch (Throwable first) {
            try {
                startActivity(new Intent(action));
            } catch (Throwable second) {
                Toast.makeText(this, Tr.t("Этого экрана на прошивке нет. Право в манифесте есть, ставит его модуль, не этот диалог."), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void askHealth() {
        if (checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[] {android.Manifest.permission.ACTIVITY_RECOGNITION}, 78);
                return;
            } catch (Throwable ignored) {
            }
        }
        openHealthConnect(false);
    }

    /** Шаги, пульс и тренировки отдаёт Health Connect, обычный requestPermissions их не записывает. */
    private void openHealthConnect(boolean fromChain) {
        String[] names = {
                "android.permission.health.READ_STEPS",
                "android.permission.health.READ_HEART_RATE",
                "android.permission.health.READ_EXERCISE"
        };
        java.util.ArrayList<String> perms = new java.util.ArrayList<String>();
        for (int i = 0; i < names.length; i++) {
            if (checkSelfPermission(names[i]) != PackageManager.PERMISSION_GRANTED) {
                perms.add(names[i]);
            }
        }
        if (perms.isEmpty()) {
            Toast.makeText(this, Tr.t("Шаги, пульс и тренировки уже выданы."), Toast.LENGTH_SHORT).show();
            if (fromChain) {
                handler.post(this::askStep);
            }
            return;
        }
        Toast.makeText(this, Tr.t("Пробую выдать шаги, пульс и тренировки через root, без экрана «Требуется обновление»."), Toast.LENGTH_SHORT).show();
        final boolean chain = fromChain;
        new Thread(() -> {
            StringBuilder script = new StringBuilder("set +e\n");
            for (int i = 0; i < perms.size(); i++) {
                script.append("pm grant ").append(getPackageName()).append(' ').append(perms.get(i)).append('\n');
            }
            script.append("echo HEALTH_DONE\n");
            String out = runSu(script.toString(), 20);
            boolean ok = out != null && out.contains("HEALTH_DONE");
            int left = 0;
            for (int i = 0; i < perms.size(); i++) {
                if (checkSelfPermission(perms.get(i)) != PackageManager.PERMISSION_GRANTED) {
                    left++;
                }
            }
            final int missing = left;
            runOnUiThread(() -> {
                if (missing == 0) {
                    Toast.makeText(this, Tr.t("Здоровье выдано через root. Экран обновления не открывался."), Toast.LENGTH_LONG).show();
                    if (chain) {
                        handler.post(this::askStep);
                    }
                    return;
                }
                Toast.makeText(this, Tr.t("Root не записал ")
                        + missing
                        + Tr.t(" права. Экран «Требуется обновление» — это само «Здоровье и спорт», оно не пускает сторонний пакет, пока идёт его бета. Открывать его снова не буду."), Toast.LENGTH_LONG).show();
                if (chain) {
                    handler.post(this::askStep);
                }
            });
        }, "health-root").start();
    }

    private static boolean inFront;
    private TextView castStatus;
    private TextView castLog;
    private final StringBuilder castErrors = new StringBuilder();
    private int castWait;
    private final Runnable castTick = new Runnable() {
        @Override
        public void run() {
            if (castWait <= 0) {
                if (castStatus != null && !ScreenCastService.running()) {
                    castStatus.setText(Tr.t("Не активна"));
                }
                CastIncoming.show(ProbeActivity.this);
                return;
            }
            if (castStatus != null) {
                castStatus.setText(Tr.t("Ожидание внешнего запроса: ") + castWait + Tr.t(" сек…"));
            }
            castWait--;
            handler.postDelayed(this, 1000L);
        }
    };
    private final ScreenCastService.Listener castListener = new ScreenCastService.Listener() {
        @Override
        public void onCastStatus(String status) {
            runOnUiThread(() -> {
                if (castStatus != null && castWait <= 0) {
                    castStatus.setText(status);
                }
            });
        }

        @Override
        public void onCastError(String text, boolean critical) {
            runOnUiThread(() -> showCastError(text, critical));
        }
    };

    static boolean isInFront() {
        return inFront;
    }

    private void addCast(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Трансляция экрана"));
        if (detailed) {
            root.addView(line(Tr.t("«Запросить трансляцию сейчас» каждый раз открывает новый системный диалог. Старое согласие не хранится и повторно не используется. «Имитировать внешний запрос» ждёт 5 секунд: за это время можно уйти на рабочий стол. Потом придёт уведомление «Принять». Если приложение на экране или выдано право поверх окон, диалог откроется сам. Без этого права Android не даёт окну всплыть из фона: это ограничение системы, не поломка. Индикатор в шторке появляется, когда служба уже считает кадры. Ошибки остаются в тексте ниже, его можно скопировать. Из консоли: adb shell am broadcast -a ru.nickstokes215.testpermissions.SIMULATE_REMOTE_CAST. Остановка гасит службу и счётчик."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Новый диалог каждый раз. Внешний запрос ждёт 5 секунд. Остановка гасит службу."), 14, false, 0xFFB5B5B5));
        }
        castStatus = line(ScreenCastService.running()
                ? Tr.t("Трансляция активна • кадров: ") + ScreenCastService.frames()
                : Tr.t("Не активна"), 16, true, 0xFFFFFFFF);
        root.addView(castStatus);
        castLog = line(Tr.t("Ошибок пока нет."), 13, false, 0xFFB5B5B5);
        castLog.setTextIsSelectable(true);
        root.addView(castLog);
        pair(root,
                requestButton(Tr.t("Запросить сейчас"), v -> beginCastConsent()),
                requestButton(Tr.t("Внешний через 5 с"), v -> simulateIncoming()));
        pair(root,
                requestButton(Tr.t("Остановить"), v -> stopCast()),
                requestButton(Tr.t("Скопировать лог"), v -> copyCastLog()));
        mount(page, root);
    }

    private View divider() {
        View rule = new View(this);
        rule.setBackgroundColor(0xFF3A3A3A);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(18);
        rule.setLayoutParams(lp);
        return rule;
    }

    private void beginCastConsent() {
        try {
            android.media.projection.MediaProjectionManager manager =
                    (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (manager == null) {
                throw new IllegalStateException(Tr.t("службы трансляции нет"));
            }
            startActivityForResult(manager.createScreenCaptureIntent(), 93);
        } catch (Throwable t) {
            showCastError(ScreenCastService.describe(t), true);
        }
    }

    private void deliverCastConsent(int resultCode, Intent data) {
        try {
            if (resultCode == RESULT_OK && data != null) {
                Intent service = new Intent(this, ScreenCastService.class);
                service.putExtra("code", resultCode);
                service.putExtra("data", data);
                androidx.core.content.ContextCompat.startForegroundService(this, service);
                if (castStatus != null) {
                    castStatus.setText(Tr.t("Трансляция активна • кадров: 0"));
                }
            } else {
                showCastError("Системный диалог трансляции закрыт без согласия.", false);
                if (castStatus != null && !ScreenCastService.running()) {
                    castStatus.setText(Tr.t("Не активна"));
                }
            }
        } catch (Throwable t) {
            showCastError(ScreenCastService.describe(t), true);
        }
    }

    private void simulateIncoming() {
        handler.removeCallbacks(castTick);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 94);
            showCastError("Уведомления не разрешены. Карточка входящего запроса в шторке может не появиться.", false);
        }
        castWait = 5;
        handler.post(castTick);
    }

    private void stopCast() {
        handler.removeCallbacks(castTick);
        castWait = 0;
        try {
            if (ScreenCastService.running()) {
                startService(ScreenCastService.stopIntent(this));
            }
        } catch (Throwable t) {
            showCastError(ScreenCastService.describe(t), true);
            return;
        }
        if (castStatus != null) {
            castStatus.setText(Tr.t("Не активна"));
        }
    }

    private void showCastError(String text, boolean critical) {
        if (text == null || text.length() == 0) {
            return;
        }
        String shown = Tr.t(text);
        android.util.Log.e("ScreenCast", text);
        if (castErrors.length() > 0) {
            castErrors.append('\n');
        }
        castErrors.append(shown);
        if (castLog != null) {
            castLog.setText(castErrors.toString());
        }
        if (critical && !isFinishing()) {
            handler.post(() -> {
                if (isFinishing()) {
                    return;
                }
                new android.app.AlertDialog.Builder(this)
                        .setTitle(Tr.t("Ошибка трансляции"))
                        .setMessage(shown)
                        .setPositiveButton(Tr.t("Закрыть"), null)
                        .show();
            });
        }
    }

    private void copyCastLog() {
        String text = castErrors.length() == 0 ? Tr.t("Ошибок пока нет.") : castErrors.toString();
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            showCastError("Буфер обмена недоступен.", false);
            return;
        }
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("трансляция", text));
        if (castLog != null) {
            castLog.setText(text + Tr.t("\nСкопировано."));
        }
    }

    private android.media.Ringtone fakeTone;

    private void fakeRing() {
        Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        box.setBackgroundColor(0xFF202124);
        box.setPadding(dp(24), dp(72), dp(24), dp(36));
        TextView avatar = line("T", 40, true, 0xFFFFFFFF);
        avatar.setGravity(android.view.Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xFF1A73E8);
        avatar.setBackground(circle);
        int size = dp(104);
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(size, size);
        avatarLp.bottomMargin = dp(28);
        box.addView(avatar, avatarLp);
        TextView kind = line(Tr.t("Входящий вызов"), 16, false, 0xFFBDC1C6);
        kind.setGravity(android.view.Gravity.CENTER);
        box.addView(kind);
        TextView who = line(Tr.t("Тестовый звонок"), 32, true, 0xFFFFFFFF);
        who.setGravity(android.view.Gravity.CENTER);
        who.setPadding(0, dp(8), 0, 0);
        box.addView(who);
        TextView num = line(shownCall(), 18, false, 0xFFBDC1C6);
        num.setGravity(android.view.Gravity.CENTER);
        num.setPadding(0, dp(6), 0, 0);
        box.addView(num);
        TextView fake = line(Tr.t("Это не настоящий вызов. Кружок только закрывает картинку."), 13, false, 0xFF9AA0A6);
        fake.setGravity(android.view.Gravity.CENTER);
        fake.setPadding(0, dp(18), 0, 0);
        box.addView(fake);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(48);
        actions.setLayoutParams(actionsLp);
        actions.addView(roundAction(0xFFEA4335, dialog));
        actions.addView(roundAction(0xFF34A853, dialog));
        box.addView(actions);
        dialog.setContentView(box);
        dialog.setOnDismissListener(d -> stopRing());
        try {
            fakeTone = android.media.RingtoneManager.getRingtone(this,
                    android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE));
            if (fakeTone != null) {
                fakeTone.play();
            }
        } catch (Throwable ignored) {
        }
        dialog.show();
    }

    private View roundAction(int color, Dialog dialog) {
        View dot = new View(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        dot.setBackground(bg);
        int size = dp(72);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.leftMargin = dp(28);
        lp.rightMargin = dp(28);
        dot.setLayoutParams(lp);
        dot.setOnClickListener(v -> {
            Toast.makeText(this, Tr.t("Имитация закрыта. Вызова не было."), Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
        return dot;
    }

    private void stopRing() {
        try {
            if (fakeTone != null && fakeTone.isPlaying()) {
                fakeTone.stop();
            }
        } catch (Throwable ignored) {
        }
        fakeTone = null;
    }

    private void addA11yHold(LinearLayout root, boolean detailed) {
        root.addView(divider());
        TextView title = line(Tr.t("Специальные возможности"), 16, true, 0xFFFFFFFF);
        title.setGravity(android.view.Gravity.CENTER);
        root.addView(title);
        if (detailed) {
            root.addView(line("Служба живёт строкой в enabled_accessibility_services. Обновление пакета эту строку снимает, OxygenOS иногда снимает её ещё и после перезагрузки. «Включить и держать» через root дописывает только эту службу, чужие строки оставляет, ставит accessibility_enabled 1, выдаёт WRITE_SECURE_SETTINGS и, если ключ есть, appops ACCESS_RESTRICTED_SETTINGS allow. «Держать» повторяет запись при загрузке и при следующем открытии, если служба снова выключена. «Больше не держать» снимает только флаг повтора.", 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Обновление пакета гасит службу. Это правило Android. Вернуть можно через root."), 14, false, 0xFFB5B5B5));
        }
        a11yLine = line(a11yStatusText(), 15, true, 0xFFFFFFFF);
        root.addView(a11yLine);
        pair(root,
                requestButton(Tr.t("Включить и держать"), v -> {
                    A11yKeep.setWanted(this, true);
                    restoreA11y(true);
                }),
                requestButton(Tr.t("Больше не держать"), v -> {
                    A11yKeep.setWanted(this, false);
                    if (a11yLine != null) {
                        a11yLine.setText(a11yStatusText());
                    }
                    Toast.makeText(this, Tr.t("Держать выключено. Службу это не гасит."), Toast.LENGTH_SHORT).show();
                }));
    }

    private String a11yStatusText() {
        return (isAccessibilityRunning() ? Tr.t("Служба включена. ") : Tr.t("Служба выключена. "))
                + (A11yKeep.wanted(this) ? Tr.t("Держать: да.") : Tr.t("Держать: нет."));
    }

    private void restoreA11y(boolean toast) {
        if (a11yBusy) {
            return;
        }
        a11yBusy = true;
        if (toast) {
            Toast.makeText(this, Tr.t("Пишу службу через root. Если менеджер спросит — разреши."), Toast.LENGTH_LONG).show();
        }
        new Thread(() -> {
            String out = A11yKeep.run(this);
            runOnUiThread(() -> {
                a11yBusy = false;
                if (a11yLine != null) {
                    a11yLine.setText(a11yStatusText());
                }
                show();
                if (!toast) {
                    return;
                }
                if (out == null || out.length() == 0) {
                    Toast.makeText(this, Tr.t("Root не ответил. Служба не записана."), Toast.LENGTH_LONG).show();
                } else if (isAccessibilityRunning() || out.contains("A11Y_DONE")) {
                    Toast.makeText(this, Tr.t("Служба дописана. Чужие строки не стирались."), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, Tr.t("Ответ root есть, но служба не читается включённой."), Toast.LENGTH_LONG).show();
                }
            });
        }, "a11y-restore").start();
    }

    private void addSnapshotCard(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Снимок устройства"));
        if (detailed) {
            root.addView(line(Tr.t("Кнопка один раз просит root и открывает окно: uid, SELinux, Magisk или KernelSU, модули, размер и плотность экрана, батарея, простой, роли Телефона и SMS, кусок памяти и температуры. Пустое окно значит, что root не ответил."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Окно состояния через root: uid, батарея, роли, память."), 14, false, 0xFFB5B5B5));
        }
        root.addView(requestButton(Tr.t("Снимок устройства"), v -> askSnapshot()));
        mount(page, root);
    }

    private void refreshInstallLine() {
        if (installLine == null) {
            return;
        }
        String name;
        try {
            name = getPackageManager().getInstallerPackageName(getPackageName());
        } catch (Throwable t) {
            name = null;
        }
        if (name == null || name.length() == 0) {
            installLine.setText(Tr.t("Сейчас установщик не записан."));
        } else if ("com.android.vending".equals(name)) {
            installLine.setText(Tr.t("Сейчас установщик: com.android.vending (Маркет)."));
        } else {
            installLine.setText(Tr.t("Сейчас установщик: ") + name + ".");
        }
    }

    private void addCanary(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Стресс-тест"));
        String about = detailed
                ? Tr.t("Это не флаг в XML. Цикл ставит точный будильник, запоминает pid, через выбранные минуты читает спецвозможности и буфер и поднимает FullScreenIntent. Если OxygenOS заморозила или убила процесс, pid будет другим: будильник поднял новый. Опоздание в секундах видно в отчёте и в шторке. Погаси экран и не открывай стенд, пока не придёт уведомление.")
                : Tr.t("Точный будильник, спецвозможности, буфер и полный экран после 15–60 минут сна. Потом уведомление.");
        root.addView(line(about, 14, false, 0xFFB5B5B5));
        String last = getSharedPreferences("probe", MODE_PRIVATE).getString("canary_report", "");
        if (last != null && last.length() > 0) {
            TextView report = line(last, 13, false, 0xFFFFFFFF);
            report.setTypeface(android.graphics.Typeface.MONOSPACE);
            report.setTextIsSelectable(true);
            root.addView(report);
        }
        triple(root,
                requestButton(Tr.t("15 минут"), v -> armCanary(15)),
                requestButton(Tr.t("30 минут"), v -> armCanary(30)),
                requestButton(Tr.t("60 минут"), v -> armCanary(60)));
        mount(page, root);
    }

    private void armCanary(int minutes) {
        CanaryReceiver.arm(this, minutes);
        Toast.makeText(this, Tr.t("Стресс-тест на ") + minutes + Tr.t(" мин. Погаси экран и не открывай стенд."), Toast.LENGTH_LONG).show();
    }

    private void addInstall(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Установка"));
        String about = detailed
                ? Tr.t("Переустановка этого же пакета от имени магазина. В Google ничего не отправляется, в каталоге Маркета приложения нет: меняется только запись установщика, которую Android и другие программы читают как «кто поставил». Команда, которую стенд выполняет от root, такая:\n")
                + "pm install -r -i com.android.vending --user 0 /data/local/tmp/TestPermissions.apk\n"
                + "pm set-installer ru.nickstokes215.testpermissions com.android.vending\n"
                + Tr.t("Сначала текущий APK копируется из своего каталога в /data/local/tmp/TestPermissions.apk. Флаг -r заменяет пакет на месте: данные, настройки стенда и уже выданные разрешения остаются. Флаг -i записывает установщиком com.android.vending — это пакет Play Маркет. Именно его Android считает магазином, когда решает, показывать ли «ограниченные настройки». Магазин OxygenOS (com.heytap.market) этим флагом не является, поэтому он здесь не подставляется. Вторая строка, pm set-installer, повторяет ту же запись, если -i на прошивке проигнорирован. Вручную то же самое:\n")
                + "su -c 'pm install -r -i com.android.vending --user 0 /data/local/tmp/TestPermissions.apk'\n"
                + Tr.t("Подпись должна совпасть, иначе установка отвергнется и пакет не пропадёт. Экран закроется: система убивает процесс заменяемого приложения, это не ошибка. VPN эта команда не вызывает и туннель сама не рвёт. Специальные возможности после любой замены пакета Android выключает всегда. Если выше включено «Держать», следующее открытие допишет службу снова. Сегмент стоит последним, чтобы эту кнопку не нажать между другими проверками.")
                : Tr.t("Переустановка от имени Маркета. Команда: pm install -r -i com.android.vending --user 0. Экран закроется, данные останутся.");
        TextView body = line(about, 14, false, 0xFFB5B5B5);
        body.setTextIsSelectable(true);
        root.addView(body);
        installLine = line(Tr.t("Сейчас установщик ещё не прочитан."), 15, true, 0xFFFFFFFF);
        root.addView(installLine);
        refreshInstallLine();
        root.addView(requestButton(Tr.t("Переустановить от имени Маркета"), v -> confirmReinstall()));
        mount(page, root);
    }

    private void confirmReinstall() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Переустановка"))
                .setMessage(Tr.t("Пакет заменится на месте от имени com.android.vending. Данные останутся. Экран закроется. Специальные возможности система снимет — так она делает при любой замене пакета."))
                .setNegativeButton(Tr.t("Не надо"), null)
                .setPositiveButton(Tr.t("Переустановить"), (dialog, which) -> reinstallSelf())
                .show();
    }

    private void reinstallSelf() {
        if (installLine != null) {
            installLine.setText(Tr.t("Копирую APK и ставлю. Экран может закрыться."));
        }
        final String src = getApplicationInfo().sourceDir;
        final String pkg = getPackageName();
        final String script = "set +e\n"
                + "cp '" + src.replace("'", "'\\''") + "' /data/local/tmp/TestPermissions.apk\n"
                + "chmod 644 /data/local/tmp/TestPermissions.apk\n"
                + "echo BEFORE\n"
                + "dumpsys package " + pkg + " | grep -m1 -i installer\n"
                + "pm install -r -i com.android.vending --user 0 /data/local/tmp/TestPermissions.apk\n"
                + "echo INSTALL_CODE $?\n"
                + "pm set-installer " + pkg + " com.android.vending\n"
                + "echo SET_CODE $?\n"
                + "echo AFTER\n"
                + "dumpsys package " + pkg + " | grep -m1 -i installer\n";
        new Thread(() -> {
            String out = runSu(script, 60);
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                refreshInstallLine();
                if (out == null || out.length() == 0) {
                    if (installLine != null) {
                        installLine.setText(Tr.t("Root не ответил. Пакет не заменялся."));
                    }
                    return;
                }
                if (installLine != null) {
                    installLine.setText(out.length() > 500 ? out.substring(out.length() - 500) : out);
                }
            });
        }, "reinstall").start();
    }

    private void addDetail(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Детальная проверка"));
        if (detailed) {
            TextView guide = line("Как читать список. Зелёное — система приняла и экран это увидел. Красное — отказ в том, что пакет просит. Серое «подпись» — право в манифесте есть, прошивка тип не сохраняет. Жёлтое — режим объявлен, экран его не читает. Серое и жёлтое в отказы не входят. Кнопка «Проверить через root» читает белый список батареи, корзину простоя, appops и XML Oxygen. Ниже сначала эти строки, потом то, что экран читает сам, затем группы прав из манифеста. Шаги, пульс и тренировки становятся зелёными после pm grant через root, не после окна «Здоровье и спорт».", 14, false, 0xFFB5B5B5);
            guide.setPadding(0, dp(4), 0, dp(4));
            root.addView(guide);
        } else {
            root.addView(line(Tr.t("Зелёное — принято. Красное — отказ. Серое — подпись. Жёлтое — экран не читает."), 14, false, 0xFFB5B5B5));
        }
        TextView rootHead = line(Tr.t("Проверка через root"), 16, true, 0xFFFFFFFF);
        rootHead.setGravity(android.view.Gravity.CENTER);
        rootHead.setPadding(0, dp(10), 0, dp(2));
        root.addView(rootHead);
        root.addView(line(detailed
                ? "Кнопка относится только к строкам сразу под ней: белый список батареи, корзина простоя, appops и XML Oxygen. Диагностику менеджера root она не заменяет. Сеть и VPN не трогает."
                : Tr.t("Кнопка читает через root то, чего этот экран сам не видит."),
                14, false, 0xFFB5B5B5));
        root.addView(requestButton(Tr.t("Проверить через root"), v -> askRoot()));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        root.addView(requestButton(Tr.t("Скопировать результаты"), v -> copyDetail()));
        mount(page, root);
    }

    private void copyDetail() {
        StringBuilder sb = new StringBuilder();
        sb.append(Tr.t("Детальная проверка ")).append(getPackageName()).append('\n');
        if (list != null && list.getParent() instanceof View) {
            collectText((View) list.getParent(), sb);
        }
        String text = sb.toString().trim();
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, Tr.t("Буфер обмена недоступен"), Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("детальная проверка", text));
        Toast.makeText(this, Tr.t("Результаты скопированы"), Toast.LENGTH_SHORT).show();
    }

    private void collectText(View view, StringBuilder sb) {
        if (view instanceof Button) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence value = ((TextView) view).getText();
            if (value != null && value.length() > 0) {
                sb.append(value).append('\n');
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectText(group.getChildAt(i), sb);
            }
        }
    }

    private void addLinks(LinearLayout page, boolean detailed) {
        LinearLayout root = openSegment(Tr.t("Поддерживаемые ссылки"));
        if (detailed) {
            root.addView(line(Tr.t("Схема testpermissions://repo всегда открывается здесь: фильтр стоит в манифесте, система не спрашивает подтверждения для своей схемы, если других претендентов нет. Ссылка https://github.com/nickstokes215/apps-permissions откроется здесь, только если в системе это приложение выбрано обработчиком и стоит «всегда» или «открывать поддерживаемые ссылки». Проверки сайта нет, поэтому браузер может остаться первым. Кнопка «Экран открывать по умолчанию» ведёт на системную страницу именно этого пакета. Если прошивка её прячет, откроется страница приложения."), 14, false, 0xFFB5B5B5));
        } else {
            root.addView(line(Tr.t("Своя схема открывается здесь. Ссылка репозитория — если пакет выбран обработчиком."), 14, false, 0xFFB5B5B5));
        }
        pair(root,
                requestButton(Tr.t("Ссылка репозитория"), v ->
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/nickstokes215/apps-permissions")))),
                requestButton(Tr.t("Своя схема"), v ->
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("testpermissions://repo")))));
        root.addView(requestButton(Tr.t("Экран открывать по умолчанию"), v -> openLinkSettings()));
        mount(page, root);
    }

    private void openLinkSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Throwable first) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable second) {
                Toast.makeText(this, Tr.t("Экран ссылок не открылся"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showOpened(Intent intent) {
        if (intent == null || intent.getData() == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return;
        }
        Toast.makeText(this, Tr.t("Открыто этой программой: ") + intent.getData(), Toast.LENGTH_LONG).show();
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
            return new Row(bucket, RED, Tr.t("нет"));
        }
    }
}
