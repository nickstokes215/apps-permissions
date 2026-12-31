package ru.nickstokes215.testpermissions;

import android.content.Context;
import android.content.res.Configuration;

/** Палитра стенда. Material You по умолчанию выключен: чёрный или светлый, без цветов обоев. */
public final class Look {

    public static boolean light;
    public static int bg = 0xFF000000;
    public static int card = 0xFF141414;
    public static int text = 0xFFFFFFFF;
    public static int body = 0xFFB5B5B5;
    public static int muted = 0xFF8A8A8A;
    public static int stroke = 0xFF2A2A2A;
    public static int line = 0xFF2A2A2A;
    public static int accent = 0xFFEB0028;
    public static int onAccent = 0xFFFFFFFF;
    public static int chip = 0xFF1A1A1A;

    public static android.graphics.Typeface face = android.graphics.Typeface.SANS_SERIF;
    public static float fontScale = 1f;

    private Look() {
    }

    public static void apply(Context context) {
        String mode = "dark";
        boolean dynamic = true;
        try {
            android.content.SharedPreferences prefs = context.getSharedPreferences("probe", Context.MODE_PRIVATE);
            mode = prefs.getString("theme_mode", "dark");
            dynamic = prefs.getBoolean("theme_dynamic", false);
        } catch (Throwable ignored) {
        }
        boolean useLight = false;
        if ("light".equals(mode)) {
            useLight = true;
        } else if (!"dark".equals(mode) && context != null) {
            int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            useLight = night == Configuration.UI_MODE_NIGHT_NO;
        }
        light = useLight;
        if (useLight) {
            bg = 0xFFF4F4F4;
            card = 0xFFFFFFFF;
            text = 0xFF111111;
            body = 0xFF3A3A3A;
            muted = 0xFF6A6A6A;
            stroke = 0xFFE4E4E4;
            line = 0xFFE6E6E6;
            accent = 0xFFB00020;
            onAccent = 0xFFFFFFFF;
            chip = 0xFFF0F0F0;
        } else {
            bg = 0xFF000000;
            card = 0xFF141414;
            text = 0xFFFFFFFF;
            body = 0xFFB5B5B5;
            muted = 0xFF8A8A8A;
            stroke = 0xFF2A2A2A;
            line = 0xFF2A2A2A;
            accent = 0xFFEB0028;
            onAccent = 0xFFFFFFFF;
            chip = 0xFF1A1A1A;
        }
        if (!dynamic || context == null || android.os.Build.VERSION.SDK_INT < 31) {
            paintFont(context);
            return;
        }
        if (useLight) {
            bg = tone(context, "system_neutral1_50", bg);
            card = tone(context, "system_neutral1_10", card);
            text = tone(context, "system_neutral1_900", text);
            body = tone(context, "system_neutral2_700", body);
            muted = tone(context, "system_neutral2_500", muted);
            stroke = tone(context, "system_neutral2_200", stroke);
            line = tone(context, "system_neutral2_100", line);
            accent = tone(context, "system_accent1_600", accent);
            onAccent = tone(context, "system_accent1_50", onAccent);
            chip = tone(context, "system_neutral2_100", chip);
        } else {
            bg = tone(context, "system_neutral1_900", bg);
            card = tone(context, "system_neutral1_800", card);
            text = tone(context, "system_neutral1_50", text);
            body = tone(context, "system_neutral2_200", body);
            muted = tone(context, "system_neutral2_400", muted);
            stroke = tone(context, "system_neutral2_700", stroke);
            line = tone(context, "system_neutral1_700", line);
            accent = tone(context, "system_accent1_200", accent);
            onAccent = tone(context, "system_accent1_800", onAccent);
            chip = tone(context, "system_neutral1_700", chip);
        }
        paintFont(context);
    }

    private static void paintFont(Context context) {
        String fam = "sans";
        String size = "m";
        try {
            if (context != null) {
                android.content.SharedPreferences prefs = context.getSharedPreferences("probe", Context.MODE_PRIVATE);
                fam = prefs.getString("font_family", "sans");
                size = prefs.getString("font_scale", "m");
            }
        } catch (Throwable ignored) {
        }
        if ("serif".equals(fam)) {
            face = android.graphics.Typeface.SERIF;
        } else if ("mono".equals(fam)) {
            face = android.graphics.Typeface.MONOSPACE;
        } else {
            face = android.graphics.Typeface.SANS_SERIF;
        }
        if ("s".equals(size)) {
            fontScale = 0.85f;
        } else if ("l".equals(size)) {
            fontScale = 1.18f;
        } else if ("xl".equals(size)) {
            fontScale = 1.36f;
        } else {
            fontScale = 1f;
        }
    }

    private static int tone(Context context, String name, int fallback) {
        try {
            int id = context.getResources().getIdentifier(name, "color", "android");
            if (id == 0) {
                return fallback;
            }
            int color = context.getColor(id);
            if ((color >>> 24) == 0) {
                return fallback;
            }
            return color;
        } catch (Throwable t) {
            return fallback;
        }
    }
}
