package ru.nickstokes215.appspermissions;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Плитка шторки. Пакет читается до открытия модуля: это приложение,
 * которое сейчас под шторкой. Ему сразу пишутся все права. Итог — уведомление.
 * Чужой пакет из истории задач не берётся.
 */
public final class GrantTile extends TileService {

    @Override
    public void onStartListening() {
        Tr.attach(this);
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setLabel(getString(R.string.tile_label));
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_qs_tile));
        tile.setState(Tile.STATE_INACTIVE);
        String seen = TargetStore.get(this, "tile_seen", "");
        tile.setSubtitle(appLabel(seen));
        tile.updateTile();
        new Thread(() -> {
            String pkg = GrantEngine.sight().pkg;
            if (pkg != null && pkg.length() > 0) {
                TargetStore.put(GrantTile.this, "tile_seen", pkg);
            }
            final String shown = pkg == null ? "" : pkg;
            new Handler(Looper.getMainLooper()).post(() -> {
                Tile live = getQsTile();
                if (live == null) {
                    return;
                }
                live.setSubtitle(appLabel(shown));
                live.setState(Tile.STATE_INACTIVE);
                live.updateTile();
            });
        }, "tile-watch").start();
    }

    @Override
    public void onClick() {
        Tr.attach(this);
        unlockAndRun(this::runTile);
    }

    private void runTile() {
        // Пакет фиксируется здесь, пока шторка ещё открыта и наш экран не стал текущим.
        GrantEngine.Sight hit = GrantEngine.sight();
        String pkg = hit.pkg;
        int user = hit.user;
        if (pkg == null || pkg.length() == 0) {
            pkg = TargetStore.get(this, "tile_seen", "");
            user = GrantEngine.user(this);
        }
        if (pkg == null) {
            pkg = "";
        }
        final String target = pkg;
        final int userId = user;
        TargetStore.put(this, "tile_target", target);
        TargetStore.put(this, "tile_seen", target);
        try {
            android.widget.Toast.makeText(this,
                    Tr.t("Плитка выдаёт права. Обычно 1–2 минуты."),
                    android.widget.Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(appLabel(target));
            tile.updateTile();
        }
        Intent open = new Intent(this, GrantActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("from_tile", true);
        open.putExtra("tile_pkg", target);
        open.putExtra("tile_user", userId);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(this, 70, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(open);
            }
        } catch (Throwable t) {
            try {
                startActivity(open);
            } catch (Throwable ignored) {
            }
        }
        new Thread(() -> {
            RootShell.exec(
                    "pm grant --user 0 ru.nickstokes215.appspermissions android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true\n"
                            + "cmd appops set ru.nickstokes215.appspermissions POST_NOTIFICATION allow >/dev/null 2>&1 || true\n"
                            + "exit 0\n", 8);
            String out;
            boolean ok = false;
            if (target.length() == 0) {
                out = Tr.t("Под шторкой нет пакета. Открой нужное приложение и нажми плитку снова.");
                GrantEngine.fail(GrantTile.this, Tr.t("Плитка: не выдано"), out);
            } else {
                GrantEngine.fail(GrantTile.this, Tr.t("Плитка: выдаю"), target + " · user " + userId);
                out = GrantEngine.grant(GrantTile.this, target, userId, stage -> {
                    final String text = Tr.t("Плитка:") + " " + stage;
                    new Handler(Looper.getMainLooper()).post(() -> {
                        try {
                            android.widget.Toast.makeText(GrantTile.this, text, android.widget.Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {
                        }
                    });
                });
                ok = out != null && out.contains("GRANT_DONE");
            }
            String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date());
            String line = "[" + stamp + "] "
                    + (ok ? Tr.t("Плитка: выдано") : Tr.t("Плитка: не выдано"))
                    + (target.length() == 0 ? "" : " " + target + " user " + userId)
                    + "\n" + (out == null ? "" : out);
            TargetStore.put(GrantTile.this, "tile_last", line);
            final boolean shownOk = ok;
            final String shown = appLabel(target);
            new Handler(Looper.getMainLooper()).post(() -> {
                Tile done = getQsTile();
                if (done != null) {
                    done.setState(shownOk ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                    done.setSubtitle(shown);
                    done.updateTile();
                }
            });
        }, "tile-grant").start();
    }

    private String appLabel(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return getString(R.string.tile_wait);
        }
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (label != null && label.length() > 0) {
                String text = label.toString();
                return text.length() > 24 ? text.substring(0, 24) : text;
            }
        } catch (Throwable ignored) {
        }
        return shortName(pkg);
    }

    private static String shortName(String pkg) {
        int dot = pkg.lastIndexOf('.');
        String tail = dot >= 0 && dot < pkg.length() - 1 ? pkg.substring(dot + 1) : pkg;
        return tail.length() > 18 ? tail.substring(0, 18) : tail;
    }
}
