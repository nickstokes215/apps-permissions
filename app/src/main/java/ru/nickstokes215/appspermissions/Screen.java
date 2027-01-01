package ru.nickstokes215.appspermissions;

import android.app.Activity;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Отступы от выреза и раскладка под OnePlus Open: внешний экран, раскрытый внутренний и flex. */
public final class Screen {

    private Screen() {
    }

    public static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    /** Внешний экран, полусложенный flex и раскрытый внутренний. */
    public enum Posture {
        COVER, FLEX, INNER
    }

    public static Posture posture(Activity activity) {
        Fold fold = Fold.read(activity);
        if (fold.widthDp < 600) {
            return Posture.COVER;
        }
        if (fold.stacked() || fold.heightDp < 520) {
            return Posture.FLEX;
        }
        return Posture.INNER;
    }

    /** Две колонки только мимо вертикального сгиба. На столе и на крышке — одна. */
    public static boolean twoColumns(Activity activity) {
        return Fold.read(activity).sideBySide();
    }

    public static int iconColumns(Activity activity) {
        Posture posture = posture(activity);
        if (posture == Posture.COVER) {
            return 4;
        }
        if (posture == Posture.FLEX) {
            return 6;
        }
        int width = activity.getResources().getConfiguration().screenWidthDp;
        return width >= 1000 ? 8 : 6;
    }

    public static void apply(Activity activity, View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            activity.getWindow().setDecorFitsSystemWindows(false);
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = 0;
            int top = 0;
            int right = 0;
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            }
            if (top <= 0) {
                top = bar(activity, "status_bar_height", 28);
            }
            if (bottom <= 0) {
                bottom = bar(activity, "navigation_bar_height", 24);
            }
            // Системные панели не дают тексту заехать под статус-бар.
            // Сбоку 5 dp и тем же цветом, что фон выбранной темы.
            int side = Math.round(5 * activity.getResources().getDisplayMetrics().density);
            view.setBackgroundColor(Look.bg);
            activity.getWindow().setBackgroundDrawable(new ColorDrawable(Look.bg));
            view.setPadding(left + side, top, right + side, bottom);
            if (view instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) view).setClipToPadding(true);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                return WindowInsets.CONSUMED;
            }
            return insets;
        });
        root.requestApplyInsets();
    }

    /** Полноэкранный диалог не залезает под статус-бар и навбар. */
    public static void dialog(android.app.Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) {
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            dialog.getWindow().setDecorFitsSystemWindows(false);
        }
        android.view.View decor = dialog.getWindow().getDecorView();
        decor.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = 0;
            int bottom = 0;
            int left = 0;
            int right = 0;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            }
            if (top <= 0) {
                top = bar(view.getContext(), "status_bar_height", 28);
            }
            if (bottom <= 0) {
                bottom = bar(view.getContext(), "navigation_bar_height", 24);
            }
            view.setPadding(left, top, right, bottom);
            return insets;
        });
        decor.requestApplyInsets();
    }

    private static int bar(android.content.Context context, String name, int dpFallback) {
        int id = context.getResources().getIdentifier(name, "dimen", "android");
        if (id > 0) {
            return context.getResources().getDimensionPixelSize(id);
        }
        return Math.round(dpFallback * context.getResources().getDisplayMetrics().density);
    }
}