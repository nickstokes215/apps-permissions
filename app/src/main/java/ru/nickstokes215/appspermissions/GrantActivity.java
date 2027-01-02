package ru.nickstokes215.appspermissions;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.util.Base64;
import android.widget.FrameLayout;
import java.text.SimpleDateFormat;
import java.util.Date;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Выдать доверенным приложениям все права, которые вообще выдаются командой, и снять лимит батареи. */
public final class GrantActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(wrapLang(base));
        Tr.attach(this);
    }

    /** Язык подписей. По умолчанию русский, даже если система на другом языке. */
    private static android.content.Context wrapLang(android.content.Context base) {
        String lang = TargetStore.get(base, "lang_mode", "ru");
        if (lang == null || lang.length() == 0) {
            lang = "ru";
        }
        if ("system".equals(lang)) {
            return base;
        }
        Locale locale = "en".equals(lang) ? Locale.ENGLISH : new Locale("ru");
        android.content.res.Configuration config = new android.content.res.Configuration(
                base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    public static final String KEY = "grant_pkgs";
    public static final String BATTERY = "grant_battery";

    /** Короткое имя, длинное имя, разрешение. Прочерк — разрешения нет, только appop. */
    private static final String[][] OPS = {
            {"WRITE_SETTINGS", "android:write_settings", "android.permission.WRITE_SETTINGS"},
            {"GET_USAGE_STATS", "android:get_usage_stats", "android.permission.PACKAGE_USAGE_STATS"},
            {"SYSTEM_ALERT_WINDOW", "android:system_alert_window", "android.permission.SYSTEM_ALERT_WINDOW"},
            {"REQUEST_INSTALL_PACKAGES", "android:request_install_packages", "android.permission.REQUEST_INSTALL_PACKAGES"},
            {"ACCESS_NOTIFICATIONS", "android:access_notifications", "android.permission.ACCESS_NOTIFICATIONS"},
            {"SMS_FINANCIAL_TRANSACTIONS", "android:sms_financial_transactions", "android.permission.SMS_FINANCIAL_TRANSACTIONS"},
            {"START_FOREGROUND", "android:start_foreground", "-"},
            {"PICTURE_IN_PICTURE", "android:picture_in_picture", "android.permission.PICTURE_IN_PICTURE"},
            {"CHANGE_WIFI_STATE", "android:change_wifi_state", "android.permission.CHANGE_WIFI_STATE"},
            {"MANAGE_EXTERNAL_STORAGE", "android:manage_external_storage", "android.permission.MANAGE_EXTERNAL_STORAGE"},
            {"SCHEDULE_EXACT_ALARM", "android:schedule_exact_alarm", "android.permission.SCHEDULE_EXACT_ALARM"},
            {"USE_FULL_SCREEN_INTENT", "android:use_full_screen_intent", "android.permission.USE_FULL_SCREEN_INTENT"},
            {"TURN_SCREEN_ON", "android:turn_screen_on", "android.permission.TURN_SCREEN_ON"},
            {"MANAGE_MEDIA", "android:manage_media", "android.permission.MANAGE_MEDIA"},
            {"INTERACT_ACROSS_PROFILES", "android:interact_across_profiles", "android.permission.INTERACT_ACROSS_PROFILES"},
            {"SYSTEM_EXEMPT_FROM_ACTIVITY_BG_START_RESTRICTION", "android:system_exempt_from_activity_bg_start_restriction", "-"},
            {"RUN_IN_BACKGROUND", "android:run_in_background", "-"},
            {"RUN_ANY_IN_BACKGROUND", "android:run_any_in_background", "-"},
            {"ACCESS_RESTRICTED_SETTINGS", "android:access_restricted_settings", "-"},
            {"READ_CLIPBOARD", "android:read_clipboard", "android.permission.READ_CLIPBOARD"},
            {"READ_CLIPBOARD_IN_BACKGROUND", "android:read_clipboard_in_background", "android.permission.READ_CLIPBOARD_IN_BACKGROUND"},
            {"RUN_USER_INITIATED_JOBS", "android:run_user_initiated_jobs", "android.permission.RUN_USER_INITIATED_JOBS"},
            {"BACKGROUND_START_ACTIVITY", "BACKGROUND_START_ACTIVITY", "-"},
            {"ACTIVATE_VPN", "android:activate_vpn", "-"},
            {"REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "android:request_ignore_battery_optimizations", "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"},
            {"BIND_NOTIFICATION_LISTENER_SERVICE", "android:bind_notification_listener_service", "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"},
            {"MANAGE_OWN_CALLS", "android:manage_own_calls", "android.permission.MANAGE_OWN_CALLS"},
            {"ANSWER_PHONE_CALLS", "android:answer_phone_calls", "android.permission.ANSWER_PHONE_CALLS"},
            {"ACCESS_FINE_LOCATION", "android:access_fine_location", "android.permission.ACCESS_FINE_LOCATION"},
            {"ACCESS_COARSE_LOCATION", "android:access_coarse_location", "android.permission.ACCESS_COARSE_LOCATION"},
            {"ACCESS_BACKGROUND_LOCATION", "android:access_background_location", "android.permission.ACCESS_BACKGROUND_LOCATION"},
            {"CAMERA", "android:camera", "android.permission.CAMERA"},
            {"RECORD_AUDIO", "android:record_audio", "android.permission.RECORD_AUDIO"},
            {"BLUETOOTH_CONNECT", "android:bluetooth_connect", "android.permission.BLUETOOTH_CONNECT"},
            {"BLUETOOTH_SCAN", "android:bluetooth_scan", "android.permission.BLUETOOTH_SCAN"},
            {"NEARBY_WIFI_DEVICES", "android:nearby_wifi_devices", "android.permission.NEARBY_WIFI_DEVICES"},
            {"BODY_SENSORS", "android:body_sensors", "android.permission.BODY_SENSORS"},
            {"ACTIVITY_RECOGNITION", "android:activity_recognition", "android.permission.ACTIVITY_RECOGNITION"},
            {"POST_NOTIFICATIONS", "android:post_notifications", "android.permission.POST_NOTIFICATIONS"},
            {"READ_MEDIA_IMAGES", "android:read_media_images", "android.permission.READ_MEDIA_IMAGES"},
            {"READ_MEDIA_VIDEO", "android:read_media_video", "android.permission.READ_MEDIA_VIDEO"},
            {"READ_MEDIA_AUDIO", "android:read_media_audio", "android.permission.READ_MEDIA_AUDIO"},
            {"QUERY_ALL_PACKAGES", "android:query_all_packages", "android.permission.QUERY_ALL_PACKAGES"},
            {"REQUEST_DELETE_PACKAGES", "android:request_delete_packages", "android.permission.REQUEST_DELETE_PACKAGES"},
            {"GET_ACCOUNTS", "android:get_accounts", "android.permission.GET_ACCOUNTS"},
            {"READ_CONTACTS", "android:read_contacts", "android.permission.READ_CONTACTS"},
            {"WRITE_CONTACTS", "android:write_contacts", "android.permission.WRITE_CONTACTS"},
            {"READ_CALENDAR", "android:read_calendar", "android.permission.READ_CALENDAR"},
            {"WRITE_CALENDAR", "android:write_calendar", "android.permission.WRITE_CALENDAR"},
            {"READ_EXTERNAL_STORAGE", "android:read_external_storage", "android.permission.READ_EXTERNAL_STORAGE"},
            {"WRITE_EXTERNAL_STORAGE", "android:write_external_storage", "android.permission.WRITE_EXTERNAL_STORAGE"},
            {"ACCESS_MEDIA_LOCATION", "android:access_media_location", "android.permission.ACCESS_MEDIA_LOCATION"},
            {"USE_EXACT_ALARM", "android:use_exact_alarm", "android.permission.USE_EXACT_ALARM"}
    };

    private static final String[] EXTRA = {
            "android.permission.WRITE_SETTINGS",
            "android.permission.PACKAGE_USAGE_STATS",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.MANAGE_MEDIA",
            "android.permission.SCHEDULE_EXACT_ALARM",
            "android.permission.USE_EXACT_ALARM",
            "android.permission.USE_FULL_SCREEN_INTENT",
            "android.permission.TURN_SCREEN_ON",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.NEARBY_WIFI_DEVICES",
            "android.permission.ACCESS_NOTIFICATIONS"
    };

    private final ArrayList<Row> all = new ArrayList<Row>();
    private final HashSet<String> picked = new HashSet<String>();
    private final HashSet<String> previously = new HashSet<String>();
    private ListView list;
    private BaseAdapter adapter;
    private TextView term;
    private ScrollView termScroll;
    private TextView termHead;
    private static final StringBuilder termLog = new StringBuilder();
    private static GrantActivity live;
    private static String keptQuery = "";
    private static Boolean keptSystem;
    private static String keptDialog = "";
    private boolean granting;
    /** Выдача или отзыв ещё идут. Переживает складывание: новый экран не запускает вторую команду. */
    private static boolean grantBusy;
    private final ArrayList<String> pendingDrop = new ArrayList<String>();
    private boolean showSystem = true;
    private String query = "";
    private ScrollView page;
    private View diagAnchor;
    private TextView statusView;
    private TextView pickedView;
    /** Дописывать терминал в файл. Очистка окна этот буфер не трогает. */
    private final StringBuilder fileBuf = new StringBuilder();
    private boolean fileFreshLine = true;
    private static String lastDrift = "";
    private final Object fileLock = new Object();
    private volatile boolean mirrorFile;
    private boolean fileErrorTold;
    /** История лога. Файл только дополняется, старые сессии не затираются. */
    private static final String LOG_FILE = "/sdcard/Backup/AppsPermissions.log";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        if (savedInstanceState != null && savedInstanceState.containsKey("ui_frac")) {
            keptFrac = savedInstanceState.getFloat("ui_frac", keptFrac);
        }
        if (savedInstanceState != null) {
            if (savedInstanceState.containsKey("ui_query")) {
                keptQuery = savedInstanceState.getString("ui_query", keptQuery);
            }
            if (savedInstanceState.containsKey("ui_dialog")) {
                keptDialog = savedInstanceState.getString("ui_dialog", keptDialog);
            }
            if (savedInstanceState.containsKey("ui_system")) {
                keptSystem = savedInstanceState.getBoolean("ui_system");
            }
            if (termLog.length() == 0 && savedInstanceState.containsKey("ui_term")) {
                termLog.append(savedInstanceState.getString("ui_term", ""));
            }
        }
        live = this;
        if (keptSystem != null) {
            showSystem = keptSystem;
        }
        query = keptQuery == null ? "" : keptQuery;
        Look.apply(this);
        if (!"1".equals(TargetStore.get(this, "grant_cleared_373", ""))) {
            TargetStore.put(this, KEY, "");
            TargetStore.put(this, "grant_cleared_373", "1");
        }
        loadPicked();
        String prev = TargetStore.get(this, "grant_previously", "");
        if (prev.length() > 0) {
            for (String s : prev.split(",")) {
                if (s.length() > 0) previously.add(s);
            }
        }
        boolean wide = Screen.twoColumns(this);
        LinearLayout segStatus = sectionBox();
        LinearLayout segDesc = sectionBox();
        LinearLayout segMode = sectionBox();
        LinearLayout controls = sectionBox();

        TextView statusHead = text(getString(R.string.status_title), 18, true, Look.text);
        statusHead.setGravity(android.view.Gravity.CENTER);
        segStatus.addView(statusHead);
        statusView = text(getString(R.string.status_wait), 16, true, Look.body);
        statusView.setGravity(android.view.Gravity.CENTER);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        statusView.setPadding(0, dp(4), 0, dp(8));
        segStatus.addView(statusView);

        TextView lead = text(getString(R.string.lead), 13, false, Look.body);
        lead.setPadding(0, dp(6), 0, dp(4));
        segDesc.addView(lead);
        TextView modeHead = text(Tr.t("Режим отображения"), 16, true, Look.text);
        modeHead.setGravity(android.view.Gravity.CENTER);
        modeHead.setPadding(0, dp(8), 0, dp(2));
        segMode.addView(modeHead);
        segMode.addView(choiceText(new String[] {"0", "1"}, new String[] {
                getString(R.string.ui_simple), getString(R.string.ui_detail)
        }, "1".equals(TargetStore.get(this, "ui_verbose", "0")) ? "1" : "0", "ui_verbose"));
        if (verbose()) {
            segMode.addView(text(getString(R.string.ui_detail_hint), 12, false, Look.muted));
        }
        Button segOrder = quiet(Tr.t("Порядок сегментов"));
        segOrder.setOnClickListener(v -> openSegmentOrder());
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(6);
        segLp.bottomMargin = dp(6);
        segMode.addView(segOrder, segLp);

        Switch system = toggle(getString(R.string.show_system), showSystem);
        system.setOnCheckedChangeListener((button, checked) -> {
            showSystem = checked;
            keptSystem = checked;
            show();
        });
        controls.addView(system);
        controls.addView(text(getString(R.string.hint_system), 13, false, Look.muted));
        Switch remember = toggle(getString(R.string.remember_picked), on("grant_remember"));
        remember.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, "grant_remember", checked ? "1" : "0"));
        controls.addView(remember);
        controls.addView(text(getString(R.string.hint_remember), 13, false, Look.muted));

        TextView grantHead = text(Tr.t("Выдача привилегий"), 18, true, Look.text);
        grantHead.setGravity(android.view.Gravity.CENTER);
        grantHead.setPadding(0, dp(10), 0, dp(4));
        controls.addView(grantHead);

        View rightsDiv = new View(this);
        rightsDiv.setBackgroundColor(Look.line);
        LinearLayout.LayoutParams rightsDivLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        rightsDivLp.topMargin = dp(10);
        rightsDivLp.bottomMargin = dp(4);
        controls.addView(rightsDiv, rightsDivLp);

        String grantMode = TargetStore.get(this, "grant_mode", "full");
        if (grantMode == null || grantMode.length() == 0) {
            grantMode = "full";
        }
        final String modeNow = grantMode;
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        Button modeFull = "pick".equals(modeNow) ? quiet(getString(R.string.mode_full)) : button(getString(R.string.mode_full));
        Button modePick = "pick".equals(modeNow) ? button(getString(R.string.mode_pick)) : quiet(getString(R.string.mode_pick));
        modeFull.setOnClickListener(v -> {
            if (!"full".equals(TargetStore.get(this, "grant_mode", "full"))) {
                TargetStore.put(this, "grant_mode", "full");
                reopen();
            }
        });
        modePick.setOnClickListener(v -> {
            if (!"pick".equals(TargetStore.get(this, "grant_mode", "full"))) {
                TargetStore.put(this, "grant_mode", "pick");
                reopen();
            }
        });
        LinearLayout.LayoutParams modeLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams modeRight = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        modeRight.leftMargin = dp(8);
        modeRow.addView(modeFull, modeLeft);
        modeRow.addView(modePick, modeRight);
        controls.addView(modeRow);
        if (!"pick".equals(modeNow)) {
            TextView fullHint = text(getString(R.string.mode_full_hint), 13, false, Look.muted);
            fullHint.setPadding(0, dp(6), 0, dp(4));
            controls.addView(fullHint);
        } else {
            TextView pickHint = text(getString(R.string.mode_pick_hint), 13, false, Look.muted);
            pickHint.setPadding(0, dp(6), 0, dp(4));
            controls.addView(pickHint);
            TextView rights = text(getString(R.string.rights_block), 16, true, Look.text);
            rights.setGravity(android.view.Gravity.CENTER);
            rights.setPadding(0, dp(8), 0, dp(2));
            controls.addView(rights);
            TextView rightsHint = text(verbose() ? getString(R.string.rights_hint) : getString(R.string.rights_hint_short), 12, false, Look.muted);
            rightsHint.setPadding(0, 0, 0, dp(4));
            controls.addView(rightsHint);
            controls.addView(rightsGrid());
            Button which = quiet(getString(R.string.mode_pick_button));
            which.setOnClickListener(v -> pickDialog());
            LinearLayout.LayoutParams whichLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            whichLp.topMargin = dp(4);
            whichLp.bottomMargin = dp(4);
            controls.addView(which, whichLp);
        }

        list = new ListView(this);
        list.setDividerHeight(0);
        list.setClipToPadding(false);
        list.setNestedScrollingEnabled(true);
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return visible().size();
            }

            @Override
            public Object getItem(int position) {
                return visible().get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                Row row = visible().get(position);
                LinearLayout line = new LinearLayout(GrantActivity.this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setPadding(0, dp(8), 0, dp(8));
                line.setGravity(android.view.Gravity.CENTER_VERTICAL);
                android.widget.CheckBox box = new android.widget.CheckBox(GrantActivity.this);
                box.setChecked(picked.contains(row.key()));
                box.setOnCheckedChangeListener((button, checked) -> {
                    if (checked) {
                        picked.add(row.key());
                    } else {
                        picked.remove(row.key());
                    }
                    save();
                    if (on("grant_pin")) {
                        notifyDataSetChanged();
                    }
                });
                box.setMinWidth(dp(32));
                box.setMinimumWidth(dp(32));
                box.setPadding(0, 0, dp(4), 0);
                LinearLayout textCol = new LinearLayout(GrantActivity.this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                int nameColor = row.system ? Color.parseColor("#7EB6FF") : Look.text;
                TextView name = text(row.label, 16, true, nameColor);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                String mark = row.user == 999 ? Tr.t("  [клон]") : row.user == 10 ? Tr.t("  [работа]") : "";
                String pkgLine = row.pkg + mark;
                if (row.system) {
                    pkgLine = pkgLine + Tr.t("  • система");
                }
                if (previously.contains(row.pkg) && on("grant_keep_prev")) {
                    pkgLine = pkgLine + Tr.t("  • ранее");
                }
                TextView pkg = text(pkgLine, 12, false, row.system ? Color.parseColor("#8EA0C0") : Look.muted);
                pkg.setSingleLine(true);
                pkg.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(name);
                textCol.addView(pkg);
                textCol.setOnClickListener(v -> {
                    if (picked.contains(row.key())) {
                        picked.remove(row.key());
                    } else {
                        picked.add(row.key());
                    }
                    save();
                    notifyDataSetChanged();
                });
                line.addView(box);
                line.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return line;
            }
        };
        list.setAdapter(adapter);
        controls.addView(opt(getString(R.string.pin_checked), getString(R.string.hint_pin), "grant_pin"));
        controls.addView(opt(getString(R.string.keep_prev), getString(R.string.hint_prev), "grant_keep_prev"));
        Button resetPrev = quiet(getString(R.string.reset_prev));
        resetPrev.setOnClickListener(v -> {
            previously.clear();
            TargetStore.put(this, "grant_previously", "");
            show();
            Toast.makeText(this, Tr.t("Отметка «ранее» снята"), Toast.LENGTH_SHORT).show();
        });
        controls.addView(resetPrev);
        pickedView = text(getString(R.string.picked_count, picked.size()), 18, true, Color.parseColor("#3DA5FF"));
        pickedView.setGravity(android.view.Gravity.CENTER);
        pickedView.setPadding(0, dp(10), 0, dp(4));
        controls.addView(pickedView);
        Button run = button(getString(R.string.grant_selected));
        run.setOnClickListener(v -> confirmGrant());
        Button clear = button(getString(R.string.clear));
        clear.setTextColor(Look.text);
        GradientDrawable clearBg = new GradientDrawable();
        clearBg.setColor(Look.card);
        clearBg.setCornerRadius(dp(24));
        clear.setBackground(clearBg);
        clear.setOnClickListener(v -> {
            if (!on("grant_remember")) {
                previously.clear();
                TargetStore.put(this, "grant_previously", "");
            }
            picked.clear();
            save();
            show();
            appendTerm("Галочки сняты.\n");
        });
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.topMargin = dp(10);
        half.bottomMargin = dp(4);
        LinearLayout.LayoutParams halfGap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        halfGap.topMargin = dp(10);
        halfGap.bottomMargin = dp(4);
        halfGap.leftMargin = dp(12);
        actions.addView(run, half);
        actions.addView(clear, halfGap);
        controls.addView(actions);
        FrameLayout searchBox = new FrameLayout(this);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(Look.card);
        searchBg.setCornerRadius(dp(12));
        searchBox.setBackground(searchBg);
        EditText search = new EditText(this);
        search.setHint(getString(R.string.search_hint));
        search.setSingleLine(true);
        search.setTextColor(Look.text);
        search.setHintTextColor(Look.muted);
        search.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        search.setPadding(dp(12), dp(8), dp(40), dp(8));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView clearSearch = new TextView(this);
        clearSearch.setText("×");
        clearSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20 * Look.fontScale);
        clearSearch.setTextColor(Look.muted);
        clearSearch.setGravity(android.view.Gravity.CENTER);
        clearSearch.setPadding(dp(8), 0, dp(8), 0);
        clearSearch.setVisibility(View.GONE);
        clearSearch.setOnClickListener(v -> search.setText(""));
        searchBox.addView(search, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams clearLp = new FrameLayout.LayoutParams(
                dp(40), ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.END);
        searchBox.addView(clearSearch, clearLp);
        LinearLayout.LayoutParams searchBoxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchBoxLp.topMargin = dp(4);
        searchBoxLp.bottomMargin = dp(2);
        controls.addView(searchBox, searchBoxLp);
        pinnedSearch = searchBox;
        search.setText(query);
        clearSearch.setVisibility(query.length() > 0 ? View.VISIBLE : View.GONE);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                keptQuery = query;
                clearSearch.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                show();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        int listH = wide
                ? Math.max(dp(720), (int) (getResources().getDisplayMetrics().heightPixels * 0.72f))
                : Math.max(dp(440), (int) (getResources().getDisplayMetrics().heightPixels * 0.62f));
        controls.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listH));
        rollOwn(list);
        Button revoke = warn(getString(R.string.revoke_all));
        revoke.setOnClickListener(v -> confirmRevoke());
        LinearLayout.LayoutParams revokeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        revokeLp.topMargin = dp(8);
        controls.addView(revoke, revokeLp);
        TextView revokeHint = text(getString(R.string.revoke_hint), 13, false, Look.muted);
        revokeHint.setPadding(0, dp(6), 0, dp(6));
        controls.addView(revokeHint);

        LinearLayout segA11y = sectionBox();
        addA11yHold(segA11y);
        LinearLayout segDiag = buildDiagnostics();
        LinearLayout segAuto = sectionBox();
        addAutomation(segAuto);
        LinearLayout segLook = sectionBox();
        addLook(segLook);
        LinearLayout segLang = sectionBox();
        addLanguage(segLang);
        LinearLayout segCheck = sectionBox();
        addModuleCheck(segCheck);
        LinearLayout segSettings = sectionBox();
        addUiSettings(segSettings);
        LinearLayout segAbout = sectionBox();
        addAbout(segAbout);
        java.util.LinkedHashMap<String, View> parts = new java.util.LinkedHashMap<String, View>();
        parts.put("status", segStatus);
        parts.put("desc", segDesc);
        parts.put("mode", segMode);
        parts.put("grant", controls);
        parts.put("a11y", segA11y);
        parts.put("diag", segDiag);
        parts.put("auto", segAuto);
        parts.put("look", segLook);
        parts.put("lang", segLang);
        parts.put("check", segCheck);
        parts.put("settings", segSettings);
        parts.put("about", segAbout);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(Look.bg);
        String[] order = segmentOrder();
        boolean firstSeg = true;
        for (int i = 0; i < order.length; i++) {
            View part = parts.get(order[i]);
            if (part == null) {
                continue;
            }
            if (!firstSeg) {
                column.addView(segmentRule());
            }
            firstSeg = false;
            column.addView(part);
        }
        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setClipToPadding(true);
        scroller.addView(column);
        page = scroller;
        boolean pinSearch = !"0".equals(TargetStore.get(this, "search_pin", "1"));
        if (pinSearch && pinnedSearch != null && pinnedSearch.getParent() instanceof ViewGroup) {
            ((ViewGroup) pinnedSearch.getParent()).removeView(pinnedSearch);
        }
        LinearLayout chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        chrome.setBackgroundColor(Look.bg);
        chrome.addView(hairline());
        TextView brand = text(getString(R.string.title), 22, true, Look.text);
        brand.setGravity(android.view.Gravity.CENTER);
        brand.setPadding(dp(12), dp(10), dp(12), dp(10));
        chrome.addView(brand);
        chrome.addView(hairline());
        if (pinSearch && pinnedSearch != null) {
            chrome.addView(pinnedSearch);
        }
        chrome.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(chrome);
        Screen.apply(this, chrome);
        restoreScroll(scroller);
        scroller.post(() -> scroller.post(this::fitList));
        View decor = getWindow().getDecorView();
        decor.setAlpha(0f);
        decor.animate().alpha(1f).setDuration(180L).start();
        loadApps();
        show();
        loadClones();
        loadStatus();
        if (grantBusy) {
            granting = true;
        }
        if (!"0".equals(TargetStore.get(this, "grant_watch", "1"))) {
            RootShell.exec("settings put global s1p_watch 1\nexit 0\n", 8);
        }
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 41);
        }
        new Thread(() -> RootShell.exec(
                "pm grant --user 0 ru.nickstokes215.appspermissions android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true\n"
                        + "cmd appops set ru.nickstokes215.appspermissions POST_NOTIFICATION allow >/dev/null 2>&1 || true\n"
                        + "exit 0\n", 12), "note-self").start();
        Intent watch = getIntent();
        if (watch != null && watch.hasExtra("watch_pkg")) {
            final String pkg = watch.getStringExtra("watch_pkg");
            final int user = watch.getIntExtra("watch_user", userNow());
            if (pkg != null && safe(pkg)) {
                getWindow().getDecorView().post(() -> confirmWatch(pkg, user));
            }
        }
        if (watch != null && watch.getBooleanExtra("from_tile", false)) {
            String pkg = watch.getStringExtra("tile_pkg");
            int tileUser = watch.getIntExtra("tile_user", -1);
            String shown = pkg == null || pkg.length() == 0
                    ? getString(R.string.tile_wait)
                    : pkg + (tileUser >= 0 ? " · user " + tileUser : "");
            appendTerm(Tr.t("Плитка выдаёт: ") + shown + "\n");
            Toast.makeText(this, shown, Toast.LENGTH_LONG).show();
            drainTile(0);
        }
        final String pendingDialog = keptDialog;
        if (pendingDialog != null && pendingDialog.length() > 0 && page != null) {
            keptDialog = "";
            page.post(() -> reopenDialog(pendingDialog));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        pullTileLog();
    }

    /** Лог плитки живёт в другом процессе. Забираем его в терминал, как только экран на месте. */
    private void pullTileLog() {
        String last = TargetStore.get(this, "tile_last", "");
        if (last == null || last.length() == 0) {
            return;
        }
        TargetStore.put(this, "tile_last", "");
        appendTerm(last.endsWith("\n") ? last : last + "\n");
    }

    private void confirmWatch(String pkg, int user) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle(Tr.t("Новая установка"))
                    .setMessage(Tr.t("Выдать всё пакету ") + pkg + " (user " + user + ")?")
                    .setPositiveButton(Tr.t("Выдать всё"), (d, w) -> GrantEngine.grantAsync(this, pkg, user, line -> appendTerm(line)))
                    .setNegativeButton(Tr.t("Не надо"), null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) {
            return getResources().getDimensionPixelSize(id);
        }
        return dp(28);
    }

    private boolean verbose() {
        return "1".equals(TargetStore.get(this, "ui_verbose", "0"));
    }

    /** Нижняя диагностика. На узком экране её заголовок торчит из-под списка, на раскрытом — правая колонка. */
    private LinearLayout buildDiagnostics() {
        LinearLayout box = sectionBox();
        TextView diagTitle = text(getString(R.string.diagnostics), 16, true, Look.text);
        diagTitle.setGravity(android.view.Gravity.CENTER);
        diagTitle.setPadding(0, dp(10), 0, 0);
        diagAnchor = diagTitle;
        box.addView(diagTitle);
        TextView diag = text(verbose() ? getString(R.string.diag_hint) : getString(R.string.diag_hint_short), 12, false, Look.muted);
        diag.setPadding(0, dp(8), 0, dp(4));
        box.addView(diag);
        TextView termTitle = text(getString(R.string.terminal_title), 16, true, Look.text);
        termTitle.setGravity(android.view.Gravity.CENTER);
        termTitle.setTextColor(Color.parseColor("#E7F2FF"));
        termHead = termTitle;
        termTitle.setPadding(0, dp(8), 0, dp(4));
        box.addView(termTitle);
        term = new TextView(this);
        term.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        term.setTypeface(Typeface.MONOSPACE);
        term.setTextColor(Color.parseColor("#D7E6D4"));
        term.setText(termLog.length() > 0 ? termLog.toString() : Tr.t("Ждёт команду.\n"));
        termScroll = new ScrollView(this);
        termScroll.setBackgroundColor(Color.parseColor("#121410"));
        termScroll.setPadding(dp(8), dp(8), dp(8), dp(8));
        termScroll.setNestedScrollingEnabled(true);
        termScroll.addView(term);
        LinearLayout.LayoutParams termLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300));
        box.addView(termScroll, termLp);
        rollOwn(termScroll);
        LinearLayout termTools = new LinearLayout(this);
        termTools.setOrientation(LinearLayout.HORIZONTAL);
        Button copyTerm = button(Tr.t("Копировать"));
        copyTerm.setOnClickListener(v -> {
            String body = term == null ? "" : term.getText().toString();
            ClipboardManager clips = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clips != null) {
                clips.setPrimaryClip(ClipData.newPlainText("appspermissions", body));
                Toast.makeText(this, Tr.t("Текст терминала скопирован"), Toast.LENGTH_SHORT).show();
            }
        });
        Button clearTerm = quiet(Tr.t("Очистить"));
        clearTerm.setOnClickListener(v -> {
            termLog.setLength(0);
            if (term != null) {
                term.setText(Tr.t("Ждёт команду.\n"));
            }
        });
        LinearLayout.LayoutParams toolLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        toolLeft.topMargin = dp(8);
        LinearLayout.LayoutParams toolRight = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        toolRight.topMargin = dp(8);
        toolRight.leftMargin = dp(8);
        termTools.addView(copyTerm, toolLeft);
        termTools.addView(clearTerm, toolRight);
        box.addView(termTools);
        box.addView(opt(getString(R.string.opt_logfile), getString(R.string.hint_logfile), "opt_logfile"));
        actionCard(box, getString(R.string.copy_log), getString(R.string.cap_copy), () -> {
            String body = termLog.length() == 0 ? term.getText().toString() : termLog.toString();
            ClipboardManager clips = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clips != null) {
                clips.setPrimaryClip(ClipData.newPlainText("appspermissions", body));
                Toast.makeText(this, Tr.t("Лог скопирован"), Toast.LENGTH_SHORT).show();
            }
        });
        actionCard(box, getString(R.string.clear_log), getString(R.string.cap_clear), () -> {
            new android.app.AlertDialog.Builder(this)
                    .setTitle(Tr.t("Очистить лог?"))
                    .setMessage(Tr.t("Чёрное окно сотрётся. Файл на диске, если запись в файл включена, останется."))
                    .setNegativeButton(Tr.t("Отмена"), null)
                    .setPositiveButton(Tr.t("Очистить"), (dialog, which) -> {
                        termLog.setLength(0);
                        if (term != null) {
                            term.setText(Tr.t("Ждёт команду.\n"));
                        }
                    })
                    .show();
        });
        actionCard(box, Tr.t("Проверить расхождения"), Tr.t("Читает спецдоступ отмеченных пакетов и сравнивает с последним эталоном в файле модуля. Первый запуск эталон только сохраняет и ничего не чинит. Совпадение пишет «слетевшего нет». Расхождение перечисляет флаги, которые OxygenOS или Android откатили. Кнопка сама права не возвращает."), () -> runDrift(false));
        actionCard(box, Tr.t("Починить слетевшее"), Tr.t("Берёт только список из последней проверки расхождений и возвращает эти флаги. Эталон не перезаписывает. Если проверки ещё не было или список пуст, кнопка так и скажет тостом и строкой в терминале."), () -> repairDrift());
        actionCard(box, Tr.t("Считать текущее эталоном"), Tr.t("Затирает старый эталон тем, что сейчас на телефоне у отмеченных пакетов. Дальше «Проверить расхождения» будет считать нормой именно это состояние."), () -> runDrift(true));
        actionCard(box, Tr.t("Анти-гибернация"), Tr.t("Для отмеченных: AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore, app hibernation выкл, standby bucket active, белый список deviceidle. Если на прошивке команды нет, строка будет в терминале, остальные пакеты не останавливаются. Это не выдача опасных разрешений."), () -> runOem(OemExtra.hibernateScript(picked), Tr.t("Анти-гибернация")));
        actionCard(box, "Restricted settings", Tr.t("Ставит appops ACCESS_RESTRICTED_SETTINGS allow отмеченным пакетам. Без этого Android не пускает sideload в специальные возможности, слушатель уведомлений и администратора устройства. Кнопка не открывает эти экраны, только снимает замок."), () -> runOem(OemExtra.restrictedScript(picked), "Restricted settings"));
        actionCard(box, Tr.t("Роль звонков или SMS"), Tr.t("Сначала диалог: ничего не менять, звонки или SMS. Команда cmd role add-role-holder пишется только после выбора. Пока роль не выбрана, держатель по умолчанию не трогается."), () -> pickRole());
        actionCard(box, Tr.t("Boot-скрипт OxygenOS"), Tr.t("Пишет /data/adb/service.d/apps_permissions.sh. После перезагрузки скрипт допишет белый список простоя и службы специальных возможностей только отмеченных пакетов. Чужие строки не стирает. До перезагрузки телефон не меняется."), () -> runOem(OemExtra.bootScript(picked), "Boot-скрипт"));
        actionCard(box, getString(R.string.battery_snapshot), getString(R.string.cap_battery_snapshot), () -> probe(0));
        actionCard(box, getString(R.string.what_changed), getString(R.string.cap_battery_diff), () -> probe(1));
        actionCard(box, getString(R.string.files_text), getString(R.string.cap_files), () -> probe(2));
        actionCard(box, getString(R.string.windows_snapshot), getString(R.string.cap_windows_snapshot), () -> probe(3));
        actionCard(box, getString(R.string.windows_diff), getString(R.string.cap_windows_diff), () -> probe(4));
        actionCard(box, getString(R.string.props_button), getString(R.string.cap_props), () -> probe(5));
        return box;
    }

    private static final String[] SEG_IDS = {
            "status", "desc", "mode", "grant", "a11y", "diag",
            "auto", "look", "lang", "check", "settings", "about"
    };

    private LinearLayout sectionBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    /** Линия между сегментами. У первого сегмента её нет, чтобы не висела под статус-баром. */
    private View segmentRule() {
        View line = new View(this);
        line.setBackgroundColor(Look.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(12);
        line.setLayoutParams(lp);
        return line;
    }

    private String[] segmentOrder() {
        String raw = TargetStore.get(this, "segment_order", "");
        if (raw == null || raw.length() == 0) {
            return SEG_IDS.clone();
        }
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (String part : raw.split(",")) {
            String id = part.trim();
            boolean known = false;
            for (int i = 0; i < SEG_IDS.length; i++) {
                if (SEG_IDS[i].equals(id)) {
                    known = true;
                    break;
                }
            }
            if (known && !out.contains(id)) {
                out.add(id);
            }
        }
        for (int i = 0; i < SEG_IDS.length; i++) {
            if (!out.contains(SEG_IDS[i])) {
                if ("settings".equals(SEG_IDS[i])) {
                    int about = out.indexOf("about");
                    if (about >= 0) {
                        out.add(about, SEG_IDS[i]);
                        continue;
                    }
                }
                out.add(SEG_IDS[i]);
            }
        }
        return out.toArray(new String[0]);
    }

    private String segmentName(String id) {
        if ("status".equals(id)) return Tr.t("Статус");
        if ("desc".equals(id)) return Tr.t("Описание");
        if ("mode".equals(id)) return Tr.t("Режим отображения");
        if ("grant".equals(id)) return Tr.t("Выдача привилегий");
        if ("a11y".equals(id)) return Tr.t("Специальные возможности");
        if ("diag".equals(id)) return Tr.t("Диагностика");
        if ("auto".equals(id)) return Tr.t("Автоматизация");
        if ("look".equals(id)) return Tr.t("Оформление");
        if ("lang".equals(id)) return Tr.t("Язык");
        if ("check".equals(id)) return Tr.t("Проверка модуля");
        if ("settings".equals(id)) return Tr.t("Настройки");
        if ("about".equals(id)) return Tr.t("О приложении");
        return id;
    }

    private View pinnedSearch;

    private View hairline() {
        View line = new View(this);
        line.setBackgroundColor(Look.line);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(dp(1), 1)));
        return line;
    }

    private void addUiSettings(LinearLayout box) {
        TextView head = text(Tr.t("Настройки"), 16, true, Look.text);
        head.setGravity(android.view.Gravity.CENTER);
        head.setPadding(0, dp(4), 0, dp(4));
        box.addView(head);
        box.addView(text(Tr.t("Виброотклик — короткий щелчок и вспышка кнопки. Закреплённый поиск остаётся над списком. Сними галочку — поле уедет внутрь блока выдачи."), 13, false, Look.muted));
        Switch haptic = toggle(Tr.t("Виброотклик кнопок и тумблеров"), !"0".equals(TargetStore.get(this, "ui_haptic", "1")));
        haptic.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, "ui_haptic", checked ? "1" : "0"));
        box.addView(haptic);
        Switch pin = toggle(Tr.t("Закрепить поиск"), !"0".equals(TargetStore.get(this, "search_pin", "1")));
        pin.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "search_pin", checked ? "1" : "0");
            reopen();
        });
        box.addView(pin);
    }

    private boolean hapticOn() {
        return !"0".equals(TargetStore.get(this, "ui_haptic", "1"));
    }

    private void armHaptic(View view) {
        view.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == android.view.MotionEvent.ACTION_DOWN && hapticOn()) {
                try {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
                } catch (Throwable ignored) {
                }
                v.animate().cancel();
                v.setAlpha(0.55f);
                v.animate().alpha(1f).setDuration(140).start();
            }
            return false;
        });
    }

    private void openSegmentOrder() {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(24));
        TextView title = text(Tr.t("Порядок сегментов"), 22, true, Look.text);
        title.setGravity(android.view.Gravity.CENTER);
        box.addView(title);
        box.addView(text(Tr.t("Зажми ⋮⋮ и перетащи. Закрытие собирает экран заново. По умолчанию настройки стоят перед «О приложении»."), 14, false, Look.muted));
        String[] order = segmentOrder();
        for (int i = 0; i < order.length; i++) {
            box.addView(orderRow(order[i], box));
        }
        Button reset = quiet(Tr.t("Вернуть порядок по умолчанию"));
        reset.setOnClickListener(v -> {
            TargetStore.put(this, "segment_order", "");
            int at = 2;
            for (int i = box.getChildCount() - 1; i >= 0; i--) {
                if (box.getChildAt(i).getTag() instanceof String) {
                    box.removeViewAt(i);
                }
            }
            String[] fresh = segmentOrder();
            for (int i = 0; i < fresh.length; i++) {
                box.addView(orderRow(fresh[i], box), at + i);
            }
        });
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.topMargin = dp(12);
        box.addView(reset, resetLp);
        Button close = button(Tr.t("Закрыть"));
        close.setOnClickListener(v -> {
            dialog.dismiss();
            reopen();
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(8);
        box.addView(close, closeLp);
        scroll.addView(box);
        dialog.setContentView(scroll);
        Screen.dialog(dialog);
        dialog.show();
    }

    private LinearLayout orderRow(String id, LinearLayout box) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        row.setTag(id);
        TextView handle = text("⋮⋮", 20, true, Look.muted);
        handle.setPadding(dp(4), 0, dp(12), 0);
        handle.setOnLongClickListener(v -> {
            row.startDragAndDrop(android.content.ClipData.newPlainText("id", id),
                    new android.view.View.DragShadowBuilder(row), id, 0);
            return true;
        });
        row.addView(handle);
        row.addView(text(segmentName(id), 16, false, Look.text),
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
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < box.getChildCount(); i++) {
            Object tag = box.getChildAt(i).getTag();
            if (!(tag instanceof String)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(tag);
        }
        if (sb.length() > 0) {
            TargetStore.put(this, "segment_order", sb.toString());
        }
    }

    private void addModuleCheck(LinearLayout box) {
        TextView testerTitle = text(getString(R.string.tester_title), 16, true, Look.text);
        testerTitle.setGravity(android.view.Gravity.CENTER);
        testerTitle.setPadding(0, dp(4), 0, dp(2));
        box.addView(testerTitle);
        TextView testerNote = text(getString(R.string.tester_blurb), 13, false, Look.muted);
        testerNote.setPadding(0, dp(4), 0, dp(4));
        box.addView(testerNote);
        box.addView(linkLine(getString(R.string.tester_link),
                "https://github.com/nickstokes215/apps-permissions"));
    }

    private void addAbout(LinearLayout box) {
        TextView name = text(getString(R.string.app_name), 22, true, Look.text);
        name.setGravity(android.view.Gravity.CENTER);
        name.setPadding(0, dp(8), 0, 0);
        box.addView(name);
        TextView ver = text(Tr.t("Версия") + " " + BuildConfig.VERSION_NAME, 16, false, Look.muted);
        ver.setGravity(android.view.Gravity.CENTER);
        ver.setPadding(0, dp(6), 0, 0);
        box.addView(ver);
        box.addView(githubLine());
        TextView author = text(Tr.t("Автор: Константин Смирнов"), 15, false, Look.muted);
        author.setGravity(android.view.Gravity.CENTER);
        author.setPadding(0, dp(6), 0, dp(8));
        box.addView(author);
    }

    /** Держит службы специальных возможностей выбранных приложений и снимает экономию батареи. */
    private void addA11yHold(LinearLayout box) {
        TextView title = text(Tr.t("Специальные возможности"), 16, true, Look.text);
        title.setGravity(android.view.Gravity.CENTER);
        title.setPadding(0, dp(8), 0, 0);
        box.addView(title);
        box.addView(text(verbose()
                ? Tr.t("Система после обновления пакета сама гасит службу специальных возможностей. В поле пишется компонент вида пакет/служба. «Держать» через root дописывает его в enabled_accessibility_services и не стирает чужие строки. Проверка повторяется после загрузки и примерно каждые две минуты. Администратор устройства для этого не нужен. «Не экономить батарею» кладёт пакет в белый список простоя. Это не анти-гибернация и не Restricted settings: те кнопки стоят ниже, под терминалом, и сами по себе ничего не включают.")
                : Tr.t("Держит службу специальных возможностей и снимает экономию батареи у записанных пакетов."),
                12, false, Look.muted));
        final android.content.SharedPreferences prefs = getSharedPreferences("grant", MODE_PRIVATE);
        final android.widget.EditText field = new android.widget.EditText(this);
        field.setText(prefs.getString("a11y_comps", ""));
        field.setHint(Tr.t("пакет/служба.Имя"));
        field.setTextColor(Look.text);
        field.setHintTextColor(Look.muted);
        box.addView(field);
        actionCard(box, Tr.t("Держать включёнными"), Tr.t("Берёт строки из поля (пакет/служба, по одной) и через root дописывает их в enabled_accessibility_services. Чужие службы не стирает. Дальше проверка идёт после загрузки и примерно каждые две минуты. Администратор устройства не нужен. Если root не ответил, тост так и скажет, а не промолчит."), () -> {
            prefs.edit().putString("a11y_comps", String.valueOf(field.getText())).putBoolean("a11y_hold", true).apply();
            new Thread(() -> HoldA11y.arm(GrantActivity.this), "hold-arm").start();
            Toast.makeText(this, Tr.t("Список записан. Root допишет службы."), Toast.LENGTH_LONG).show();
        });
        actionCard(box, Tr.t("Проверить статус"), Tr.t("Читает текущий список enabled_accessibility_services и показывает его тостом и в терминале. Ничего не включает и не выключает. Пустой ответ значит, что root не ответил, а не что список пуст."), () -> new Thread(() -> {
            String out = HoldA11y.status(GrantActivity.this);
            runOnUiThread(() -> Toast.makeText(this, out == null || out.length() == 0 ? Tr.t("Root не ответил.") : out, Toast.LENGTH_LONG).show());
        }, "hold-status").start());
        actionCard(box, Tr.t("Не экономить батарею"), Tr.t("Кладёт этот модуль и пакеты из поля выше в белый список простоя (deviceidle whitelist). Это не анти-гибернация и не Restricted settings: те кнопки ниже и трогают другие флаги. Без отмеченных пакетов в списке выдачи кнопка всё равно работает по строкам поля."), () -> {
            prefs.edit().putString("a11y_comps", String.valueOf(field.getText())).apply();
            new Thread(() -> {
                String out = HoldA11y.battery(GrantActivity.this);
                runOnUiThread(() -> Toast.makeText(this, out == null ? Tr.t("Root не ответил.") : Tr.t("Экономия снята."), Toast.LENGTH_LONG).show());
            }, "hold-battery").start();
        });
    }

    private void actionCard(LinearLayout box, String title, String about, Runnable run) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(8), dp(10), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Look.line);
        card.setBackground(bg);
        Button button = quiet(title);
        button.setOnClickListener(v -> {
            if (hapticOn()) {
                try {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
                } catch (Throwable ignored) {
                }
            }
            GradientDrawable flash = new GradientDrawable();
            flash.setColor(Look.accent);
            flash.setCornerRadius(dp(20));
            button.setBackground(flash);
            button.postDelayed(() -> {
                GradientDrawable back = new GradientDrawable();
                back.setColor(0xFF243044);
                back.setCornerRadius(dp(20));
                button.setBackground(back);
            }, 220);
            appendTerm("→ " + title + "\n");
            Toast.makeText(this, title, Toast.LENGTH_SHORT).show();
            if (termScroll != null) {
                scrollToTerm();
            }
            run.run();
        });
        card.addView(button);
        if (verbose() && about != null && about.length() > 0) {
            card.addView(caption(about));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        box.addView(card, lp);
    }

    private TextView caption(String value) {
        TextView note = text(value, 12, false, Look.muted);
        note.setPadding(0, dp(2), 0, dp(6));
        return note;
    }

    /** Список и лог крутятся сами. У края жест отдаётся странице, чтобы домотать до диагностики. */
    private void rollOwn(View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private float downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    downY = event.getY();
                    boolean right = v instanceof ListView && event.getX() > v.getWidth() * 0.70f;
                    v.getParent().requestDisallowInterceptTouchEvent(!right);
                } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    boolean right = v instanceof ListView && event.getX() > v.getWidth() * 0.70f;
                    if (right && page instanceof ScrollView) {
                        float dy = downY - event.getY();
                        downY = event.getY();
                        ((ScrollView) page).scrollBy(0, Math.round(dy));
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        return true;
                    }
                    float dy = event.getY() - downY;
                    boolean atTop = false;
                    boolean atBottom = false;
                    if (v instanceof ListView) {
                        ListView lv = (ListView) v;
                        View top = lv.getChildAt(0);
                        View bottom = lv.getChildCount() == 0 ? null : lv.getChildAt(lv.getChildCount() - 1);
                        atTop = lv.getFirstVisiblePosition() == 0 && top != null && top.getTop() >= 0;
                        atBottom = lv.getLastVisiblePosition() >= lv.getCount() - 1
                                && bottom != null && bottom.getBottom() <= lv.getHeight();
                    } else if (v instanceof ScrollView) {
                        ScrollView sv = (ScrollView) v;
                        View child = sv.getChildAt(0);
                        atTop = sv.getScrollY() <= 0;
                        atBottom = child == null || sv.getScrollY() + sv.getHeight() >= child.getHeight() - 1;
                    }
                    boolean hand = (dy > 12 && atTop) || (dy < -12 && atBottom);
                    v.getParent().requestDisallowInterceptTouchEvent(!hand);
                } else if (event.getAction() == MotionEvent.ACTION_UP
                        || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return false;
            }
        });
    }

    private void loadApps() {
        all.clear();
        PackageManager pm = getPackageManager();
        List<PackageInfo> infos = pm.getInstalledPackages(0);
        for (int i = 0; i < infos.size(); i++) {
            PackageInfo info = infos.get(i);
            if (info.applicationInfo == null) {
                continue;
            }
            Row row = new Row();
            row.pkg = info.packageName;
            CharSequence label = info.applicationInfo.loadLabel(pm);
            row.label = label == null ? info.packageName : label.toString();
            row.system = (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            all.add(row);
        }
        Collections.sort(all, (a, b) -> a.label.compareToIgnoreCase(b.label));
    }

    /** Клоны OxygenOS (user 999) и рабочий профиль (user 10). Основной список их не видит. */
    private void loadClones() {
        new Thread(() -> {
            String out = RootShell.exec(
                    "echo U999\npm list packages --user 999 2>/dev/null\n"
                            + "echo U10\npm list packages --user 10 2>/dev/null\nexit 0\n", 12);
            if (out == null || out.length() == 0) {
                return;
            }
            ArrayList<Row> extra = new ArrayList<Row>();
            int user = -1;
            String[] lines = out.split("\n");
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.startsWith("U999")) {
                    user = 999;
                    continue;
                }
                if (line.startsWith("U10")) {
                    user = 10;
                    continue;
                }
                if (user < 0 || !line.startsWith("package:")) {
                    continue;
                }
                String pkg = line.substring("package:".length()).trim();
                if (!safe(pkg)) {
                    continue;
                }
                boolean dup = false;
                for (int n = 0; n < all.size(); n++) {
                    Row have = all.get(n);
                    if (have.user == user && pkg.equals(have.pkg)) {
                        dup = true;
                        break;
                    }
                }
                if (dup) {
                    continue;
                }
                Row row = new Row();
                row.pkg = pkg;
                row.user = user;
                row.label = labelOf(pkg) + (user == 999 ? " [клон]" : " [работа]");
                row.system = false;
                extra.add(row);
            }
            if (extra.size() == 0) {
                return;
            }
            runOnUiThread(() -> {
                all.addAll(extra);
                Collections.sort(all, (a, b) -> {
                    int by = a.label.compareToIgnoreCase(b.label);
                    if (by != 0) {
                        return by;
                    }
                    return a.user - b.user;
                });
                show();
            });
        }, "clones").start();
    }

    private String labelOf(String pkg) {
        try {
            android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
            CharSequence cs = getPackageManager().getApplicationLabel(info);
            if (cs != null && cs.length() > 0) {
                return cs.toString();
            }
        } catch (Throwable ignored) {
        }
        return pkg;
    }

    private void drainTile(int n) {
        if (n > 40 || isFinishing()) {
            return;
        }
        View host = page != null ? page : getWindow().getDecorView();
        host.postDelayed(() -> {
            String last = TargetStore.get(this, "tile_last", "");
            if (last != null && last.length() > 0) {
                TargetStore.put(this, "tile_last", "");
                appendTerm("\n" + last + (last.endsWith("\n") ? "" : "\n"));
                return;
            }
            drainTile(n + 1);
        }, 2000);
    }

    private static String keyPkg(String key) {
        if (key == null) {
            return "";
        }
        int colon = key.indexOf(':');
        if (colon > 0 && colon < 5) {
            for (int i = 0; i < colon; i++) {
                char c = key.charAt(i);
                if (c < '0' || c > '9') {
                    return key;
                }
            }
            return key.substring(colon + 1);
        }
        return key;
    }

    private static int keyUser(String key) {
        if (key == null) {
            return -1;
        }
        int colon = key.indexOf(':');
        if (colon > 0 && colon < 5) {
            try {
                return Integer.parseInt(key.substring(0, colon));
            } catch (Throwable t) {
                return -1;
            }
        }
        return -1;
    }

    private ArrayList<Row> visible() {
        ArrayList<Row> out = new ArrayList<Row>();
        for (int i = 0; i < all.size(); i++) {
            Row row = all.get(i);
            if (!showSystem && row.system && !picked.contains(row.key())) {
                continue;
            }
            if (query.length() > 0
                    && !row.label.toLowerCase(Locale.ROOT).contains(query)
                    && !row.pkg.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            out.add(row);
        }
        if (on("grant_pin")) {
            java.util.Collections.sort(out, (a, b) -> {
                boolean ap = picked.contains(a.key());
                boolean bp = picked.contains(b.key());
                if (ap != bp) {
                    return ap ? -1 : 1;
                }
                return a.label.compareToIgnoreCase(b.label);
            });
        }
        return out;
    }

    private void show() {
        adapter.notifyDataSetChanged();
    }

    private void probe(int mode) {
        if (granting) {
            appendTerm(Tr.t("Команда занята, ждёт окончания текущей.\n"));
            Toast.makeText(this, Tr.t("Уже выполняется другая команда"), Toast.LENGTH_SHORT).show();
            return;
        }
        granting = true;
        mirrorFile = on("opt_logfile");
        String script;
        String done;
        String title;
        if (mode == 5) {
            script = probeProps();
            done = Tr.t("Свойства сборки готовы");
            title = "свойства сборки";
        } else if (mode == 4) {
            script = popupProbe(true);
            done = Tr.t("Дифф окон готов");
            title = "дифф окон";
        } else if (mode == 3) {
            script = popupProbe(false);
            done = Tr.t("Срез окон готов");
            title = "срез окон";
        } else if (mode == 2) {
            script = probeText();
            done = Tr.t("Текст файлов готов");
            title = "текст файлов";
        } else if (mode == 1) {
            script = probeAfter();
            done = Tr.t("Сравнение готово");
            title = "что изменилось";
        } else {
            script = probeBefore();
            done = Tr.t("Срез до готов");
            title = "срез батареи";
        }
        markLog(title);
        final String body = script;
        new Thread(() -> {
            String error = execRoot(body);
            drainFile();
            runOnUiThread(() -> {
                granting = false;
                if (error != null) {
                    appendTerm(error + "\n");
                    Toast.makeText(this, Tr.t("Срез не запустился"), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, done, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /** Читает только те XML, которые сменились от тумблера. Ничего не пишет. */
    private String probeText() {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"ТЕКСТ ФАЙЛОВ. Ничего не меняю.\"\n");
        out.append("for f in \\\n");
        out.append("  /data/oplus/os/battery/startinfo_white.xml \\\n");
        out.append("  /data/oplus/os/battery/not_restrict.xml \\\n");
        out.append("  /data/oplus/os/battery/allow_prohibit_app.xml \\\n");
        out.append("  /data/oplus/os/battery/power_consum_opt_status.xml \\\n");
        out.append("  /data/oplus/os/battery/doze_wl_local.xml \\\n");
        out.append("  /data/oplus/os/battery/notify_whitelist.xml \\\n");
        out.append("  /data/oplus/os/bpm/bpm.xml \\\n");
        out.append("  /data/oplus/os/bpm/fixedRecord.xml \\\n");
        out.append("  /data/oplus/os/bpm/sys_elsa_config_list.xml\n");
        out.append("do\n");
        out.append("  echo \"==== $f\"\n");
        out.append("  if [ ! -e \"$f\" ]; then echo \"нет\"; continue; fi\n");
        out.append("  ls -li \"$f\"\n");
        out.append("  echo \"HEX $(od -An -tx1 -N 24 \"$f\" 2>/dev/null | tr -d ' \\n')\"\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  echo \"SIZE $sz\"\n");
        out.append("  if [ \"${sz:-0}\" -lt 24000 ]; then echo \"---- ТЕКСТ\"; cat \"$f\"; echo; echo \"---- КОНЕЦ\"; else echo \"большой, текст не печатаю\"; fi\n");
        out.append("done\n");
        out.append("echo \"==== КАТАЛОГ battery\"\n");
        out.append("ls -li /data/oplus/os/battery 2>&1\n");
        out.append("echo \"==== КАТАЛОГ bpm без history\"\n");
        out.append("find /data/oplus/os/bpm -maxdepth 1 -type f -o -maxdepth 1 -type l 2>/dev/null | while read -r f; do ls -li \"$f\"; done\n");
        out.append("exit 0\n");
        return out.toString();
    }

    /** Только чтение. Ищем, что меняет ручной тумблер всплывающих окон из фона. Файлы не пишем. */
    private String popupProbe(boolean after) {
        StringBuilder pkgs = new StringBuilder();
        for (String pkg : picked) {
            if (!safe(pkg)) {
                continue;
            }
            if (pkgs.length() > 0) {
                pkgs.append(' ');
            }
            pkgs.append(pkg);
        }
        if (pkgs.length() == 0) {
            pkgs.append("ru.nickstokes215.testpermissions");
        }
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("SNAP=/data/local/tmp/s1p-popup\n");
        out.append("mkdir -p \"$SNAP\"\n");
        out.append("PKGS='").append(pkgs).append("'\n");
        out.append("SIDE=").append(after ? "after" : "before").append("\n");
        out.append("rm -rf \"$SNAP/$SIDE\"\n");
        out.append("mkdir -p \"$SNAP/$SIDE\"\n");
        out.append("echo \"").append(after ? "СРЕЗ ПОСЛЕ" : "СРЕЗ ДО").append(". Всплывающие окна из фона. Ничего не меняю.\"\n");
        out.append("echo \"ЦЕЛЬ $PKGS\"\n");
        if (!after && picked.size() == 0) {
            out.append("echo \"Отмеченных пакетов нет, смотрю тестовое приложение.\"\n");
        }
        if (after) {
            out.append("logcat -d -v threadtime > \"$SNAP/logcat.txt\" 2>/dev/null\n");
            out.append("echo \"logcat строк $(wc -l < \"$SNAP/logcat.txt\" 2>/dev/null | tr -d ' ')\"\n");
        }
        out.append("for p in $PKGS; do\n");
        out.append("  cmd appops get --user $U \"$p\" > \"$SNAP/$SIDE/appops_$p.txt\" 2>&1\n");
        out.append("  cmd appops get --user $U --uid \"$p\" > \"$SNAP/$SIDE/appopsuid_$p.txt\" 2>&1\n");
        out.append("  dumpsys appops 2>/dev/null | awk -v p=\"$p\" 'index($0, \"Package \" p) {on=1} on {print} on && /^Package / && index($0, p)==0 {exit}' | head -c 400000 > \"$SNAP/$SIDE/dumpsys_$p.txt\"\n");
        out.append("  echo \"снял appops $p\"\n");
        out.append("done\n");
        out.append("settings list system > \"$SNAP/$SIDE/system.txt\" 2>&1\n");
        out.append("settings list secure > \"$SNAP/$SIDE/secure.txt\" 2>&1\n");
        out.append("settings list global > \"$SNAP/$SIDE/global.txt\" 2>&1\n");
        out.append("hashone() {\n");
        out.append("  f=\"$1\"\n");
        out.append("  [ -f \"$f\" ] || return\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  case \"$f\" in */cache/*|*/code_cache/*|*/oat/*) return;; esac\n");
        out.append("  if [ \"${sz:-0}\" -gt 8000000 ]; then echo \"skipbig $sz $f\" >> \"$SNAP/$SIDE/files.txt\"; return; fi\n");
        out.append("  sum=$(sha256sum \"$f\" 2>/dev/null | awk '{print $1}')\n");
        out.append("  echo \"$sum $sz $f\" >> \"$SNAP/$SIDE/files.txt\"\n");
        out.append("}\n");
        out.append(": > \"$SNAP/$SIDE/files.txt\"\n");
        out.append("for d in /data/user/0/com.oplus.securitypermission /data/user_de/0/com.oplus.securitypermission /data/user/0/com.oplus.safecenter /data/user_de/0/com.oplus.safecenter /data/user/0/com.coloros.safecenter /data/user_de/0/com.coloros.safecenter /data/oplus/os/permission /data/oplus/os/safecenter; do\n");
        out.append("  if [ ! -d \"$d\" ]; then echo \"нет $d\"; continue; fi\n");
        out.append("  echo \"хеш $d\"\n");
        out.append("  find \"$d\" -type f 2>/dev/null | while read -r f; do hashone \"$f\"; done\n");
        out.append("done\n");
        out.append("for f in /data/system/appops.xml /data/system/appops.xml.reservecopy /data/system/users/0/appops.xml /data/system/users/0/settings_system.xml /data/system/users/0/settings_secure.xml /data/system/users/0/settings_global.xml; do hashone \"$f\"; done\n");
        if (!after) {
            out.append("touch \"$SNAP/marker\"\n");
            out.append("logcat -c\n");
            out.append("echo \"Дальше один раз включи «Отображать всплывающие окна» у тестового приложения и сразу нажми «Дифф окон». Файлы не меняю.\"\n");
            out.append("exit 0\n");
            return out.toString();
        }
        out.append("if [ ! -d \"$SNAP/before\" ]; then echo \"нет среза ДО. Сначала «Срез окон».\"; exit 0; fi\n");
        out.append("echo \"==== DIFF appops\"\n");
        out.append("for p in $PKGS; do\n");
        out.append("  for kind in appops appopsuid; do\n");
        out.append("    if diff -q \"$SNAP/before/${kind}_$p.txt\" \"$SNAP/after/${kind}_$p.txt\" >/dev/null 2>&1; then echo \"$kind $p без изменений\"; else echo \"---- $kind $p\"; diff -u \"$SNAP/before/${kind}_$p.txt\" \"$SNAP/after/${kind}_$p.txt\" | head -n 160; fi\n");
        out.append("  done\n");
        out.append("  echo \"---- dumpsys $p\"\n");
        out.append("  diff -u \"$SNAP/before/dumpsys_$p.txt\" \"$SNAP/after/dumpsys_$p.txt\" 2>/dev/null | grep -E '^[+-]' | grep -vE '^[+-][+-][+-]|Time=|rejectTime|lastTime|duration=' | head -n 80\n");
        out.append("done\n");
        out.append("echo \"==== DIFF settings\"\n");
        out.append("for ns in system secure global; do\n");
        out.append("  got=$(diff -u \"$SNAP/before/$ns.txt\" \"$SNAP/after/$ns.txt\" 2>/dev/null | grep -E '^[+-]' | grep -vE '^[+-][+-][+-]|s1p_grant' | head -n 40)\n");
        out.append("  if [ -z \"$got\" ]; then echo \"$ns без изменений\"; else echo \"---- $ns\"; echo \"$got\"; fi\n");
        out.append("done\n");
        out.append("echo \"==== ФАЙЛЫ ПО ХЕШУ\"\n");
        out.append("awk 'NR==FNR { if ($1 ~ /^[0-9a-f]{64}$/) a[$3]=$1; next } $1 ~ /^[0-9a-f]{64}$/ { if (a[$3] == \"\") print \"НОВЫЙ\", $3; else if (a[$3] != $1) print \"ИЗМЕНИЛСЯ\", $3 }' \"$SNAP/before/files.txt\" \"$SNAP/after/files.txt\" > \"$SNAP/changed.txt\"\n");
        out.append("if [ ! -s \"$SNAP/changed.txt\" ]; then echo \"по хешу тишина\"; else cat \"$SNAP/changed.txt\"; fi\n");
        out.append("echo \"==== НОВЕЕ МЕТКИ\"\n");
        out.append("find /data/system /data/user/0/com.oplus.securitypermission /data/user_de/0/com.oplus.securitypermission /data/user/0/com.oplus.safecenter /data/user_de/0/com.oplus.safecenter /data/user/0/com.coloros.safecenter /data/user_de/0/com.coloros.safecenter /data/oplus/os/permission /data/oplus/os/safecenter -type f -newer \"$SNAP/marker\" ! -path '*/usagestats/*' ! -path '*/batterystats/*' ! -path '*/dropbox/*' ! -path '*/procstats/*' ! -path '*/netstats/*' ! -path '*/graphicsstats/*' 2>/dev/null | head -n 80 | while read -r f; do sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' '); echo \"$sz $f\"; done\n");
        out.append("echo \"==== СОДЕРЖИМОЕ ИЗМЕНЁННЫХ\"\n");
        out.append("while read -r kind f; do\n");
        out.append("  [ -f \"$f\" ] || continue\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  hd=$(od -An -tx1 -N 12 \"$f\" 2>/dev/null | tr -d ' \\n')\n");
        out.append("  echo \"---- $kind $sz $hd $f\"\n");
        out.append("  case \"$hd\" in\n");
        out.append("    53514c697465*)\n");
        out.append("      if command -v sqlite3 >/dev/null 2>&1; then echo \"таблицы:\"; sqlite3 \"file:$f?mode=ro\" \".tables\" 2>&1 | head -n 20; else echo \"sqlite, sqlite3 нет, не открываю\"; fi;;\n");
        out.append("    3c*|7b*)\n");
        out.append("      if [ \"${sz:-0}\" -lt 12000 ]; then echo \"ТЕКСТ\"; cat \"$f\"; echo; else echo \"текст большой, строки с пакетом:\"; grep -n -F -e ru.nickstokes215.testpermissions -e com.sand.airsos \"$f\" | head -n 40; fi;;\n");
        out.append("    *) echo \"не текст, содержимое не печатаю\";;\n");
        out.append("  esac\n");
        out.append("done < \"$SNAP/changed.txt\"\n");
        out.append("echo \"==== LOGCAT\"\n");
        out.append("grep -iE 'securitypermission|safecenter|appops|background|popup|float|oplus|alert|startActivity' \"$SNAP/logcat.txt\" 2>/dev/null | head -n 160\n");
        out.append("echo \"==== LOGCAT ПАКЕТ\"\n");
        out.append("for p in $PKGS; do grep -F \"$p\" \"$SNAP/logcat.txt\" 2>/dev/null | head -n 40; done\n");
        out.append("echo \"Готово. Это только чтение. Пришли лог от DIFF appops до конца.\"\n");
        out.append("exit 0\n");
        return out.toString();
    }

    private String probeBefore() {
        return probeScript(false);
    }

    private String probeAfter() {
        return probeScript(true);
    }

    /** Только чтение. Имена таблиц не выдумываем: смотрим, какой файл изменился от ручного тумблера. */
    private String probeScript(boolean after) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("SNAP=/data/local/tmp/s1p-battery-snap\n");
        out.append("mkdir -p \"$SNAP\"\n");
        out.append("OUT=$SNAP/").append(after ? "after" : "before").append(".txt\n");
        out.append(": > \"$OUT\"\n");
        out.append("say() { echo \"$1\" | tee -a \"$OUT\"; }\n");
        out.append("say \"").append(after ? "СРЕЗ ПОСЛЕ" : "СРЕЗ ДО").append(". Файлы батареи не меняю.\"\n");
        out.append("for d in /data/user_de/0/com.oplus.battery /data/user/0/com.oplus.battery /data/oplus/os/battery /data/oplus/os/bpm; do\n");
        out.append("  say \"==== КАТАЛОГ $d\"\n");
        out.append("  if [ ! -e \"$d\" ]; then say \"нет\"; continue; fi\n");
        out.append("  ls -ld \"$d\" 2>&1 | tee -a \"$OUT\"\n");
        out.append("  find \"$d\" -maxdepth 3 \\( -type d -o -type f \\) 2>/dev/null | head -n 250 | tee -a \"$OUT\"\n");
        out.append("done\n");
        out.append("say \"==== ПРОВАЙДЕРЫ com.oplus.battery\"\n");
        out.append("dumpsys package com.oplus.battery 2>/dev/null | grep -iE 'Provider|authority|exported' | head -n 120 | tee -a \"$OUT\"\n");
        out.append("say \"==== СЛУЖБЫ\"\n");
        out.append("service list 2>/dev/null | grep -iE 'oplus|athena|hans|battery|bpm|elsa' | head -n 40 | tee -a \"$OUT\"\n");
        out.append("say \"==== ФАЙЛЫ\"\n");
        out.append("find /data/user_de/0/com.oplus.battery /data/user/0/com.oplus.battery /data/oplus/os/battery /data/oplus/os/bpm -path '*/history' -prune -o -type f -print 2>/dev/null | head -n 180 | while read -r f; do\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  mt=$(stat -c %Y \"$f\" 2>/dev/null || echo 0)\n");
        out.append("  sum=$(sha256sum \"$f\" 2>/dev/null | awk '{print $1}')\n");
        out.append("  hd=$(od -An -tx1 -N 16 \"$f\" 2>/dev/null | tr -d ' \\n')\n");
        out.append("  kind=bin\n");
        out.append("  case \"$hd\" in 53514c697465*) kind=sqlite;; 414258*) kind=abx;; 3c3f786d6c*|3c*) kind=xml;; 7b*) kind=json;; esac\n");
        out.append("  say \"$sum $mt $sz $kind $f\"\n");
        out.append("  say \"HEX $f $hd\"\n");
        out.append("done\n");
        if (after) {
            out.append("say \"==== ИЗМЕНИЛИСЬ\"\n");
            out.append("if [ ! -f \"$SNAP/before.txt\" ]; then say \"нет среза ДО. Сначала нажми «Срез батареи».\"; exit 0; fi\n");
            out.append("awk 'NR==FNR { if ($1 ~ /^[0-9a-f]{64}$/ && $5 ~ /^\\//) a[$5]=$1; next } $1 ~ /^[0-9a-f]{64}$/ && $5 ~ /^\\// { if (a[$5] != $1) print \"ИЗМЕНИЛСЯ\", $5, \"было=\" a[$5], \"стало=\" $1 }' \"$SNAP/before.txt\" \"$SNAP/after.txt\" | tee -a \"$OUT\"\n");
            out.append("say \"Готово. Пришли этот лог. Имена таблиц возьму из него, не из догадки.\"\n");
        } else {
            out.append("say \"Дальше вручную переключи «Разрешить фоновую активность» у одного приложения и нажми «Что изменилось».\"\n");
        }
        out.append("exit 0\n");
        return out.toString();
    }

    private void confirmRevoke() {
        if (picked.size() == 0) {
            Toast.makeText(this, getString(R.string.revoke_need), Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder names = new StringBuilder();
        boolean system = false;
        int n = 0;
        for (String pkg : picked) {
            String label = pkg;
            try {
                android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
                if ((info.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) {
                    system = true;
                }
                CharSequence cs = getPackageManager().getApplicationLabel(info);
                if (cs != null && cs.length() > 0) {
                    label = cs.toString();
                }
            } catch (Throwable ignored) {
            }
            if (n > 0) {
                names.append('\n');
            }
            names.append("• ").append(label).append("\n  ").append(pkg);
            n++;
            if (n >= 12) {
                names.append("\n… и ещё ").append(picked.size() - n);
                break;
            }
        }
        String message = getString(R.string.revoke_message, names.toString());
        if (system) {
            message = message + getString(R.string.revoke_system);
        }
        try {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.revoke_title))
                    .setMessage(message + "\n\n" + Tr.t("Снимутся опасные разрешения, режимы appops, белый список батареи и строки Oxygen только этих пакетов, слушатель уведомлений, спецвозможности, администратор, ссылки «всегда», белый список трафика и автозапуск Oxygen. Данные не стираются, пакет не удаляется. Если приложение сейчас само держит VPN, его туннель может оборваться. Чужой VPN не трогается. Интерфейс и телефон эта кнопка не перезапускает."))
                    .setPositiveButton(Tr.t("Отозвать"), (d, w) -> revoke(false))
                    .setNegativeButton(Tr.t("Отмена"), null)
                    .create();
            track(dialog, "revoke");
            dialog.setOnShowListener(d -> dressPair(dialog));
            dialog.show();
        } catch (Throwable t) {
            appendTerm("Окно подтверждения не открылось: " + t.getClass().getSimpleName()
                    + " " + t.getMessage() + "\n");
            revoke(false);
        }
    }

    private void revoke(boolean only) {
        if (granting || grantBusy) {
            return;
        }
        if (picked.size() == 0) {
            Toast.makeText(this, getString(R.string.revoke_need), Toast.LENGTH_SHORT).show();
            return;
        }
        granting = true;
        grantBusy = true;
        mirrorFile = on("opt_logfile");
        Toast.makeText(this, getString(R.string.toast_started), Toast.LENGTH_SHORT).show();
        scrollToTerm();
        markLog("отзыв");
        pendingDrop.clear();
        final ArrayList<String> frozen = new ArrayList<String>(picked);
        new Thread(() -> {
            String body;
            try {
                body = revokeScript(frozen, only);
            } catch (Throwable t) {
                finishJob(Tr.t("Сборка отзыва упала: ") + t.getClass().getSimpleName()
                        + " " + t.getMessage() + "\n", frozen, new ArrayList<String>(pendingDrop), false, false);
                return;
            }
            String error = execRoot(body);
            drainFile();
            finishJob(error, frozen, new ArrayList<String>(pendingDrop), false, true);
        }).start();
    }

    /** Снимает только то, что сейчас включено тумблерами. Остальное не трогает. */
    private void appendSelective(StringBuilder out, String pkg, PackageInfo info) {
        out.append("echo \"ВЫБОРОЧНО ").append(pkg).append("\"\n");
        if (on("opt_runtime") && info.requestedPermissions != null) {
            for (int i = 0; i < info.requestedPermissions.length; i++) {
                String perm = info.requestedPermissions[i];
                if (!safePerm(perm) || !grantThis(perm)) {
                    continue;
                }
                out.append("pm revoke --user $U ").append(pkg).append(' ').append(perm).append(" >/dev/null 2>&1 || true\n");
                out.append("echo \"REVOKED ").append(pkg).append(' ').append(perm).append("\"\n");
            }
        }
        if (on("opt_alarm") || on("opt_special")) {
            out.append("cmd appops set --user $U ").append(pkg).append(" SCHEDULE_EXACT_ALARM default >/dev/null 2>&1 || true\n");
            out.append("echo \"ALARM ").append(pkg).append(" default\"\n");
        }
        if (on("opt_fsi") || on("opt_special")) {
            out.append("cmd appops set --user $U ").append(pkg).append(" USE_FULL_SCREEN_INTENT default >/dev/null 2>&1 || true\n");
            out.append("cmd appops set --user $U ").append(pkg).append(" TURN_SCREEN_ON default >/dev/null 2>&1 || true\n");
            out.append("echo \"FSI ").append(pkg).append(" default\"\n");
        }
        if (on("opt_popup")) {
            out.append("cmd appops set --user $U ").append(pkg).append(" SYSTEM_ALERT_WINDOW ignore >/dev/null 2>&1 || true\n");
            out.append("cmd appops set --user $U ").append(pkg).append(" BACKGROUND_START_ACTIVITY ignore >/dev/null 2>&1 || true\n");
            out.append("echo \"POPUP ").append(pkg).append(" ignore\"\n");
        }
        if (on("opt_vpn")) {
            out.append("cmd appops set --user $U ").append(pkg).append(" ACTIVATE_VPN default >/dev/null 2>&1 || true\n");
            out.append("echo \"VPN ").append(pkg).append(" default\"\n");
        }
        if (on("opt_restricted")) {
            out.append("cmd appops set --user $U ").append(pkg).append(" ACCESS_RESTRICTED_SETTINGS default >/dev/null 2>&1 || true\n");
            out.append("echo \"RESTRICTED ").append(pkg).append(" default\"\n");
        }
        if (on("opt_idle") || on("opt_hibernate")) {
            out.append("cmd appops set --user $U ").append(pkg).append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED default >/dev/null 2>&1 || true\n");
            out.append("cmd app_hibernation set-state --user $U ").append(pkg).append(" true >/dev/null 2>&1 || true\n");
            out.append("echo \"HIBERNATE ").append(pkg).append("\"\n");
        }
        if (on(BATTERY)) {
            out.append("dumpsys deviceidle whitelist -").append(pkg).append(" >/dev/null 2>&1 || true\n");
            out.append("cmd deviceidle whitelist -").append(pkg).append(" >/dev/null 2>&1 || true\n");
            out.append("oxy_drop /data/oplus/os/battery/startinfo_white.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/battery/not_restrict.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/battery/allow_prohibit_app.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/bpm/bpm.xml ").append(pkg).append('\n');
            out.append("echo \"BATTERY ").append(pkg).append(" снят\"\n");
        }
        if (on("opt_listener")) {
            out.append("drop_setting enabled_notification_listeners ").append(pkg).append("/\n");
        }
        if (on("opt_access")) {
            out.append("drop_setting enabled_accessibility_services ").append(pkg).append("/\n");
        }
        if (on("opt_admin") && info.receivers != null) {
            for (int i = 0; i < info.receivers.length; i++) {
                android.content.pm.ActivityInfo receiver = info.receivers[i];
                if (receiver == null || receiver.permission == null
                        || !receiver.permission.contains("BIND_DEVICE_ADMIN")
                        || !safeClass(receiver.name)) {
                    continue;
                }
                out.append("dpm remove-active-admin --user $U ").append(pkg).append('/').append(receiver.name)
                        .append(" >/dev/null 2>&1 || true\n");
            }
        }
        if (on("opt_links")) {
            out.append("pm set-app-links --user $U ").append(pkg).append(" ask >/dev/null 2>&1 || true\n");
            out.append("echo \"LINKS ").append(pkg).append(" спрашивать\"\n");
        }
    }

    /** Сброс прав до состояния свежей установки. Данные пакета не чистит. */
    private String revokeScript(ArrayList<String> pkgs, boolean only) {
        StringBuilder out = new StringBuilder();
        PackageManager pm = getPackageManager();
        out.append("U=").append(userNow()).append("\n");
        out.append("set +e\n");
        out.append("echo \"ОТЗЫВ НАЧАЛ\"\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("nperm=0\nnreset=0\noplusreload=0\n");
        out.append("drop_setting() {\n");
        out.append("  key=\"$1\"\n");
        out.append("  prefix=\"$2\"\n");
        out.append("  cur=$(settings get secure \"$key\" 2>/dev/null)\n");
        out.append("  if [ \"$cur\" = \"null\" ] || [ -z \"$cur\" ]; then echo \"CHECK $key пусто\"; return; fi\n");
        out.append("  new=\"\"\n");
        out.append("  rest=\"$cur\"\n");
        out.append("  while [ -n \"$rest\" ]; do\n");
        out.append("    case \"$rest\" in\n");
        out.append("      *:*) c=${rest%%:*}; rest=${rest#*:} ;;\n");
        out.append("      *) c=\"$rest\"; rest=\"\" ;;\n");
        out.append("    esac\n");
        out.append("    case \"$c\" in\n");
        out.append("      \"$prefix\"*) echo \"УБРАЛ $key $c\" ;;\n");
        out.append("      *) new=\"${new:+$new:}$c\" ;;\n");
        out.append("    esac\n");
        out.append("  done\n");
        out.append("  settings put secure \"$key\" \"$new\"\n");
        out.append("  echo \"CHECK $key ${new:-пусто}\"\n");
        out.append("}\n");
        out.append("oxy_drop() {\n");
        out.append("  f=\"$1\"\n");
        out.append("  p=\"$2\"\n");
        out.append("  if [ ! -f \"$f\" ]; then echo \"OXYGEN нет $f\"; return; fi\n");
        out.append("  pe=$(printf '%s' \"$p\" | sed 's/\\./\\\\./g')\n");
        out.append("  tmp=/data/local/tmp/s1p-revoke.xml\n");
        out.append("  sed -e \"s|<p att=\\\"$pe\\\" />||g\" -e \"s|<p att=\\\"$pe\\\"/>||g\" -e \"s|<allow>$pe</allow>||g\" -e \"s|<p pkg=\\\"$pe\\\" isClick=\\\"true\\\" />||g\" -e \"s|<$pe>[0-9]*</$pe>||g\" \"$f\" > \"$tmp\" || { echo \"OXYGEN sed $f\"; return; }\n");
        out.append("  if cmp -s \"$f\" \"$tmp\"; then echo \"OXYGEN нет пакета $f\"; rm -f \"$tmp\"; return; fi\n");
        out.append("  cat \"$tmp\" > \"$f\"\n");
        out.append("  rm -f \"$tmp\"\n");
        out.append("  oplusreload=1\n");
        out.append("  echo \"OXYGEN убрал $p из $f\"\n");
        out.append("}\n");
        for (String key : pkgs) {
            String pkg = keyPkg(key);
            int own = keyUser(key);
            if (!safe(pkg)) {
                continue;
            }
            if (own >= 0) {
                out.append("U=").append(own).append("\n");
            }
            if (corePackage(pkg)) {
                out.append("echo \"SKIP ").append(pkg).append(" системное ядро не обнуляю\"\n");
                continue;
            }
            PackageInfo info = null;
            try {
                info = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES
                        | PackageManager.GET_RECEIVERS);
            } catch (Throwable ignored) {
            }
            if (info == null) {
                pendingDrop.add(key);
                out.append("echo \"SKIP ").append(pkg).append(" пакета нет, галочку снимаю\"\n");
                continue;
            }
            out.append("echo \"==== ").append(pkg).append("\"\n");
            if (only) {
                appendSelective(out, pkg, info);
                continue;
            }
            if (info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (!safePerm(perm)) {
                        continue;
                    }
                    out.append("out=$(pm revoke --user $U ").append(pkg).append(' ').append(perm).append(" 2>&1) || true\n");
                    out.append("if [ -z \"$out\" ]; then echo \"REVOKED ").append(pkg).append(' ').append(perm)
                            .append("\"; nperm=$((nperm+1)); ");
                    out.append("elif echo \"$out\" | grep -q -e 'not a changeable' -e 'not a runtime'; then echo \"NOTE ")
                            .append(pkg).append(' ').append(perm).append(" тип не снимается, как у свежей установки\"; ");
                    out.append("else echo \"pm revoke ").append(pkg).append(' ').append(perm)
                            .append("\"; echo \"$out\" | head -n 2; fi\n");
                }
            }
            out.append("echo \"+ сброс режимов ").append(pkg).append("\"\n");
            out.append("cmd appops reset --user $U ").append(pkg).append(" >/dev/null 2>&1 || true\n");
            out.append("appops reset ").append(pkg).append(" >/dev/null 2>&1 || true\n");
            out.append("echo \"RESET ").append(pkg).append("\"\n");
            out.append("nreset=$((nreset+1))\n");
            out.append("dumpsys deviceidle whitelist -").append(pkg).append(" >/dev/null 2>&1 || true\n");
            out.append("cmd deviceidle whitelist -").append(pkg).append(" >/dev/null 2>&1 || true\n");
            out.append("wl=$(dumpsys deviceidle whitelist 2>/dev/null)\n");
            out.append("case \"$wl\" in *").append(pkg).append("*) echo \"CHECK whitelist ").append(pkg)
                    .append(" ещё в списке\";; *) echo \"CHECK whitelist ").append(pkg).append(" нет\";; esac\n");
            out.append("oxy_drop /data/oplus/os/battery/startinfo_white.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/battery/not_restrict.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/battery/allow_prohibit_app.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/battery/power_consum_opt_status.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/bpm/bpm.xml ").append(pkg).append('\n');
            out.append("oxy_drop /data/oplus/os/bpm/fixedRecord.xml ").append(pkg).append('\n');
            out.append("drop_setting enabled_notification_listeners ").append(pkg).append("/\n");
            out.append("drop_setting enabled_accessibility_services ").append(pkg).append("/\n");
            out.append("left=$(settings get secure enabled_accessibility_services 2>/dev/null)\n");
            out.append("if [ -z \"$left\" ] || [ \"$left\" = \"null\" ]; then settings put secure accessibility_enabled 0; echo \"CHECK accessibility_enabled 0\"; fi\n");
            if (info.receivers != null) {
                for (int i = 0; i < info.receivers.length; i++) {
                    android.content.pm.ActivityInfo receiver = info.receivers[i];
                    if (receiver == null || receiver.permission == null
                            || !receiver.permission.contains("BIND_DEVICE_ADMIN")
                            || !safeClass(receiver.name)) {
                        continue;
                    }
                    String component = pkg + "/" + receiver.name;
                    out.append("dpm remove-active-admin --user $U ").append(component).append(" 2>&1 | head -n 2 || true\n");
                    out.append("echo \"ADMIN ").append(component).append("\"\n");
                }
            }
            out.append("pm set-app-links --user $U ").append(pkg).append(" ask >/dev/null 2>&1 || true\n");
            out.append("pm set-app-links-allowed --user $U --package ").append(pkg).append(" false >/dev/null 2>&1 || true\n");
            out.append("pm set-app-links-user-selection --user $U --package ").append(pkg).append(" false all >/dev/null 2>&1 || true\n");
            out.append("echo \"LINKS ").append(pkg).append(" спрашивать\"\n");
            out.append("uid=$(cmd package list packages -U --user $U ").append(pkg)
                    .append(" | sed -n 's/.*uid://p' | tr -d '[:space:]')\n");
            out.append("if [ -n \"$uid\" ]; then cmd netpolicy remove restrict-background-whitelist \"$uid\" >/dev/null 2>&1 || true; echo \"TRAFFIC ").append(pkg).append(" снят\"; fi\n");
            out.append("content call --uri content://com.oplus.safecenter.provider.permission --method setStartupState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:0 >/dev/null 2>&1 || true\n");
            out.append("content call --uri content://com.oplus.safecenter.provider.permission --method setAssociatedStartState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:0 >/dev/null 2>&1 || true\n");
            out.append("content call --uri content://com.oplus.safecenter.provider.permission --method setLockScreenState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:0 >/dev/null 2>&1 || true\n");
            out.append("pm revoke --user $U ").append(pkg).append(" android.permission.ACCESS_NOTIFICATION_POLICY >/dev/null 2>&1 || true\n");
            out.append("echo \"DATA ").append(pkg).append(" не стирал\"\n");
        }
        out.append("if [ \"$oplusreload\" = 1 ]; then am force-stop com.oplus.battery >/dev/null 2>&1 || true; echo \"OXYGEN процессы батареи перезапущены\"; fi\n");
        out.append("echo \"RESULT отозвано пакетов $nreset, разрешений $nperm\"\n");
        out.append("echo \"ОТЗЫВ КОНЕЦ\"\n");
        out.append("exit 0\n");
        return out.toString();
    }

    /** Ядро, без которого телефон не живёт. Обычное системное приложение эта проверка не закрывает. */
    private static boolean corePackage(String pkg) {
        return "android".equals(pkg)
                || "com.android.systemui".equals(pkg)
                || "com.android.settings".equals(pkg)
                || "com.android.phone".equals(pkg)
                || "com.android.server.telecom".equals(pkg)
                || "com.oplus.systemui".equals(pkg)
                || "com.android.providers.settings".equals(pkg);
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        return lp;
    }

    /** Две кнопки диалога: обводка, по центру, не системные плоские. */
    private void dressPair(AlertDialog dialog) {
        int[] which = {AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE};
        for (int i = 0; i < which.length; i++) {
            Button button = dialog.getButton(which[i]);
            if (button == null) {
                continue;
            }
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Look.card);
            bg.setCornerRadius(dp(18));
            bg.setStroke(dp(1), which[i] == AlertDialog.BUTTON_POSITIVE ? Look.accent : Look.line);
            button.setBackground(bg);
            button.setTextColor(Look.text);
            button.setAllCaps(false);
            button.setMinHeight(dp(44));
            android.view.ViewGroup.LayoutParams raw = button.getLayoutParams();
            if (raw instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
                lp.width = 0;
                lp.weight = 1f;
                lp.leftMargin = i == 0 ? dp(8) : dp(6);
                lp.rightMargin = dp(8);
                lp.topMargin = dp(4);
                lp.bottomMargin = dp(8);
                button.setLayoutParams(lp);
            }
            if (button.getParent() instanceof LinearLayout) {
                ((LinearLayout) button.getParent()).setGravity(android.view.Gravity.CENTER);
            }
        }
    }

    private void confirmGrant() {
        if (picked.size() == 0) {
            Toast.makeText(this, Tr.t("Сначала отметь приложения"), Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder names = new StringBuilder();
        int n = 0;
        for (String pkg : picked) {
            String label = pkg;
            try {
                android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
                CharSequence cs = getPackageManager().getApplicationLabel(info);
                if (cs != null && cs.length() > 0) {
                    label = cs.toString();
                }
            } catch (Throwable ignored) {
            }
            if (n > 0) {
                names.append('\n');
            }
            names.append("• ").append(label).append("\n  ").append(pkg);
            n++;
            if (n >= 12) {
                names.append("\n… и ещё ").append(picked.size() - n);
                break;
            }
        }
        try {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(Tr.t("Выдать права"))
                    .setMessage(Tr.t("Отмеченным приложениям запишутся запрошенные права, режимы appops и, если тумблер батареи включён, исключение из энергосбережения. Данные приложений не сотрутся, пакеты не удалятся, системные приложения не пропадут из списка.\n\n") + names)
                    .setPositiveButton(Tr.t("Выдать"), (d, w) -> grant())
                    .setNegativeButton(Tr.t("Отмена"), null)
                    .create();
            track(dialog, "grant");
            dialog.setOnShowListener(d -> dressPair(dialog));
            dialog.show();
        } catch (Throwable t) {
            appendTerm("Окно подтверждения не открылось: " + t.getClass().getSimpleName()
                    + " " + t.getMessage() + "\n");
            grant();
        }
    }

    private void grant() {
        if (granting || grantBusy) {
            return;
        }
        if (picked.size() == 0) {
            Toast.makeText(this, Tr.t("Сначала отметь приложения"), Toast.LENGTH_SHORT).show();
            return;
        }
        granting = true;
        grantBusy = true;
        mirrorFile = on("opt_logfile");
        Toast.makeText(this, getString(R.string.toast_started), Toast.LENGTH_SHORT).show();
        scrollToTerm();
        markLog("выдача");
        boolean battery = on(BATTERY);
        pendingDrop.clear();
        final ArrayList<String> frozen = new ArrayList<String>(picked);
        new Thread(() -> {
            String script;
            try {
                script = script(battery, frozen);
            } catch (Throwable t) {
                finishJob(Tr.t("Сборка команды упала: ") + t.getClass().getSimpleName()
                        + " " + t.getMessage() + "\n", frozen, new ArrayList<String>(pendingDrop), true, false);
                return;
            }
            String error = execRoot(script);
            drainFile();
            finishJob(error, frozen, new ArrayList<String>(pendingDrop), true, true);
        }).start();
    }

    /** Конец выдачи или отзыва. Садится на живой экран, если телефон успели сложить. */
    private void finishJob(String error, ArrayList<String> frozen, ArrayList<String> drop, boolean grant, boolean ran) {
        GrantActivity host = live != null ? live : this;
        host.runOnUiThread(() -> {
            GrantActivity now = live != null ? live : host;
            grantBusy = false;
            now.granting = false;
            if (error != null) {
                now.appendTerm(error.endsWith("\n") ? error : error + "\n");
                if (grant && now.mirrorFile) {
                    synchronized (now.fileBuf) {
                        now.fileBuf.append(error).append('\n');
                    }
                    now.drainFile();
                }
                Toast.makeText(now, grant ? Tr.t("Выдача не запустилась") : Tr.t("Отзыв не запустился"), Toast.LENGTH_LONG).show();
            } else {
                if (drop != null && !drop.isEmpty()) {
                    now.picked.removeAll(drop);
                    now.save();
                }
                if (grant) {
                    now.previously.addAll(frozen);
                    if (now.on("grant_keep_prev")) {
                        StringBuilder sb = new StringBuilder();
                        for (String s : now.previously) {
                            if (sb.length() > 0) sb.append(",");
                            sb.append(s);
                        }
                        TargetStore.put(now, "grant_previously", sb.toString());
                    } else {
                        now.previously.clear();
                        TargetStore.put(now, "grant_previously", "");
                    }
                } else {
                    now.previously.removeAll(frozen);
                    StringBuilder sb = new StringBuilder();
                    for (String s : now.previously) {
                        if (sb.length() > 0) {
                            sb.append(',');
                        }
                        sb.append(s);
                    }
                    TargetStore.put(now, "grant_previously", sb.toString());
                }
                now.show();
            }
            if (ran) {
                now.keptDialog = "summary";
                now.showSummary();
            }
        });
    }

    private void appendTerm(String chunk) {
        if (chunk == null || chunk.length() == 0) {
            return;
        }
        String body = chunk;
        if (!body.startsWith("[")) {
            String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date());
            body = "[" + stamp + "] " + body;
        }
        termLog.append(body);
        if (termLog.length() > 240000) {
            termLog.delete(0, termLog.length() - 200000);
        }
        GrantActivity target = live != null ? live : this;
        target.runOnUiThread(() -> {
            GrantActivity now = live != null ? live : target;
            if (now.term == null) {
                return;
            }
            try {
                now.term.setText(termLog.toString());
                if (now.termScroll != null) {
                    now.termScroll.post(() -> now.termScroll.fullScroll(View.FOCUS_DOWN));
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private String script(boolean battery, ArrayList<String> pkgs) {
        StringBuilder out = new StringBuilder();
        out.append("U=").append(userNow()).append("\n");
        out.append("ok=0\nbad=0\nsysdead=0\nseq=0\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("echo \"ctx $(id -Z 2>/dev/null || true)\"\n");
        out.append("echo \"OPTS обычные:").append(on("opt_runtime") ? "да" : "нет")
                .append(" спец:").append(on("opt_special") ? Tr.t("да") : Tr.t("нет"))
                .append(" батарея:").append(battery ? Tr.t("да") : Tr.t("нет"))
                .append(" простой:").append(on("opt_idle") ? Tr.t("да") : Tr.t("нет"))
                .append(" окна:").append(on("opt_popup") ? Tr.t("да") : Tr.t("нет"))
                .append(" уведомления:").append(on("opt_listener") ? Tr.t("да") : Tr.t("нет"))
                .append(" доступность:").append(on("opt_access") ? Tr.t("да") : Tr.t("нет"))
                .append(" vpn:").append(on("opt_vpn") ? Tr.t("да") : Tr.t("нет"))
                .append(" админ:").append(on("opt_admin") ? Tr.t("да") : Tr.t("нет"))
                .append(" ссылки:").append(on("opt_links") ? Tr.t("да") : Tr.t("нет"))
                .append("\"\n");
        out.append("hitone() {\n");
        out.append("  got=$(cmd appops get --user $U \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  ugot=$(cmd appops get --user $U --uid \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  case \"$ugot\" in *\"Uid mode: $2: allow\"*|*\"Uid mode:$2: allow\"*|*\"Uid mode: $2:allow\"*) return 0;; esac\n");
        out.append("  case \"$got\" in *\"Uid mode: $2: allow\"*|*\"Uid mode:$2: allow\"*) return 0;; esac\n");
        out.append("  stripped=$(printf '%s' \"$got $ugot\" | sed \"s/[Dd]efault mode: *$2: *[A-Za-z]*//g\")\n");
        out.append("  case \"$stripped\" in *\"$2: allow\"*|*\"" + "$2:allow\"*) return 0;; esac\n");
        out.append("  return 1\n");
        out.append("}\n");
        out.append("hit() {\n");
        out.append("  hitone \"$1\" \"$2\" && return 0\n");
        out.append("  if [ -n \"$3\" ] && [ \"$3\" != \"-\" ]; then hitone \"$1\" \"$3\" && return 0; fi\n");
        out.append("  return 1\n");
        out.append("}\n");
        out.append("runtry() {\n");
        out.append("  echo \"+ $*\"\n");
        out.append("  out=$(\"$@\" 2>&1) || true\n");
        out.append("  if [ -n \"$out\" ]; then echo \"$out\" | head -n 3; fi\n");
        out.append("}\n");
        out.append("ask() {\n");
        out.append("  if [ \"$sysdead\" = 1 ]; then return 1; fi\n");
        out.append("  seq=$((seq+1))\n");
        out.append("  settings put global s1p_grant_out WAIT\n");
        out.append("  echo \"+ system $*\"\n");
        out.append("  settings put global s1p_grant \"$* allow $seq\"\n");
        out.append("  i=0\n");
        out.append("  while [ \"$i\" -lt 24 ]; do\n");
        out.append("    got=$(settings get global s1p_grant_out 2>/dev/null)\n");
        out.append("    case \"$got\" in OK*\" $seq\") echo \"  $got\"; return 0;; ERR*) echo \"  $got\"; return 1;; esac\n");
        out.append("    i=$((i+1))\n");
        out.append("    sleep 0.15\n");
        out.append("  done\n");
        out.append("  echo \"  system нет ответа. В LSPosed отметь android и перезагрузи телефон.\"\n");
        out.append("  sysdead=1\n");
        out.append("  return 1\n");
        out.append("}\n");
        out.append("echo \"+ проверка системного процесса\"\n");
        out.append("ask PING x x\n");
        out.append("if [ \"$sysdead\" = 1 ]; then\n");
        out.append("  echo \"+ перезапуск Настроек, чтобы системный процесс ответил\"\n");
        out.append("  am force-stop com.android.settings >/dev/null 2>&1 || true\n");
        out.append("  if am start -a android.settings.SETTINGS >/dev/null 2>&1; then\n");
        out.append("    sleep 2\n");
        out.append("    sysdead=0\n");
        out.append("    ask PING x x\n");
        out.append("    input keyevent 4 >/dev/null 2>&1 || true\n");
        out.append("  fi\n");
        out.append("fi\n");
        out.append("oldmon=$(getprop persist.sys.permission_monitor.enable 2>/dev/null || true)\n");
        out.append("echo \"CHECK prop persist.sys.permission_monitor.enable=${oldmon:-пусто}\"\n");
        out.append("restoremon=0\n");
        out.append("if [ -n \"$oldmon\" ] && [ \"$oldmon\" != \"0\" ]; then\n");
        out.append("  setprop persist.sys.permission_monitor.enable 0 || true\n");
        out.append("  echo \"+ мониторинг разрешений на время выдачи: 0\"\n");
        out.append("  restoremon=1\n");
        out.append("fi\n");
        out.append("force() {\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  ask SET \"$1\" \"$2\" \"$3\" \"$4\"\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  if [ \"$4\" != \"-\" ]; then ask GRANT \"$1\" \"$4\"; fi\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry cmd appops set --user $U \"$1\" \"$2\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry cmd appops set --user $U --uid \"$1\" \"$2\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry cmd appops set --user $U \"$1\" \"$3\" allow\n");
        out.append("  runtry cmd appops set --user $U --uid \"$1\" \"$3\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry appops set \"$1\" \"$2\" allow\n");
        out.append("  runtry appops set --uid \"$1\" \"$2\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry su 1000 -c \"cmd appops set --user $U --uid $1 $2 allow\"\n");
        out.append("  runtry su 1000 -c \"cmd appops set --user $U $1 $3 allow\"\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry appops set \"$1\" \"$3\" allow\n");
        out.append("  runtry appops set --uid \"$1\" \"$3\" allow\n");
        out.append("  runtry su 1000 -c \"appops set --uid $1 $2 allow\"\n");
        out.append("  runtry su 1000 -c \"cmd appops set --user $U --uid $1 $3 allow\"\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  if [ \"$4\" != \"-\" ]; then runtry pm grant --user $U \"$1\" \"$4\"; fi\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  case \"$out\" in *\"not a changeable\"*) echo \"SKIP $1 $2 pm grant этот тип не меняет. Это не камера и не микрофон. На чистом Android хватает appops. На OxygenOS своя страница часто этот режим не читает, галочка остаётся пустой.\"; return;; esac\n");
        out.append("  left=$(cmd appops get --user $U \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  uleft=$(cmd appops get --user $U --uid \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  echo \"FAIL $1 $2 режим не allow. $left | uid $uleft\"\n");
        out.append("  if [ \"$4\" != \"-\" ]; then\n");
        out.append("    case \" $req \" in *\" $4 \"*) echo \"WHY $1 $2 право в манифесте есть, запись не закрепилась.\";; *) echo \"WHY $1 $2 в манифесте приложения этого права нет. Пункта в Настройках не будет.\";; esac\n");
        out.append("  fi\n");
        out.append("  bad=$((bad+1))\n");
        out.append("}\n");
        out.append("echo \"NOTE KernelSU не принимает su --context, а runcon в домен shell ему запрещён. Эти попытки всегда падали, их больше нет. Рабочие appops, pm grant и su 1000 остались.\"\n");
        out.append("echo \"NOTE корзину 5 вручную ставить нельзя. Её ставит сам Android после белого списка.\"\n");
        if (battery) {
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
        }
        out.append("echo \"WHY энергосбережение: белый список Android страница OxygenOS не читает. Тумблер живёт в XML /data/oplus/os/battery. Дописываем пакет в те же файлы, заводские списки не трогаем.\"\n");
        out.append("echo \"+ службы батареи и фона\"\n");
        out.append("service list 2>/dev/null | grep -iE 'oplus|hans|athena|battery|power' | head -n 20\n");
        out.append("echo \"NOTE всплывающие окна из фона на этом телефоне — режим BACKGROUND_START_ACTIVITY. Дифф ручного тумблера сменил его с ignore на allow. XML не трогаю.\"\n");
        out.append("echo \"NOTE VPN: ставится appops ACTIVATE_VPN allow. Это не MANAGE_VPN и не CONTROL_VPN. На OxygenOS 15 проверка тестера — VpnService.prepare вернул null. На чистом AOSP та же команда может не заменить ручной диалог VPN. Если VERIFY FAIL, режим не встал: молчаливого обхода нет.\"\n");
        PackageManager pm = getPackageManager();
        for (String key : pkgs) {
            String pkg = keyPkg(key);
            int own = keyUser(key);
            if (!safe(pkg)) {
                continue;
            }
            if (own >= 0) {
                out.append("U=").append(own).append("\n");
                out.append("echo \"user $U ").append(pkg).append("\"\n");
            }
            PackageInfo info = null;
            try {
                info = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES
                        | PackageManager.GET_RECEIVERS);
            } catch (Throwable ignored) {
            }
            if (info == null) {
                if (own > 0) {
                    String body = GrantEngine.script(pkg, own, false);
                    if (body.endsWith("exit 0\n")) {
                        body = body.substring(0, body.length() - "exit 0\n".length());
                    }
                    out.append("echo \"КЛОН ").append(pkg).append(" манифест user 0 не виден, общий скрипт\"\n");
                    out.append(body);
                    continue;
                }
                pendingDrop.add(key);
                out.append("echo \"SKIP ").append(pkg).append(" пакета нет, галочку снимаю\"\n");
                continue;
            }
            if (on("opt_runtime") && info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (!safePerm(perm) || !grantThis(perm)) {
                        continue;
                    }
                    out.append("out=$(pm grant --user $U ").append(pkg).append(' ').append(perm)
                            .append(" 2>&1) || true\n");
                    out.append("if [ -z \"$out\" ]; then echo \"OK pm ").append(pkg).append(' ').append(perm).append("\"; ");
                    out.append("pm set-permission-flags --user $U ").append(pkg).append(' ').append(perm)
                            .append(" user-set >/dev/null 2>&1 || true; ");
                    out.append("elif echo \"$out\" | grep -q 'not a changeable'; then echo \"NOTE ").append(pkg).append(' ')
                            .append(perm).append(" pm grant этот тип не ставит\"; ");
                    out.append("else echo \"pm ").append(pkg).append(' ').append(perm)
                            .append("\"; echo \"$out\" | head -n 2; fi\n");
                }
            }
            StringBuilder requested = new StringBuilder();
            if (info != null && info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (!safePerm(perm)) {
                        continue;
                    }
                    if (requested.length() > 0) {
                        requested.append(' ');
                    }
                    requested.append(perm);
                }
            }
            out.append("req=\"").append(requested).append("\"\n");
            for (int i = 0; i < OPS.length; i++) {
                if (!wantOp(OPS[i][0])) {
                    continue;
                }
                out.append("force ").append(pkg).append(' ')
                        .append(OPS[i][0]).append(' ')
                        .append(OPS[i][1]).append(' ')
                        .append(OPS[i][2]).append('\n');
            }
            out.append("echo \"VERIFY ").append(pkg).append("\"\n");
            for (int i = 0; i < OPS.length; i++) {
                if (!wantOp(OPS[i][0])) {
                    continue;
                }
                out.append("if hit ").append(pkg).append(' ')
                        .append(OPS[i][0]).append(' ')
                        .append(OPS[i][1])
                        .append("; then echo \"VERIFY OK ").append(OPS[i][0]).append("\"; else ");
                if ("-".equals(OPS[i][2])) {
                    out.append("echo \"VERIFY FAIL ").append(OPS[i][0])
                            .append(" это режим appops, не пункт манифеста. Запись осталась default.\"; ");
                } else {
                    out.append("case \" $req \" in *\" ").append(OPS[i][2])
                            .append(" \"*) echo \"VERIFY FAIL ").append(OPS[i][0])
                            .append(" в манифесте есть, режим остался default\";; *) echo \"VERIFY FAIL ")
                            .append(OPS[i][0]).append(" в манифесте нет, пункта в Настройках не будет\";; esac; ");
                }
                out.append("fi\n");
            }
            if (on("opt_listener") && info.services != null) {
                for (int i = 0; i < info.services.length; i++) {
                    ServiceInfo service = info.services[i];
                    if (service == null || service.permission == null
                            || !service.permission.contains("BIND_NOTIFICATION_LISTENER_SERVICE")
                            || !safeClass(service.name)) {
                        continue;
                    }
                    String component = pkg + "/" + service.name;
                    out.append("echo \"+ listener ").append(component).append("\"\n");
                    out.append("runtry cmd notification allow_listener ").append(component).append("\n");
                    out.append("cur=$(settings get secure enabled_notification_listeners); ");
                    out.append("if [ \"$cur\" = \"null\" ]; then cur=\"\"; fi; ");
                    out.append("case \":$cur:\" in *:")
                            .append(component)
                            .append(":*) echo \"CHECK listener уже ").append(component).append("\";; *) ");
                    out.append("settings put secure enabled_notification_listeners \"${cur:+$cur:}")
                            .append(component)
                            .append("\"; echo \"CHECK listener дописал ").append(component).append("\";; esac\n");
                }
            }
            if (on("opt_access") && info.services != null) {
                for (int i = 0; i < info.services.length; i++) {
                    ServiceInfo access = info.services[i];
                    if (access == null || access.permission == null
                            || !access.permission.contains("BIND_ACCESSIBILITY_SERVICE")
                            || !safeClass(access.name)) {
                        continue;
                    }
                    String component = pkg + "/" + access.name;
                    out.append("echo \"+ доступность ").append(component).append("\"\n");
                    out.append("cur=$(settings get secure enabled_accessibility_services); ");
                    out.append("if [ \"$cur\" = \"null\" ]; then cur=\"\"; fi; ");
                    out.append("case \":$cur:\" in *:")
                            .append(component)
                            .append(":*) ;; *) settings put secure enabled_accessibility_services \"${cur:+$cur:}")
                            .append(component)
                            .append("\" ;; esac\n");
                    out.append("settings put secure accessibility_enabled 1\n");
                    out.append("chk=$(settings get secure enabled_accessibility_services); ");
                    out.append("case \":$chk:\" in *:")
                            .append(component)
                            .append(":*) echo \"CHECK accessibility в списке ").append(component).append("\";; ");
                    out.append("*) echo \"CHECK accessibility НЕ в списке ").append(component)
                            .append(". Команда от root прошла, пишем из системы.\";; esac\n");
                    out.append("ask ACCESS ").append(pkg).append(' ').append(access.name).append('\n');
                    out.append("chk2=$(settings get secure enabled_accessibility_services); ");
                    out.append("case \":$chk2:\" in *:")
                            .append(component)
                            .append(":*) echo \"CHECK accessibility в списке ").append(component).append("\";; ");
                    out.append("*) echo \"CHECK accessibility НЕ в списке ").append(component)
                            .append(". И root, и система список не приняли.\";; esac\n");
                }
            }
            if (on("opt_admin") && info.receivers != null) {
                for (int i = 0; i < info.receivers.length; i++) {
                    android.content.pm.ActivityInfo receiver = info.receivers[i];
                    if (receiver == null || receiver.permission == null
                            || !receiver.permission.contains("BIND_DEVICE_ADMIN")
                            || !safeClass(receiver.name)) {
                        continue;
                    }
                    String component = pkg + "/" + receiver.name;
                    out.append("echo \"+ админ ").append(component).append("\"\n");
                    out.append("runtry dpm set-active-admin --user $U ").append(component).append("\n");
                }
            }
            if (on("opt_links")) {
                out.append("echo \"+ ссылки ").append(pkg).append("\"\n");
                out.append("runtry pm set-app-links --user $U ").append(pkg).append(" always\n");
                out.append("runtry pm set-app-links-allowed --user $U --package ").append(pkg).append(" true\n");
                out.append("runtry pm set-app-links-user-selection --user $U --package ").append(pkg).append(" true all\n");
                out.append("pm get-app-links --user $U ").append(pkg).append(" 2>&1 | head -n 20\n");
                out.append("runtry pm verify-app-links --re-verify ").append(pkg).append("\n");
            }
            if (on("opt_listener")) {
                out.append("echo \"+ спецдоступ ").append(pkg).append("\"\n");
                out.append("runtry cmd notification allow_dnd ").append(pkg).append("\n");
                out.append("runtry pm grant --user $U ").append(pkg)
                        .append(" android.permission.ACCESS_NOTIFICATION_POLICY\n");
            }
            if (on("opt_special")) {
                out.append("uid=$(cmd package list packages -U --user $U ").append(pkg)
                        .append(" | sed -n 's/.*uid://p' | tr -d '[:space:]')\n");
                out.append("if [ -n \"$uid\" ]; then echo \"+ безлимит трафика uid $uid\"; ");
                out.append("runtry cmd netpolicy add restrict-background-whitelist \"$uid\"; fi\n");
                out.append("echo \"+ списки спецдоступа ").append(pkg).append("\"\n");
                out.append("src=$(pm path ru.nickstokes215.appspermissions | head -n 1 | sed 's/package://')\n");
                out.append("dex=/data/local/tmp/sysreg.dex\n");
                out.append("if [ -n \"$src\" ]; then unzip -p \"$src\" assets/sysreg.dex > \"$dex\" 2>/dev/null; fi\n");
                out.append("if [ -s \"$dex\" ]; then runtry su 1000 -c \"app_process -Djava.class.path=$dex /system/bin ru.nickstokes215.appspermissions.SysReg ")
                        .append(pkg).append("\"; ");
                out.append("else echo \"FAIL sysreg.dex не извлекся, платные SMS и NFC в системный список не записаны\"; fi\n");
                out.append("echo \"NOTE Будильники: страница прячет пакет, если он в белом списке батареи или держит USE_EXACT_ALARM. Тестер 1.9 второе больше не просит. Wi-Fi: страница прятала пакет из-за NETWORK_SETTINGS, в 1.9 этого права нет.\"\n");
            }
            if (on("opt_idle")) {
                out.append("echo \"+ простой ").append(pkg).append(" снять галочку\"\n");
                out.append("runtry cmd appops set --user $U ").append(pkg)
                        .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
                out.append("runtry cmd appops set --user $U --uid ").append(pkg)
                        .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
                out.append("runtry appops set ").append(pkg)
                        .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
                out.append("runtry appops set --uid ").append(pkg)
                        .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
                out.append("runtry cmd app_hibernation set-state --user $U ").append(pkg).append(" false\n");
                out.append("idle=$(cmd appops get --user $U ").append(pkg)
                        .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED 2>&1 | tr '\\n' ' ')\n");
                out.append("echo \"CHECK простой ").append(pkg).append(" $idle\"\n");
            }
            if (battery) {
                out.append("echo \"+ батарея ").append(pkg).append("\"\n");
                out.append("if [ ! -d /data/oplus/os/battery ] && [ ! -d /data/oplus/os/bpm ]; then echo \"NOTE AOSP/другая прошивка: каталогов Oxygen нет. Энергосбережение только через deviceidle whitelist и appops. Существующая логика Oxygen не трогается.\"; fi\n");
                out.append("runtry dumpsys deviceidle whitelist +").append(pkg).append("\n");
                out.append("runtry cmd deviceidle whitelist +").append(pkg).append("\n");
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" RUN_ANY_IN_BACKGROUND allow\n");
                out.append("runtry cmd appops set --user $U --uid ").append(pkg).append(" RUN_ANY_IN_BACKGROUND allow\n");
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" RUN_IN_BACKGROUND allow\n");
                out.append("bucket=$(am get-standby-bucket --user $U ").append(pkg).append(" 2>&1 | tr -d '[:space:]')\n");
                out.append("echo \"CHECK bucket ").append(pkg).append(" $bucket\"\n");
                out.append("wl=$(dumpsys deviceidle whitelist 2>/dev/null)\n");
                out.append("case \"$wl\" in *").append(pkg).append("*) echo \"CHECK whitelist ").append(pkg)
                        .append(" да\";; *) echo \"CHECK whitelist ").append(pkg).append(" нет\";; esac\n");
                out.append("bg=$(cmd appops get --user $U ").append(pkg).append(" RUN_ANY_IN_BACKGROUND 2>&1 | tr '\\n' ' ')\n");
                out.append("echo \"CHECK фон ").append(pkg).append(" $bg\"\n");
                out.append("case \"$wl\" in *").append(pkg).append("*) echo \"BATTERY ").append(pkg)
                        .append(" whitelist\";; *) echo \"FAIL battery ").append(pkg).append(" нет в белом списке\";; esac\n");
                out.append("case \"$bucket\" in *exempt*|*EXEMPT*|5) echo \"BATTERY ").append(pkg)
                        .append(" список Android есть, корзина 5.\";; *) echo \"FAIL battery ").append(pkg).append(" bucket $bucket\";; esac\n");
                out.append("echo \"+ oxygen xml ").append(pkg).append("\"\n");
                out.append("oplus_put /data/oplus/os/battery/startinfo_white.xml 'att=\"").append(pkg)
                        .append("\"' '<p att=\"").append(pkg).append("\" />' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/battery/not_restrict.xml 'att=\"").append(pkg)
                        .append("\"' '<p att=\"").append(pkg).append("\" />' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/battery/allow_prohibit_app.xml '<allow>").append(pkg)
                        .append("</allow>' '<allow>").append(pkg).append("</allow>' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/battery/power_consum_opt_status.xml '<").append(pkg)
                        .append(">' '<").append(pkg).append(">9</").append(pkg).append(">' '</pkgStatus>'\n");
                out.append("oplus_put /data/oplus/os/bpm/bpm.xml 'att=\"").append(pkg)
                        .append("\"' '<p att=\"").append(pkg).append("\" />' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/bpm/fixedRecord.xml 'pkg=\"").append(pkg)
                        .append("\"' '<p pkg=\"").append(pkg).append("\" isClick=\"true\" />' '</freeze>'\n");
                out.append("echo \"OXYGEN число 9 ставлю только если пакета в power_consum_opt_status ещё нет. Чужое число не меняю.\"\n");
            }
            out.append("echo \"+ android15 ").append(pkg).append("\"\n");
            if (on("opt_hibernate") || on("opt_idle")) {
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
                out.append("runtry cmd app_hibernation set-state --user $U ").append(pkg).append(" false\n");
                out.append("runtry am set-standby-bucket --user $U ").append(pkg).append(" active\n");
            }
            out.append("runtry cmd appops set --user $U ").append(pkg).append(" PROJECT_MEDIA allow\n");
            if (on("opt_restricted")) {
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" ACCESS_RESTRICTED_SETTINGS allow\n");
                out.append("runtry pm set-installer --user $U ").append(pkg).append(" com.android.vending\n");
            }
            if (on("opt_fsi") || on("opt_special")) {
                out.append("runtry pm grant --user $U ").append(pkg).append(" android.permission.USE_FULL_SCREEN_INTENT\n");
                out.append("runtry pm grant --user $U ").append(pkg).append(" android.permission.TURN_SCREEN_ON\n");
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" USE_FULL_SCREEN_INTENT allow\n");
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" TURN_SCREEN_ON allow\n");
            }
            if (on("opt_alarm") || on("opt_special")) {
                out.append("runtry cmd appops set --user $U ").append(pkg).append(" SCHEDULE_EXACT_ALARM allow\n");
                out.append("runtry pm grant --user $U ").append(pkg).append(" android.permission.SCHEDULE_EXACT_ALARM\n");
            }
            out.append("runtry cmd appops set --user $U ").append(pkg).append(" MANAGE_MEDIA allow\n");
            out.append("runtry cmd appops set --user $U ").append(pkg).append(" PICTURE_IN_PICTURE allow\n");
            out.append("runtry pm set-app-links --user $U ").append(pkg).append(" always\n");
            out.append("runtry pm set-app-links-allowed --user $U --package ").append(pkg).append(" true\n");
            out.append("uid15=$(cmd package list packages -U --user $U ").append(pkg)
                    .append(" | sed -n 's/.*uid://p' | tr -d '[:space:]')\n");
            out.append("if [ -n \"$uid15\" ]; then runtry cmd netpolicy add restrict-background-whitelist \"$uid15\"; fi\n");
            out.append("runtry content call --uri content://com.oplus.safecenter.provider.permission --method setStartupState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:1\n");
            out.append("runtry content call --uri content://com.oplus.safecenter.provider.permission --method setAssociatedStartState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:1\n");
            out.append("runtry content call --uri content://com.oplus.safecenter.provider.permission --method setLockScreenState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:1\n");
            out.append("echo \"CHECK android15 ").append(pkg)
                    .append(" $(cmd appops get --user $U ").append(pkg)
                    .append(" PROJECT_MEDIA 2>&1 | tr '\\n' ' ')\"\n");
            out.append("echo \"+ Hans / freezer ").append(pkg).append("\"\n");
            out.append("runtry content call --uri content://com.oplus.safecenter.provider.permission --method setHansState --extra pkg:s:")
                    .append(pkg).append(" --extra state:i:0\n");
            out.append("runtry content call --uri content://com.oplus.athena.provider --method addWhiteList --extra pkg:s:")
                    .append(pkg).append("\n");
            out.append("runtry cmd appops set --user $U ").append(pkg).append(" READ_CLIPBOARD allow\n");
            out.append("runtry cmd appops set --user $U ").append(pkg).append(" READ_CLIPBOARD_IN_BACKGROUND allow\n");
            out.append("runtry pm grant --user $U ").append(pkg).append(" android.permission.READ_MEDIA_IMAGES\n");
            out.append("runtry pm grant --user $U ").append(pkg).append(" android.permission.READ_MEDIA_VIDEO\n");
            out.append("runtry pm grant --user $U ").append(pkg).append(" android.permission.POST_NOTIFICATIONS\n");
            out.append("echo \"NOTE Hans: если службы нет, строка откажет. Заморозка ещё пишется в bpm.xml и fixedRecord.xml выше. Буфер и полная галерея ставятся, только если пакет их объявил.\"\n");
            out.append("echo \"NOTE автозапуск и экран блокировки Oxygen идут через службу safecenter. Если службы нет, в логе будет отказ этой строки, appops при этом уже выставлены.\"\n");
        }
        if (battery) {
            out.append("if [ \"$oplusreload\" = 1 ]; then\n");
            out.append("  am force-stop com.oplus.battery || true\n");
            out.append("  am force-stop com.oplus.athena || true\n");
            out.append("  echo \"OXYGEN процессы батареи перезапущены, чтобы перечитали XML. Открой страницу энергосбережения заново.\"\n");
            out.append("else\n");
            out.append("  echo \"OXYGEN XML уже содержал пакеты, процессы не гасил.\"\n");
            out.append("fi\n");
        }
        out.append("if [ \"$restoremon\" = 1 ]; then\n");
        out.append("  setprop persist.sys.permission_monitor.enable \"$oldmon\" || true\n");
        out.append("  echo \"CHECK prop восстановлен $(getprop persist.sys.permission_monitor.enable 2>/dev/null)\"\n");
        out.append("fi\n");
        out.append("echo \"RESULT встало $ok, не встало $bad\"\n");
        out.append("exit 0\n");
        return out.toString();
    }

    private void loadPicked() {
        picked.clear();
        String raw = TargetStore.get(this, KEY, "");
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (safe(keyPkg(line))) {
                picked.add(line);
            }
        }
    }

    private void save() {
        StringBuilder out = new StringBuilder();
        for (String pkg : picked) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(pkg);
        }
        TargetStore.put(this, KEY, out.toString());
        if (pickedView != null) {
            pickedView.setText(getString(R.string.picked_count, picked.size()));
        }
    }

    private static boolean safe(String pkg) {
        return token(pkg, false);
    }

    private static boolean safePerm(String perm) {
        return token(perm, false);
    }

    private static boolean safeClass(String name) {
        return token(name, true);
    }

    private static boolean token(String value, boolean dollar) {
        if (value == null || value.length() == 0 || value.length() > 240) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_';
            if (dollar && c == '$') {
                ok = true;
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private String execRoot(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                Thread reader = new Thread(() -> {
                    try {
                        byte[] buf = new byte[1024];
                        java.io.InputStream in = process.getInputStream();
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            String chunk = new String(buf, 0, n, StandardCharsets.UTF_8);
                            if (mirrorFile && chunk.length() > 0) {
                                String stamped = stampChunk(chunk);
                                boolean flush = false;
                                synchronized (fileBuf) {
                                    fileBuf.append(stamped);
                                    flush = fileBuf.length() > 48000;
                                }
                                if (flush) {
                                    drainFile();
                                }
                            }
                            runOnUiThread(() -> appendTerm(chunk));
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
                boolean finished = process.waitFor(180, java.util.concurrent.TimeUnit.SECONDS);
                reader.join(2000);
                if (!finished) {
                    process.destroyForcibly();
                    details.append(bins[i]).append(Tr.t(": таймаут\n"));
                    continue;
                }
                if (process.exitValue() == 0) {
                    return null;
                }
                details.append(bins[i]).append(Tr.t(" код ")).append(process.exitValue()).append('\n');
            } catch (Throwable t) {
                details.append(bins[i]).append(Tr.t(": нет\n"));
            }
        }
        return Tr.t("Root не дан. Разреши «Выдача привилегий» в KernelSU.\n") + details;
    }

    private Switch toggle(String label, boolean on) {
        Switch view = new Switch(this);
        view.setText(Tr.t(label));
        view.setChecked(on);
        view.setTextColor(Look.text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        view.setPadding(0, dp(6), 0, dp(6));
        armHaptic(view);
        return view;
    }

    /** Не основная выдача: отзыв, красная обводка, чтобы не нажать вместо «Выдать выбранным». */
    private Button warn(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(Tr.t(label));
        view.setTextColor(Look.accent);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), Look.accent);
        view.setBackground(bg);
        armHaptic(view);
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(Tr.t(label));
        view.setTextColor(Look.onAccent);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17 * Look.fontScale);
        view.setTypeface(android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.accent);
        bg.setCornerRadius(dp(24));
        view.setBackground(bg);
        armHaptic(view);
        return view;
    }

    /** Не красная: это не выдача прав, а разведка. */
    private Button quiet(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(Tr.t(label));
        view.setTextColor(0xFFD6E4FF);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * Look.fontScale);
        view.setTypeface(Look.face);
        view.setMinHeight(dp(40));
        view.setMinimumHeight(dp(40));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF243044);
        bg.setCornerRadius(dp(20));
        view.setBackground(bg);
        armHaptic(view);
        return view;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(Tr.t(value));
        float scale = Look.fontScale <= 0f ? 1f : Look.fontScale;
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, (sp >= 20 ? sp + 2 : 16) * scale);
        view.setTextColor(color);
        view.setTypeface(bold
                ? android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD)
                : Look.face);
        return view;
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }

    private static final class Row {
        String pkg;
        String label;
        boolean system;
        int user;

        String key() {
            return user == 0 ? pkg : user + ":" + pkg;
        }
    }

    /** Сетка «Права доступа»: одна колонка на узком окне, две на среднем, три на широком. */
    private View rightsGrid() {
        String[][] modes = new String[][] {
                {"opt_runtime", getString(R.string.opt_runtime)},
                {"opt_special", getString(R.string.opt_special)},
                {BATTERY, getString(R.string.opt_battery)},
                {"opt_idle", getString(R.string.opt_idle)},
                {"opt_hibernate", getString(R.string.opt_hibernate)},
                {"opt_restricted", getString(R.string.opt_restricted)},
                {"opt_alarm", getString(R.string.opt_alarm)},
                {"opt_fsi", getString(R.string.opt_fsi)},
                {"opt_popup", getString(R.string.opt_popup)},
                {"opt_listener", getString(R.string.opt_listener)},
                {"opt_access", getString(R.string.opt_access)},
                {"opt_vpn", getString(R.string.opt_vpn)},
                {"opt_admin", getString(R.string.opt_admin)},
                {"opt_links", getString(R.string.opt_links)}
        };
        Switch[] switches = new Switch[modes.length];
        for (int i = 0; i < modes.length; i++) {
            final String key = modes[i][0];
            Switch sw = toggle(modes[i][1], on(key));
            sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            sw.setOnCheckedChangeListener((button, checked) -> {
                TargetStore.put(this, key, checked ? "1" : "0");
                if (fullMode()) {
                    TargetStore.put(this, "grant_mode", "pick");
                    reopen();
                }
            });
            switches[i] = sw;
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        addSwitchGrid(wrap, switches);
        return wrap;
    }

    /** Короткие тумблеры в ряд. Пустые ячейки держат ширину последней строки. */
    private void addSwitchGrid(LinearLayout box, Switch[] switches) {
        int cols = Math.max(1, Fold.read(this).gridColumns());
        LinearLayout row = null;
        for (int i = 0; i < switches.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = dp(2);
                box.addView(row, rowLp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols != 0) {
                lp.leftMargin = dp(6);
            }
            row.addView(switches[i], lp);
        }
        int rem = switches.length % cols;
        if (rem != 0 && row != null) {
            for (int i = rem; i < cols; i++) {
                View pad = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.leftMargin = dp(6);
                row.addView(pad, lp);
            }
        }
    }

    /** Тумблер и короткая подпись под ним: что это за право и зачем его выдавать. */
    private LinearLayout opt(String label, String hint, String key) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(2), 0, dp(2));
        Switch view = toggle(label, on(key));
        view.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, key, checked ? "1" : "0"));
        box.addView(view);
        TextView note = text(hint, 12, false, Look.muted);
        note.setPadding(0, 0, dp(56), dp(4));
        box.addView(note);
        return box;
    }

    /** Тема и язык. Стоит после диагностики и перед блоком «О приложении». */
    /** Плитка, слежение за установкой, пользователь и строка для макроса. */
    private void addAutomation(LinearLayout box) {
        TextView title = text(Tr.t("Автоматизация"), 16, true, Look.text);
        title.setGravity(android.view.Gravity.CENTER);
        box.addView(title);
        TextView hint = text(verbose() ? getString(R.string.tile_block_detail) : getString(R.string.tile_block_body), 12, false, Look.muted);
        hint.setPadding(0, dp(4), 0, dp(6));
        box.addView(hint);
        final TextView seen = text("", 14, true, Look.text);
        paintSeen(seen, shownFront());
        seen.setPadding(0, dp(2), 0, dp(4));
        box.addView(seen);
        Button refresh = quiet(getString(R.string.tile_refresh));
        refresh.setOnClickListener(v -> new Thread(() -> {
            GrantEngine.Sight hit = GrantEngine.sight();
            String pkg = hit.pkg;
            TargetStore.put(this, "tile_seen", pkg == null ? "" : pkg);
            final String shown = pkg == null || pkg.length() == 0
                    ? getString(R.string.tile_wait)
                    : pkg + " · user " + hit.user;
            runOnUiThread(() -> {
                paintSeen(seen, shown);
                Toast.makeText(this, shown, Toast.LENGTH_SHORT).show();
                appendTerm("→ " + shown + "\n");
            });
        }, "tile-peek").start());
        box.addView(refresh, gap());
        Button grantFront = button(getString(R.string.tile_now));
        grantFront.setOnClickListener(v -> new Thread(() -> {
            GrantEngine.Sight hit = GrantEngine.sight();
            String pkg = hit.pkg;
            int who = hit.user;
            if (pkg == null || pkg.length() == 0) {
                pkg = TargetStore.get(this, "tile_seen", "");
                who = userNow();
            }
            final String target = pkg == null ? "" : pkg;
            final int userId = who;
            runOnUiThread(() -> {
                if (target.length() == 0) {
                    Toast.makeText(this, getString(R.string.tile_wait), Toast.LENGTH_LONG).show();
                    appendTerm(Tr.t("Под шторкой пакета нет.\n"));
                    return;
                }
                appendTerm("→ " + target + " · user " + userId + "\n");
                Toast.makeText(this, target + " · user " + userId, Toast.LENGTH_SHORT).show();
                GrantEngine.grantAsync(this, target, userId, line -> appendTerm(line));
            });
        }, "tile-now").start());
        box.addView(grantFront, gap());
        Button testNote = quiet(getString(R.string.tile_test));
        testNote.setOnClickListener(v -> {
            GrantEngine.fail(this, getString(R.string.tile_test_title), getString(R.string.tile_test_body));
            Toast.makeText(this, getString(R.string.tile_test_title), Toast.LENGTH_SHORT).show();
            appendTerm("→ " + getString(R.string.tile_test) + "\n");
        });
        box.addView(testNote, gap());
        Button noteSettings = quiet(getString(R.string.note_settings));
        noteSettings.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                intent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(intent);
            } catch (Throwable t) {
                Toast.makeText(this, t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
            }
        });
        box.addView(noteSettings, gap());
        TextView userTitle = text(Tr.t("Пользователь"), 16, true, Look.text);
        userTitle.setGravity(android.view.Gravity.CENTER);
        userTitle.setPadding(0, dp(8), 0, dp(2));
        box.addView(userTitle);
        TextView userHint = text(Tr.t("Выбери, для какого пользователя Android выдавать права. Основной 0 — обычный владелец телефона. Клон 999 — второй экземпляр приложений OxygenOS (параллельное пространство). Рабочий 10 — рабочий профиль, если он создан. Плитка и макрос используют этот выбор, если пакет не указан явно. Список приложений ниже всегда показывает основной профиль; клоны и рабочий видны только в диагностике."), 12, false, Look.muted);
        userHint.setPadding(0, dp(2), 0, dp(6));
        box.addView(userHint);
        String user = TargetStore.get(this, "grant_user", "0");
        LinearLayout users = new LinearLayout(this);
        users.setOrientation(LinearLayout.HORIZONTAL);
        String[] ids = {"0", "999", "10"};
        String[] labels = {Tr.t("Основной 0"), Tr.t("Клон 999"), Tr.t("Рабочий 10")};
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            Button choice = id.equals(user) ? button(labels[i]) : quiet(labels[i]);
            choice.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            choice.setOnClickListener(v -> {
                TargetStore.put(this, "grant_user", id);
                reopen();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(6);
            users.addView(choice, lp);
        }
        box.addView(users);
        Switch watch = toggle(Tr.t("Следить за новыми установками"), !"0".equals(TargetStore.get(this, "grant_watch", "1")));
        watch.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "grant_watch", checked ? "1" : "0");
            RootShell.exec("settings put global s1p_watch " + (checked ? "1" : "0") + "\nexit 0\n", 8);
        });
        box.addView(watch);
        String key = GrantEngine.key(this);
        TextView keyLine = text(Tr.t("Ключ макроса") + ": " + key, 13, false, Look.text);
        keyLine.setTextIsSelectable(true);
        keyLine.setPadding(0, dp(8), 0, dp(2));
        box.addView(keyLine);
        TextView keyHint = text(Tr.t("Секрет для параметра --es key. Чужой broadcast без этого ключа права не выдаст. В команде ниже он уже стоит, отдельно копировать не нужно."), 12, false, Look.muted);
        keyHint.setPadding(0, 0, 0, dp(6));
        box.addView(keyHint);
        TextView cmd = text("am broadcast -a ru.nickstokes215.appspermissions.CMD -n ru.nickstokes215.appspermissions/.CommandReceiver --es cmd grant --es pkg ПАКЕТ --ei user " + user + " --es key " + key + "\nsettings get global s1p_cmd_out", 12, false, Look.body);
        cmd.setTypeface(android.graphics.Typeface.MONOSPACE);
        cmd.setTextIsSelectable(true);
        box.addView(cmd);
        TextView cmds = text(Tr.t("cmd: grant, revoke, check, links. Из shell и root ключ не обязателен. user 0 — основной, 999 — клон OxygenOS, 10 — частый рабочий."), 12, false, Look.muted);
        cmds.setPadding(0, dp(4), 0, dp(6));
        box.addView(cmds);
        Button tile = quiet(Tr.t("Добавить плитку «Выдать текущему»"));
        tile.setOnClickListener(v -> askTile());
        box.addView(tile);
    }

    private void askTile() {
        if (android.os.Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, Tr.t("Плитку добавь вручную: шторка, карандаш, «Выдать текущему»"), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            android.app.StatusBarManager bars = getSystemService(android.app.StatusBarManager.class);
            if (bars == null) {
                Toast.makeText(this, Tr.t("Шторка недоступна"), Toast.LENGTH_SHORT).show();
                return;
            }
            bars.requestAddTileService(
                    new android.content.ComponentName(this, GrantTile.class),
                    Tr.t("Выдать текущему"),
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_qs_tile),
                    getMainExecutor(),
                    result -> Toast.makeText(this, result == 2 ? Tr.t("Плитка уже есть") : Tr.t("Запрос плитки отправлен"), Toast.LENGTH_SHORT).show());
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Плитка: ") + t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
        }
    }

    private void addLook(LinearLayout box) {
        TextView title = text(getString(R.string.look_title), 16, true, Look.text);
        title.setGravity(android.view.Gravity.CENTER);
        title.setPadding(0, dp(4), 0, 0);
        box.addView(title);
        TextView hint = text(getString(R.string.look_hint), 12, false, Look.muted);
        hint.setPadding(0, dp(4), 0, dp(8));
        box.addView(hint);
        String mode = TargetStore.get(this, "theme_mode", "dark");
        box.addView(choiceRow(new String[] {"system", "light", "dark"}, new int[] {
                R.string.theme_system, R.string.theme_light, R.string.theme_dark
        }, mode, "theme_mode"));
        Switch dynamic = toggle(getString(R.string.theme_dynamic),
                "1".equals(TargetStore.get(this, "theme_dynamic", "0")));
        dynamic.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "theme_dynamic", checked ? "1" : "0");
            reopen();
        });
        box.addView(dynamic);
        TextView fontTitle = text(getString(R.string.font_title), 16, true, Look.text);
        fontTitle.setGravity(android.view.Gravity.CENTER);
        fontTitle.setPadding(0, dp(10), 0, 0);
        box.addView(fontTitle);
        if (verbose()) {
            TextView fontHint = text(getString(R.string.font_hint), 12, false, Look.muted);
            fontHint.setPadding(0, dp(4), 0, dp(6));
            box.addView(fontHint);
        }
        TextView typeLabel = text(Tr.t("Тип"), 13, false, Look.muted);
        typeLabel.setPadding(0, dp(4), 0, 0);
        box.addView(typeLabel);
        box.addView(choiceText(new String[] {"sans", "serif", "mono"}, new String[] {
                getString(R.string.font_sans), getString(R.string.font_serif), getString(R.string.font_mono)
        }, TargetStore.get(this, "font_family", "sans"), "font_family"));
        TextView sizeLabel = text(Tr.t("Размер"), 13, false, Look.muted);
        sizeLabel.setPadding(0, dp(8), 0, 0);
        box.addView(sizeLabel);
        LinearLayout.LayoutParams sizeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sizeLp.topMargin = dp(4);
        box.addView(choiceText(new String[] {"s", "m", "l", "xl"}, new String[] {
                getString(R.string.font_s), getString(R.string.font_m), getString(R.string.font_l), getString(R.string.font_xl)
        }, TargetStore.get(this, "font_scale", "m"), "font_scale"), sizeLp);
    }

    private void addLanguage(LinearLayout box) {
        TextView langTitle = text(getString(R.string.lang_title), 16, true, Look.text);
        langTitle.setGravity(android.view.Gravity.CENTER);
        box.addView(langTitle);
        TextView langHint = text(getString(R.string.lang_hint), 12, false, Look.muted);
        langHint.setPadding(0, dp(4), 0, dp(6));
        box.addView(langHint);
        String lang = TargetStore.get(this, "lang_mode", "ru");
        if (lang == null || lang.length() == 0) {
            lang = "ru";
        }
        box.addView(choiceText(new String[] {"ru", "en"}, new String[] {
                getString(R.string.lang_ru), getString(R.string.lang_en)
        }, lang, "lang_mode"));
    }

    private void paintSeen(TextView seen, String pkg) {
        String line = getString(R.string.tile_seen_line, pkg);
        if (pkg == null || pkg.indexOf('.') < 0) {
            seen.setText(line);
            return;
        }
        int at = line.indexOf(pkg);
        if (at < 0) {
            seen.setText(line);
            return;
        }
        android.text.SpannableString span = new android.text.SpannableString(line);
        span.setSpan(new android.text.style.ForegroundColorSpan(0xFF7EB6FF),
                at, at + pkg.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        seen.setText(span);
    }

    private String shownFront() {
        String pkg = TargetStore.get(this, "tile_seen", "");
        if (pkg == null || pkg.length() == 0) {
            return getString(R.string.tile_wait);
        }
        return pkg;
    }

    private LinearLayout choiceText(String[] values, String[] labels, String current, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            Button choice = value.equals(current) ? button(labels[i]) : quiet(labels[i]);
            choice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13 * Look.fontScale);
            choice.setOnClickListener(v -> {
                if (value.equals(TargetStore.get(this, key, ""))) {
                    return;
                }
                TargetStore.put(this, key, value);
                reopen();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(6);
            }
            row.addView(choice, lp);
        }
        return row;
    }

    private void reopenDialog(String token) {
        if ("grant".equals(token)) {
            confirmGrant();
        } else if ("revoke".equals(token)) {
            confirmRevoke();
        } else if ("summary".equals(token)) {
            showSummary();
        } else if ("detail".equals(token)) {
            showDetail(termLog.toString());
        } else if ("pick".equals(token)) {
            pickDialog();
        }
    }

    /** Сгиб и поворот не должны сами закрывать окно. Закрытие руками флаг снимает. */
    private void track(android.app.Dialog dialog, String token) {
        keptDialog = token;
        dialog.setOnDismissListener(d -> {
            if (isChangingConfigurations()) {
                return;
            }
            if (live != null && live != GrantActivity.this) {
                return;
            }
            if (token.equals(keptDialog)) {
                keptDialog = "";
            }
        });
    }

    private void reopen() {
        rememberFraction();
        View decor = getWindow() == null ? null : getWindow().getDecorView();
        if (decor == null) {
            overridePendingTransition(0, 0);
            recreate();
            return;
        }
        decor.animate().cancel();
        decor.animate().alpha(0f).setDuration(160L).withEndAction(() -> {
            overridePendingTransition(0, 0);
            recreate();
        }).start();
    }

    private void restoreScroll(ScrollView scroller) {
        if (keptFrac < 0f || scroller == null) {
            return;
        }
        scroller.post(() -> scroller.post(() -> {
            View child = scroller.getChildAt(0);
            int range = child == null ? 0 : child.getHeight() - scroller.getHeight();
            if (range > 0) {
                scroller.scrollTo(0, Math.round(keptFrac * range));
            }
        }));
    }

    private LinearLayout choiceRow(String[] values, int[] labels, String current, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            Button choice = value.equals(current) ? button(getString(labels[i])) : quiet(getString(labels[i]));
            choice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            choice.setOnClickListener(v -> {
                if (value.equals(TargetStore.get(this, key, ""))) {
                    return;
                }
                TargetStore.put(this, key, value);
                reopen();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(8);
            }
            row.addView(choice, lp);
        }
        return row;
    }

    /** Пустая запись в настройках значит «включено», как и отсутствие ключа. Полный доступ не трогает только файл лога. */
    private boolean on(String key) {
        if ("grant_pin".equals(key)) {
            return "1".equals(TargetStore.get(this, key, "0"));
        }
        if (fullMode() && !"opt_logfile".equals(key)
                && (key.startsWith("opt_") || BATTERY.equals(key))) {
            return true;
        }
        return !"0".equals(TargetStore.get(this, key, "1"));
    }

    private boolean fullMode() {
        return !"pick".equals(TargetStore.get(this, "grant_mode", "full"));
    }

    /** В выборочном режиме короткое имя можно снять. По умолчанию каждое имя включено. */
    private boolean grantThis(String perm) {
        if (fullMode() || perm == null) {
            return true;
        }
        int dot = perm.lastIndexOf('.');
        String shortName = dot < 0 ? perm : perm.substring(dot + 1);
        return !"0".equals(TargetStore.get(this, "pick_" + shortName, "1"));
    }

    /** Только чтение: сборка и пиковая частота. Ничего не пишет. */
    private String probeProps() {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"СВОЙСТВА СБОРКИ. Только чтение.\"\n");
        out.append("echo \"model $(getprop ro.product.model)\"\n");
        out.append("echo \"device $(getprop ro.product.device)\"\n");
        out.append("echo \"release $(getprop ro.build.version.release)\"\n");
        out.append("echo \"display $(getprop ro.build.display.id)\"\n");
        out.append("echo \"incremental $(getprop ro.build.version.incremental)\"\n");
        out.append("echo \"fingerprint $(getprop ro.build.fingerprint)\"\n");
        out.append("echo \"peak_refresh_rate $(settings get system peak_refresh_rate 2>/dev/null)\"\n");
        out.append("echo \"min_refresh_rate $(settings get system min_refresh_rate 2>/dev/null)\"\n");
        out.append("dumpsys display 2>/dev/null | grep -E 'peakRefreshRate|mRefreshRate|refreshRate' | head -n 12\n");
        out.append("exit 0\n");
        return out.toString();
    }

    private boolean english() {
        try {
            return "en".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
        } catch (Throwable t) {
            return false;
        }
    }

    private void pickDialog() {
        boolean en = english();
        String[][] groups = new String[][] {
                {en ? "Biometrics" : Tr.t("Биометрический датчик"), "USE_BIOMETRIC,USE_FINGERPRINT"},
                {en ? "Call logs" : Tr.t("Журналы вызовов"), "READ_CALL_LOG,WRITE_CALL_LOG,PROCESS_OUTGOING_CALLS"},
                {en ? "Calendar" : Tr.t("Календарь"), "READ_CALENDAR,WRITE_CALENDAR"},
                {en ? "Camera" : Tr.t("Камера"), "CAMERA"},
                {en ? "Contacts" : Tr.t("Контакты"), "READ_CONTACTS,WRITE_CONTACTS,GET_ACCOUNTS"},
                {en ? "Location" : Tr.t("Местоположение"), "ACCESS_FINE_LOCATION,ACCESS_COARSE_LOCATION,ACCESS_BACKGROUND_LOCATION"},
                {en ? "Microphone" : Tr.t("Микрофон"), "RECORD_AUDIO"},
                {en ? "Music and audio" : Tr.t("Музыка и аудио"), "READ_MEDIA_AUDIO"},
                {en ? "Phone" : Tr.t("Телефон"), "READ_PHONE_STATE,READ_PHONE_NUMBERS,CALL_PHONE,ANSWER_PHONE_CALLS,ADD_VOICEMAIL,USE_SIP,ACCEPT_HANDOVER"},
                {en ? "Notifications" : Tr.t("Уведомления"), "POST_NOTIFICATIONS"},
                {en ? "Nearby devices" : Tr.t("Устройства поблизости"), "BLUETOOTH_ADVERTISE,BLUETOOTH_CONNECT,BLUETOOTH_SCAN,NEARBY_WIFI_DEVICES,UWB_RANGING"},
                {en ? "Physical activity" : Tr.t("Физическая активность"), "ACTIVITY_RECOGNITION"},
                {en ? "Photos and videos" : Tr.t("Фото и видео"), "READ_MEDIA_IMAGES,READ_MEDIA_VIDEO,READ_MEDIA_VISUAL_USER_SELECTED,ACCESS_MEDIA_LOCATION"},
                {"SMS", "READ_SMS,SEND_SMS,RECEIVE_SMS,RECEIVE_MMS,RECEIVE_WAP_PUSH,SMS_FINANCIAL_TRANSACTIONS"},
                {en ? "Body sensors" : Tr.t("Датчики тела"), "BODY_SENSORS,BODY_SENSORS_BACKGROUND"},
                {en ? "Files" : Tr.t("Файлы"), "READ_EXTERNAL_STORAGE,WRITE_EXTERNAL_STORAGE,MANAGE_EXTERNAL_STORAGE"}
        };
        String[][] modes = new String[][] {
                {"opt_runtime", getString(R.string.opt_runtime)},
                {"opt_special", getString(R.string.opt_special)},
                {BATTERY, getString(R.string.opt_battery)},
                {"opt_idle", getString(R.string.opt_idle)},
                {"opt_hibernate", getString(R.string.opt_hibernate)},
                {"opt_restricted", getString(R.string.opt_restricted)},
                {"opt_alarm", getString(R.string.opt_alarm)},
                {"opt_fsi", getString(R.string.opt_fsi)},
                {"opt_popup", getString(R.string.opt_popup)},
                {"opt_listener", getString(R.string.opt_listener)},
                {"opt_access", getString(R.string.opt_access)},
                {"opt_vpn", getString(R.string.opt_vpn)},
                {"opt_admin", getString(R.string.opt_admin)},
                {"opt_links", getString(R.string.opt_links)}
        };
        android.app.Dialog dialog = new android.app.Dialog(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(20));
        TextView head = text(en ? "App permissions" : Tr.t("Разрешения приложения"), 18, true, Look.text);
        head.setGravity(android.view.Gravity.CENTER);
        box.addView(head);
        TextView note = text(en
                ? "Every group is listed, even if this package never asked for it. Only permissions the package declared are written. A missed pm grant is not a failure."
                : "Здесь все группы, даже если у выбранного пакета их нет. Запишутся только те права, которые пакет сам запросил. Промах pm grant — не ошибка.",
                13, false, Look.muted);
        note.setPadding(0, dp(6), 0, dp(8));
        box.addView(note);
        Switch[] groupSwitches = new Switch[groups.length];
        for (int i = 0; i < groups.length; i++) {
            final String perms = groups[i][1];
            Switch sw = toggle(groups[i][0], groupOn(perms));
            groupSwitches[i] = sw;
        }
        addSwitchGrid(box, groupSwitches);
        TextView modeHead = text(en ? "Not a group" : Tr.t("Это не группа"), 16, true, Look.text);
        modeHead.setGravity(android.view.Gravity.CENTER);
        modeHead.setPadding(0, dp(12), 0, dp(4));
        box.addView(modeHead);
        Switch[] modeSwitches = new Switch[modes.length];
        for (int i = 0; i < modes.length; i++) {
            Switch sw = toggle(modes[i][1], !"0".equals(TargetStore.get(this, modes[i][0], "1")));
            modeSwitches[i] = sw;
        }
        addSwitchGrid(box, modeSwitches);
        Button save = button(en ? "Remember" : Tr.t("Запомнить"));
        save.setOnClickListener(v -> {
            for (int i = 0; i < groups.length; i++) {
                writeGroup(groups[i][1], groupSwitches[i].isChecked());
            }
            for (int i = 0; i < modes.length; i++) {
                TargetStore.put(this, modes[i][0], modeSwitches[i].isChecked() ? "1" : "0");
            }
            dialog.dismiss();
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.topMargin = dp(12);
        box.addView(save, saveLp);
        scroll.addView(box);
        scroll.setBackgroundColor(Look.bg);
        dialog.setContentView(scroll);
        track(dialog, "pick");
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Look.bg));
        }
    }

    private boolean groupOn(String perms) {
        String[] parts = perms.split(",");
        for (int i = 0; i < parts.length; i++) {
            if ("0".equals(TargetStore.get(this, "pick_" + parts[i], "1"))) {
                return false;
            }
        }
        return true;
    }

    private void writeGroup(String perms, boolean on) {
        String[] parts = perms.split(",");
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].length() == 0) {
                continue;
            }
            TargetStore.put(this, "pick_" + parts[i], on ? "1" : "0");
        }
    }

    private void addPick(ArrayList<String> keys, ArrayList<String> labels, String key, String label) {
        keys.add(key);
        labels.add(label);
    }

    /** Окна из фона и VPN — отдельные тумблеры. В выборочном режиме ещё и свой пункт списка. */
    private boolean wantOp(String name) {
        if (!fullMode() && "0".equals(TargetStore.get(this, "pick_" + name, "1"))) {
            return false;
        }
        if ("BACKGROUND_START_ACTIVITY".equals(name)) {
            return on("opt_popup");
        }
        if ("ACTIVATE_VPN".equals(name)) {
            return on("opt_vpn");
        }
        return on("opt_special");
    }

    private int userNow() {
        try {
            return Integer.parseInt(TargetStore.get(this, "grant_user", "0").trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    private TextView githubLine() {
        String prefix = getString(R.string.link_prefix);
        String word = getString(R.string.github);
        // Явный пробел между «Ссылка:» и словом GitHub
        SpannableString span = new SpannableString(prefix + " " + word);
        span.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/nickstokes215/apps-permissions")));
            }

            @Override
            public void updateDrawState(TextPaint paint) {
                paint.setColor(Look.text);
                paint.setUnderlineText(true);
            }
        }, prefix.length() + 1, prefix.length() + 1 + word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView view = text("", 13, false, Look.text);
        view.setText(span);
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setHighlightColor(Color.TRANSPARENT);
        view.setGravity(android.view.Gravity.CENTER);
        return view;
    }

    private TextView linkLine(String word, String url) {
        SpannableString span = new SpannableString(word);
        span.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            }

            @Override
            public void updateDrawState(TextPaint paint) {
                paint.setColor(Look.text);
                paint.setUnderlineText(true);
            }
        }, 0, word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView view = text("", 13, false, Look.text);
        view.setText(span);
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setHighlightColor(Color.TRANSPARENT);
        view.setGravity(android.view.Gravity.CENTER);
        return view;
    }

    /** Доля прокрутки, не пиксели: на складном и при повороте высота страницы другая. */
    private static float keptFrac = -1f;

    private void rememberFraction() {
        if (page == null) {
            return;
        }
        View child = page.getChildAt(0);
        int range = child == null ? 0 : child.getHeight() - page.getHeight();
        if (range > 8) {
            keptFrac = page.getScrollY() / (float) range;
        }
    }

    @Override
    protected void onPause() {
        rememberFraction();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        rememberFraction();
        if (keptFrac >= 0f) {
            out.putFloat("ui_frac", keptFrac);
        }
        out.putString("ui_query", query == null ? "" : query);
        out.putBoolean("ui_system", showSystem);
        out.putString("ui_dialog", keptDialog == null ? "" : keptDialog);
        String termText = termLog.toString();
        if (termText.length() > 60000) {
            termText = termText.substring(termText.length() - 60000);
        }
        out.putString("ui_term", termText);
    }

    @Override
    protected void onDestroy() {
        if (live == this) {
            live = null;
        }
        super.onDestroy();
    }

    private String stamp() {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(new Date());
    }

    /** Каждая новая строка файла начинается с даты. Кусок из root может быть обрезан посередине строки. */
    private String stampChunk(String chunk) {
        String mark = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chunk.length(); i++) {
            if (fileFreshLine) {
                sb.append(mark).append(' ');
                fileFreshLine = false;
            }
            char c = chunk.charAt(i);
            sb.append(c);
            if (c == '\n') {
                fileFreshLine = true;
            }
        }
        return sb.toString();
    }

    private void runOem(String script, String title) {
        if (picked.isEmpty()) {
            appendTerm(Tr.t("Сначала отметь пакеты.\n"));
            Toast.makeText(this, getString(R.string.revoke_need), Toast.LENGTH_SHORT).show();
            return;
        }
        markLog(title);
        mirrorFile = on("opt_logfile");
        new Thread(() -> {
            String out = captureSu(script, 40);
            final String text = out == null ? Tr.t("Root не ответил.") : title;
            runOnUiThread(() -> {
                appendTerm(out == null ? text + "\n" : out + "\n");
                Toast.makeText(this, out == null ? text : Tr.t("Готово: ") + title, Toast.LENGTH_LONG).show();
            });
        }, "oem").start();
    }

    private void runDrift(boolean forceSave) {
        if (picked.isEmpty()) {
            appendTerm(Tr.t("Сначала отметь пакеты.\n"));
            Toast.makeText(this, getString(R.string.revoke_need), Toast.LENGTH_SHORT).show();
            return;
        }
        markLog(forceSave ? "Новый эталон" : "Расхождения");
        mirrorFile = on("opt_logfile");
        final ArrayList<String> pkgs = new ArrayList<String>(picked);
        new Thread(() -> {
            String raw = captureSu(OemExtra.snapshotScript(pkgs), 50);
            if (raw == null) {
                runOnUiThread(() -> {
                    appendTerm("Root не ответил.\n");
                    Toast.makeText(this, Tr.t("Root не ответил."), Toast.LENGTH_LONG).show();
                });
                return;
            }
            boolean hadBase = raw.contains("\nBASE ") || raw.startsWith("BASE ");
            if (forceSave || !hadBase) {
                String saved = captureSu(OemExtra.saveBaselineScript(raw), 20);
                int n = OemExtra.countSnap(raw);
                runOnUiThread(() -> {
                    appendTerm("Эталон сохранён, пакетов " + n + ".\n" + (saved == null ? "" : saved + "\n"));
                    Toast.makeText(this, Tr.t("Эталон сохранён, пакетов ") + n, Toast.LENGTH_LONG).show();
                });
                return;
            }
            String drift = OemExtra.diff(raw);
            lastDrift = drift;
            runOnUiThread(() -> {
                if (drift.length() == 0) {
                    appendTerm("Слетевшего нет. Эталон и текущее совпали по тем флагам, которые модуль считает включёнными.\n");
                    Toast.makeText(this, Tr.t("Слетевшего нет"), Toast.LENGTH_LONG).show();
                } else {
                    appendTerm("Слетело:\n" + drift);
                    Toast.makeText(this, Tr.t("Есть расхождения, смотри терминал"), Toast.LENGTH_LONG).show();
                }
            });
        }, "drift").start();
    }

    private void repairDrift() {
        if (lastDrift == null || lastDrift.trim().length() == 0) {
            appendTerm(Tr.t("Чинить нечего. Сначала «Проверить расхождения».\n"));
            Toast.makeText(this, Tr.t("Сначала проверь расхождения"), Toast.LENGTH_SHORT).show();
            return;
        }
        markLog("Починка");
        mirrorFile = on("opt_logfile");
        final String drift = lastDrift;
        new Thread(() -> {
            String out = captureSu(OemExtra.repairScript(drift), 50);
            runOnUiThread(() -> {
                appendTerm(out == null ? "Root не ответил.\n" : out + "\n");
                Toast.makeText(this, out == null ? Tr.t("Root не ответил.") : Tr.t("Починка отработала, смотри терминал"), Toast.LENGTH_LONG).show();
            });
        }, "repair").start();
    }

    private void pickRole() {
        if (picked.isEmpty()) {
            appendTerm("Сначала отметь пакеты.\n");
            Toast.makeText(this, getString(R.string.revoke_need), Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[] {"Ничего не менять", "Звонки", "SMS"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Роль"))
                .setItems(labels, (dialog, which) -> {
                    if (which == 0) {
                        appendTerm("Роль не менялась.\n");
                        return;
                    }
                    runOem(OemExtra.roleScript(picked, which == 2 ? "sms" : "dialer"), which == 2 ? Tr.t("Роль SMS") : Tr.t("Роль звонков"));
                })
                .show();
    }

    private void markLog(String title) {
        String header = "\n==== " + stamp() + "  " + title + " ====\n";
        appendTerm(header);
        if (mirrorFile) {
            synchronized (fileBuf) {
                fileBuf.append(header);
            }
        }
    }

    private void scrollToTerm() {
        if (page == null || termScroll == null) {
            return;
        }
        page.post(() -> page.smoothScrollTo(0, Math.max(0, topInPage(termHead != null ? termHead : termScroll) - dp(48))));
    }

    /** На телефоне список ужимается так, чтобы снизу было видно слово «Диагностика». */
    private void fitList() {
        if (page == null || list == null || diagAnchor == null || Screen.twoColumns(this)) {
            return;
        }
        int viewport = page.getHeight();
        if (viewport < dp(240)) {
            return;
        }
        int listY = topInPage(list);
        int diagY = topInPage(diagAnchor);
        int listH = list.getHeight();
        if (listH <= 0 || diagY <= listY) {
            return;
        }
        int chrome = diagY - listY - listH;
        int desired = viewport - dp(72) - listY - chrome;
        if (desired < dp(360)) {
            desired = dp(360);
        }
        ViewGroup.LayoutParams lp = list.getLayoutParams();
        if (Math.abs(lp.height - desired) > dp(8)) {
            lp.height = desired;
            list.setLayoutParams(lp);
        }
    }

    private int topInPage(View target) {
        if (page == null || target == null) {
            return 0;
        }
        View content = page.getChildAt(0);
        int y = 0;
        View cursor = target;
        while (cursor != null && cursor != content && cursor != page) {
            y += cursor.getTop();
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        return y;
    }

    private static String statusCache;
    private static boolean statusReady;

    private void loadStatus() {
        if (statusReady) {
            applyStatus(statusCache);
            return;
        }
        new Thread(() -> {
            String out = captureSu(statusScript(), 8);
            statusCache = out;
            statusReady = true;
            runOnUiThread(() -> applyStatus(out));
        }).start();
    }

    private String statusScript() {
        return "set +e\n"
                + "id; echo\n"
                + "if ls /data/adb/modules 2>/dev/null | grep -qi lsposed; then echo LSPOSED_DIR; fi\n"
                + "DB=/data/adb/lspd/config/modules_config.db\n"
                + "if [ -f \"$DB\" ]; then echo LSPD_DB; fi\n"
                + "if command -v sqlite3 >/dev/null 2>&1 && [ -f \"$DB\" ]; then\n"
                + "  en=$(sqlite3 \"$DB\" \"select enabled from modules where module_pkg_name='ru.nickstokes215.appspermissions' limit 1;\" 2>/dev/null | tr -d '[:space:]')\n"
                + "  echo \"MODULE_DB ${en:-пусто}\"\n"
                + "  if [ \"$en\" = \"1\" ]; then echo MODULE_ON; fi\n"
                + "fi\n"
                + "settings put global s1p_grant_out WAIT\n"
                + "settings put global s1p_grant \"PING x x allow 7\"\n"
                + "i=0\n"
                + "while [ \"$i\" -lt 14 ]; do\n"
                + "  got=$(settings get global s1p_grant_out 2>/dev/null)\n"
                + "  case \"$got\" in OK*) echo \"XPOSED_BRIDGE $got\"; break;; esac\n"
                + "  i=$((i+1))\n"
                + "  sleep 0.12\n"
                + "done\n"
                + "exit 0\n";
    }

    private void applyStatus(String out) {
        if (statusView == null) {
            return;
        }
        if (out == null) {
            statusView.setText(Tr.t("Root: нет    ·    Xposed: не проверен"));
            statusView.setTextColor(Look.accent);
            return;
        }
        boolean root = out.contains("uid=0");
        boolean bridge = out.contains("XPOSED_BRIDGE");
        boolean lsposed = out.contains("LSPOSED_DIR") || out.contains("LSPD_DB") || out.contains("MODULE_ON") || out.contains("MODULE_DB");
        String xposed;
        if (bridge) {
            xposed = "Xposed: активен";
        } else if (lsposed) {
            xposed = "Xposed: стоит";
        } else {
            xposed = "Xposed: не найден";
        }
        statusView.setText((root ? Tr.t("Root: есть") : Tr.t("Root: нет")) + "    ·    " + xposed);
        if (root && (bridge || lsposed)) {
            statusView.setTextColor(Color.parseColor("#8FBF8F"));
        } else if (!root) {
            statusView.setTextColor(Look.accent);
        } else {
            statusView.setTextColor(Color.parseColor("#E0B15A"));
        }
    }

    private String captureSu(String script, int timeoutSec) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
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
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(StandardCharsets.UTF_8));
                raw.write('\n');
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(timeoutSec, java.util.concurrent.TimeUnit.SECONDS);
                reader.join(1500);
                if (!finished) {
                    process.destroyForcibly();
                    continue;
                }
                if (process.exitValue() == 0) {
                    return buf.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private void drainFile() {
        if (!mirrorFile) {
            return;
        }
        String data;
        synchronized (fileBuf) {
            if (fileBuf.length() == 0) {
                return;
            }
            data = fileBuf.toString();
            fileBuf.setLength(0);
        }
        synchronized (fileLock) {
            writeLogFile(data);
        }
    }

    private void writeLogFile(String data) {
        if (data == null || data.length() == 0) {
            return;
        }
        String b64 = Base64.encodeToString(data.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        String script = "mkdir -p /sdcard/Backup\n"
                + "printf '%s' '" + b64 + "' | base64 -d >> " + LOG_FILE + "\n"
                + "chmod 0644 " + LOG_FILE + " >/dev/null 2>&1 || true\n"
                + "exit 0\n";
        String out = captureSu(script, 25);
        if ((out == null || out.contains("not found") || out.contains("base64:")) && !fileErrorTold) {
            fileErrorTold = true;
            String why = out == null ? Tr.t("root не записал файл") : out.trim();
            runOnUiThread(() -> appendTerm("Файл лога не записался: " + why + "\n"));
        }
    }

    private void showSummary() {
        ScrollView scroll = new ScrollView(this);
        TextView body = text(summarize(termLog.toString()), 14, false, Look.text);
        body.setPadding(dp(16), dp(12), dp(16), dp(8));
        scroll.addView(body);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Look.bg);
        TextView title = text(getString(R.string.summary_title), 18, true, Look.text);
        title.setPadding(dp(16), dp(14), dp(16), dp(4));
        box.addView(title);
        int h = (int) (getResources().getDisplayMetrics().heightPixels * 0.46f);
        box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        AlertDialog dialog = new AlertDialog.Builder(this).setView(box).create();
        Button more = quiet(getString(R.string.summary_more));
        more.setOnClickListener(v -> showDetail(termLog.toString()));
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        moreLp.leftMargin = dp(16);
        moreLp.rightMargin = dp(16);
        moreLp.bottomMargin = dp(8);
        box.addView(more, moreLp);
        Button copy = quiet(getString(R.string.copy_log));
        copy.setOnClickListener(v -> {
            String logBody = termLog.length() == 0 ? "" : termLog.toString();
            ClipboardManager clips = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clips != null && logBody.length() > 0) {
                clips.setPrimaryClip(ClipData.newPlainText("appspermissions", logBody));
                Toast.makeText(this, Tr.t("Лог скопирован"), Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        copyLp.leftMargin = dp(16);
        copyLp.rightMargin = dp(16);
        copyLp.bottomMargin = dp(8);
        box.addView(copy, copyLp);
        Button close = button(getString(R.string.summary_close));
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.leftMargin = dp(16);
        btnLp.rightMargin = dp(16);
        btnLp.bottomMargin = dp(12);
        box.addView(close, btnLp);
        track(dialog, "summary");
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Look.bg));
        }
    }
    private void showDetail(String log) {
        ScrollView scroll = new ScrollView(this);
        TextView body = text(detailReport(log), 13, false, Look.text);
        body.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroll.addView(body);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Look.bg);
        TextView title = text(getString(R.string.summary_detail_title), 18, true, Look.text);
        title.setPadding(dp(16), dp(14), dp(16), dp(4));
        box.addView(title);
        int h = (int) (getResources().getDisplayMetrics().heightPixels * 0.62f);
        box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        AlertDialog dialog = new AlertDialog.Builder(this).setView(box).create();
        Button close = button(getString(R.string.summary_close));
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.leftMargin = dp(16);
        btnLp.rightMargin = dp(16);
        btnLp.bottomMargin = dp(12);
        box.addView(close, btnLp);
        track(dialog, "detail");
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Look.bg));
        }
    }

    private String detailReport(String log) {
        if (log == null) {
            log = "";
        }
        LinkedHashMap<String, GrantSlice> slices = new LinkedHashMap<String, GrantSlice>();
        String verifyPkg = null;
        String[] lines = log.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("OK pm ")) {
                String[] pair = splitPkgPerm(line.substring("OK pm ".length()));
                if (pair != null) {
                    slice(slices, pair[0]).runtime.add(shortPerm(pair[1]));
                }
            } else if (line.startsWith("NOTE ") && line.contains(" pm grant")) {
                String head = line.substring("NOTE ".length());
                int cut = head.indexOf(" pm grant");
                if (cut > 0) {
                    String[] pair = splitPkgPerm(head.substring(0, cut));
                    if (pair != null) {
                        slice(slices, pair[0]).skipped.add(shortPerm(pair[1])
                                + " — pm grant этот тип не ставит, его берёт специальный доступ");
                    }
                }
            } else if (line.startsWith("pm ") && line.contains("android.permission.")) {
                String[] pair = splitPkgPerm(line.substring("pm ".length()));
                if (pair != null) {
                    slice(slices, pair[0]).runtimeFail.add(shortPerm(pair[1]));
                }
            } else if (line.startsWith("VERIFY ")
                    && !line.startsWith("VERIFY OK ")
                    && !line.startsWith("VERIFY FAIL ")) {
                verifyPkg = line.substring("VERIFY ".length()).trim();
                slice(slices, verifyPkg);
            } else if (line.startsWith("VERIFY OK ") && verifyPkg != null) {
                slice(slices, verifyPkg).specialOk.add(line.substring("VERIFY OK ".length()).trim());
            } else if (line.startsWith("VERIFY FAIL ") && verifyPkg != null) {
                String rest = line.substring("VERIFY FAIL ".length()).trim();
                if (rest.contains("в манифесте нет")) {
                    slice(slices, verifyPkg).notDeclared.add(plainFail(rest));
                } else {
                    slice(slices, verifyPkg).specialFail.add(plainFail(rest));
                }
            } else if (line.startsWith("CHECK accessibility в списке ")) {
                String comp = line.substring("CHECK accessibility в списке ".length()).trim();
                slice(slices, pkgOf(comp)).notes.add("Сервис специальных возможностей включён: " + comp);
            } else if (line.startsWith("CHECK accessibility НЕ в списке ")) {
                String comp = line.substring("CHECK accessibility НЕ в списке ".length()).trim();
                int dot = comp.indexOf('.');
                String shown = comp;
                int space = comp.indexOf(' ');
                if (space > 0) {
                    shown = comp.substring(0, space);
                }
                slice(slices, pkgOf(shown)).notes.add(Tr.t("Сервис специальных возможностей не принят: ") + shown);
            } else if (line.startsWith("CHECK listener уже ") || line.startsWith("CHECK listener дописал ")) {
                String comp = line.startsWith("CHECK listener уже ")
                        ? line.substring("CHECK listener уже ".length()).trim()
                        : line.substring("CHECK listener дописал ".length()).trim();
                slice(slices, pkgOf(comp)).notes.add(Tr.t("Слушатель уведомлений: ") + comp);
            } else if (line.startsWith("CHECK простой ")) {
                String rest = line.substring("CHECK простой ".length()).trim();
                int sp = rest.indexOf(' ');
                String pkg = sp < 0 ? rest : rest.substring(0, sp);
                boolean ok = line.contains("ignore");
                slice(slices, pkg).notes.add(ok
                        ? Tr.t("Простой: галочка «останавливать при простое» снята.")
                        : Tr.t("Простой: подтверждения ignore в логе нет."));
            } else if (line.startsWith("CHECK whitelist ")) {
                boolean yes = line.endsWith(" да");
                String mid = line.substring("CHECK whitelist ".length()).trim();
                String pkg = mid.endsWith(" да") ? mid.substring(0, mid.length() - 3).trim()
                        : mid.endsWith(" нет") ? mid.substring(0, mid.length() - 4).trim() : mid;
                slice(slices, pkg).notes.add(yes
                        ? Tr.t("Энергосбережение: пакет в белом списке Android.")
                        : Tr.t("Энергосбережение: пакета в белом списке Android нет."));
            } else if (line.startsWith("BATTERY ") && line.endsWith(" whitelist")) {
                String pkg = line.substring("BATTERY ".length(), line.length() - " whitelist".length()).trim();
                slice(slices, pkg).notes.add(Tr.t("Батарея: whitelist подтверждён."));
            } else if (line.startsWith("FAIL battery ")) {
                slice(slices, line.substring("FAIL battery ".length()).trim().split(" ")[0])
                        .notes.add(Tr.t("Батарея: в белый список не встал."));
            }
        }
        if (slices.isEmpty()) {
            return Tr.t("В этом проходе строк о выданных правах нет. Если root не дан или пакет android в LSPosed не отмечен, смотри короткий итог.");
        }
        StringBuilder msg = new StringBuilder();
        msg.append(Tr.t("Здесь список по каждому приложению. «Не заявляло» — права в манифесте нет, ставить было нечего и пункта в Настройках не появится. Это не отказ системы.\n"));
        for (String pkg : slices.keySet()) {
            GrantSlice slice = slices.get(pkg);
            msg.append("\n").append(pkg).append("\n");
            appendBlock(msg, Tr.t("Обычные разрешения, система приняла"), slice.runtime);
            appendBlock(msg, "Обычные, pm grant не ставит", slice.skipped);
            appendBlock(msg, Tr.t("Обычные, команда вернула ошибку"), slice.runtimeFail);
            appendBlock(msg, Tr.t("Специальный доступ, режим встал"), slice.specialOk);
            appendBlock(msg, Tr.t("Специальный доступ, в манифесте есть, но не закрепилось"), slice.specialFail);
            appendBlock(msg, Tr.t("Приложение это не заявляло"), slice.notDeclared);
            appendBlock(msg, Tr.t("Ещё по этому пакету"), slice.notes);
        }
        return msg.toString();
    }

    private static GrantSlice slice(LinkedHashMap<String, GrantSlice> slices, String pkg) {
        GrantSlice slice = slices.get(pkg);
        if (slice == null) {
            slice = new GrantSlice();
            slices.put(pkg, slice);
        }
        return slice;
    }

    private static void appendBlock(StringBuilder msg, String title, ArrayList<String> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        msg.append("• ").append(title).append(" (").append(items.size()).append("):\n");
        for (int i = 0; i < items.size(); i++) {
            msg.append("  — ").append(items.get(i)).append("\n");
        }
    }

    /** «пакет разрешение». Разрешение начинается с android.permission. */
    private static String[] splitPkgPerm(String rest) {
        int mark = rest.indexOf(" android.permission.");
        if (mark <= 0) {
            return null;
        }
        return new String[] { rest.substring(0, mark).trim(), rest.substring(mark + 1).trim() };
    }

    private static String shortPerm(String perm) {
        String prefix = "android.permission.";
        if (perm.startsWith(prefix)) {
            return perm.substring(prefix.length());
        }
        return perm;
    }

    private static String pkgOf(String component) {
        int slash = component.indexOf('/');
        if (slash > 0) {
            return component.substring(0, slash);
        }
        return component;
    }

    private static final class GrantSlice {
        final ArrayList<String> runtime = new ArrayList<String>();
        final ArrayList<String> skipped = new ArrayList<String>();
        final ArrayList<String> runtimeFail = new ArrayList<String>();
        final ArrayList<String> specialOk = new ArrayList<String>();
        final ArrayList<String> specialFail = new ArrayList<String>();
        final ArrayList<String> notDeclared = new ArrayList<String>();
        final ArrayList<String> notes = new ArrayList<String>();
    }

    private String summarizeRevoke(String log) {
        int revoked = 0;
        int reset = 0;
        int oxygen = 0;
        int removed = 0;
        int skippedCore = 0;
        boolean dataKept = log.contains("не стирал");
        String result = "";
        String[] lines = log.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("REVOKED ")) {
                revoked++;
            } else if (line.startsWith("RESET ")) {
                reset++;
            } else if (line.startsWith("OXYGEN убрал ")) {
                oxygen++;
            } else if (line.startsWith("УБРАЛ ")) {
                removed++;
            } else if (line.contains("системное ядро не обнуляю")) {
                skippedCore++;
            } else if (line.startsWith("RESULT ")) {
                result = line.substring("RESULT ".length()).trim();
            }
        }
        StringBuilder msg = new StringBuilder();
        msg.append(Tr.t("Время: ")).append(stamp()).append("\n\n");
        msg.append(Tr.t("Это отзыв, не выдача. Данные приложений не стирались.\n\n"));
        msg.append(Tr.t("Что получилось:\n"));
        msg.append(Tr.t("• Пакетов с сбросом режимов: ")).append(reset).append(".\n");
        msg.append(Tr.t("• Снятых разрешений, которые система позволила снять: ")).append(revoked).append(".\n");
        msg.append(Tr.t("• Строк Oxygen только этих пакетов: ")).append(oxygen).append(".\n");
        msg.append(Tr.t("• Служб, вынутых из списков: ")).append(removed).append(".\n");
        if (skippedCore > 0) {
            msg.append(Tr.t("• Системное ядро пропущено: ")).append(skippedCore).append(Tr.t(". Интерфейс и настройки не обнулялись.\n"));
        }
        if (dataKept) {
            msg.append(Tr.t("• Файлы приложений на месте.\n"));
        }
        if (result.length() > 0) {
            msg.append("\n").append(result).append(".\n");
        }
        msg.append(Tr.t("\nПрава, которые ставятся сами при установке, остались. Это нормально для свежего пакета."));
        return msg.toString();
    }

    private String summarize(String log) {
        if (log == null) {
            log = "";
        }
        if (log.contains("ОТЗЫВ НАЧАЛ")) {
            return summarizeRevoke(log);
        }
        int verifyOk = 0;
        int verifyFail = 0;
        int notDeclared = 0;
        int pmOk = 0;
        ArrayList<String> fails = new ArrayList<String>();
        int accessOk = 0;
        int accessBad = 0;
        boolean idleOk = false;
        boolean whitelist = false;
        boolean whitelistNo = false;
        boolean oxygenWrote = log.contains("OXYGEN записал");
        boolean oxygenAlready = log.contains("OXYGEN уже");
        String[] lines = log.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("VERIFY OK ")) {
                verifyOk++;
            } else if (line.startsWith("VERIFY FAIL ")) {
                verifyFail++;
                String rest = line.substring("VERIFY FAIL ".length()).trim();
                if (rest.contains("в манифесте нет")) {
                    notDeclared++;
                } else if (fails.size() < 14) {
                    fails.add(plainFail(rest));
                }
            } else if (line.startsWith("OK pm ")) {
                pmOk++;
            } else if (line.contains("CHECK accessibility в списке")) {
                accessOk++;
            } else if (line.contains("CHECK accessibility НЕ в списке")) {
                accessBad++;
            } else if (line.startsWith("CHECK простой ") && line.contains("ignore")) {
                idleOk = true;
            } else if (line.startsWith("CHECK whitelist ") && line.endsWith(" да")) {
                whitelist = true;
            } else if (line.startsWith("CHECK whitelist ") && line.endsWith(" нет")) {
                whitelistNo = true;
            }
        }
        StringBuilder msg = new StringBuilder();
        msg.append(Tr.t("Время: ")).append(stamp()).append("\n\n");
        msg.append(Tr.t("Что просили:\n"));
        if (on("opt_runtime")) msg.append(Tr.t("• обычные разрешения\n"));
        if (on("opt_special")) msg.append(Tr.t("• специальный доступ\n"));
        if (on(BATTERY)) msg.append(Tr.t("• снять энергосбережение\n"));
        if (on("opt_idle")) msg.append(Tr.t("• не останавливать при простое\n"));
        if (on("opt_popup")) msg.append(Tr.t("• всплывающие окна из фона\n"));
        if (on("opt_listener")) msg.append(Tr.t("• уведомления устройства\n"));
        if (on("opt_access")) msg.append(Tr.t("• сервис специальных возможностей\n"));
        if (on("opt_vpn")) msg.append(Tr.t("• режим VPN\n"));
        if (on("opt_admin")) msg.append(Tr.t("• администратор устройства\n"));
        if (on("opt_links")) msg.append(Tr.t("• поддерживаемые ссылки: все, режим всегда\n"));
        msg.append("\nЧто получилось:\n");
        if (on("opt_runtime")) {
            msg.append(Tr.t("• Обычные разрешения: без ошибки прошло ")).append(pmOk).append(".\n");
        }
        if (on("opt_special") || on("opt_popup") || on("opt_vpn")) {
            msg.append(Tr.t("• Специальные режимы: встало ")).append(verifyOk)
                    .append(Tr.t(", не встало ")).append(verifyFail).append(".\n");
        }
        if (on("opt_access")) {
            if (accessBad == 0 && accessOk > 0) {
                msg.append(Tr.t("• Сервис специальных возможностей: включён.\n"));
            } else if (accessOk == 0 && accessBad == 0) {
                msg.append(Tr.t("• Сервис специальных возможностей: у выбранных приложений своей службы нет, включать было нечего.\n"));
            } else {
                msg.append(Tr.t("• Сервис специальных возможностей: список система не приняла.\n"));
            }
        }
        if (on("opt_idle")) {
            msg.append(idleOk
                    ? Tr.t("• Простой: галочка снята.\n")
                    : Tr.t("• Простой: подтверждения в логе нет.\n"));
        }
        if (on(BATTERY)) {
            if (whitelist && (oxygenWrote || oxygenAlready)) {
                msg.append(Tr.t("• Энергосбережение: белый список есть, запись Oxygen на месте.\n"));
            } else if (whitelist) {
                msg.append(Tr.t("• Энергосбережение: белый список Android есть. Страницу Oxygen сверь в логе.\n"));
            } else if (whitelistNo) {
                msg.append(Tr.t("• Энергосбережение: в белом списке пакета нет.\n"));
            } else {
                msg.append(Tr.t("• Энергосбережение: в этом проходе подтверждения не видно.\n"));
            }
        }
        if (fails.isEmpty() && notDeclared == 0 && accessBad == 0 && !log.contains("Root не дан") && !log.contains("system нет ответа")) {
            msg.append(Tr.t("\nОтказов по проверке нет.\n"));
        }
        if (notDeclared > 0) {
            msg.append(Tr.t("\nНе запрашивали: ")).append(notDeclared).append(Tr.t(" разрешений нет в манифесте приложения, ставить было нечего.\n"));
        }
        if (!fails.isEmpty()) {
            msg.append(Tr.t("\nНе встало:\n"));
            for (int i = 0; i < fails.size(); i++) {
                msg.append("• ").append(fails.get(i)).append("\n");
            }
            if (verifyFail - notDeclared > fails.size()) {
                msg.append(Tr.t("• и ещё ")).append(verifyFail - notDeclared - fails.size()).append("\n");
            }
        }
        if (log.contains("Root не дан")) {
            msg.append(Tr.t("\nRoot не дан. Разреши пакет в KernelSU. Строка статуса сверху как раз про это.\n"));
        }
        if (on("opt_logfile")) {
            msg.append(Tr.t("\nТот же текст дописан в файл:\n")).append(LOG_FILE)
                    .append(Tr.t("\nОчистка окна этот файл не стирает.\n"));
        }
        msg.append(Tr.t("\nКнопка «Подробнее» показывает, какое разрешение какому приложению встало."));
        return msg.toString();
    }

    private static String plainFail(String line) {
        String text = line;
        text = text.replace(" в манифесте нет, пункта в Настройках не будет", " — в манифесте нет, пункта не будет");
        text = text.replace(" в манифесте есть, режим остался default", " — в манифесте есть, но режим не закрепился");
        text = text.replace(" это режим appops, не пункт манифеста. Запись осталась default.", " — режим не закрепился");
        return text;
    }

    private void showDiagnostics() {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.diagnostics));
        LinearLayout diagRoot = new LinearLayout(this);
        diagRoot.setOrientation(LinearLayout.VERTICAL);
        diagRoot.setPadding(dp(12), dp(8), dp(12), dp(8));
        TextView info = text(getString(R.string.diagnostics) + ": " + getString(R.string.waiting_command), 12, false, Look.muted);
        diagRoot.addView(info);
        // Reuse existing term if available, or create simple one
        if (term != null) {
            ScrollView sv = new ScrollView(this);
            sv.addView(term);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300));
            diagRoot.addView(sv, lp);
        }
        Button close = button(getString(R.string.clear));
        close.setOnClickListener(v -> { /* dialog dismiss handled by system */ });
        diagRoot.addView(close);
        builder.setView(diagRoot);
        builder.setPositiveButton(android.R.string.ok, null);
        builder.show();
    }

}
