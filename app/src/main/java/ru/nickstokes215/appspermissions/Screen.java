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
        android.content.res.Configuration configuration = activity.getResources().getConfiguration();
        int width = configuration.screenWidthDp;
        int height = configuration.screenHeightDp;
        if (width < 600) {
            return Posture.COVER;
        }
        // Широкий, но низкий: flex или альбом внешнего. Через шарнир колонку не тянем.
        if (height < 520) {
            return Posture.FLEX;
        }
        return Posture.INNER;
    }

    /** Две колонки на раскрытом внутреннем экране и на планшете. На flex — одна. */
    public static boolean twoColumns(Activity activity) {
        return posture(activity) == Posture.INNER;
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
            } else {
                int id = activity.getResources().getIdentifier("status_bar_height", "dimen", "android");
                if (id > 0) {
                    top = activity.getResources().getDimensionPixelSize(id);
                }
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
}