package ru.nickstokes215.appspermissions;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Плитка шторки. По нажатию открывает «Выдачу привилегий» и без диалога
 * выдаёт все права пакету, который остался за шторкой. Итог — уведомление.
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
        tile.updateTile();
    }

    @Override
    public void onClick() {
        Tr.attach(this);
        unlockAndRun(this::runTile);
    }

    private void runTile() {
        final int user = GrantEngine.user(this);
        Intent open = new Intent(this, GrantActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("from_tile", true);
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
        final Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(Tr.t("выдаю"));
            tile.updateTile();
        }
        new Thread(() -> {
            String pkg = GrantEngine.front();
            String out;
            boolean ok = false;
            if (pkg.length() == 0) {
                out = Tr.t("На заднем плане нет пакета. Открой приложение и нажми плитку снова.");
                GrantEngine.fail(GrantTile.this, Tr.t("Не выдано"), out);
            } else {
                out = GrantEngine.grant(GrantTile.this, pkg, user);
                ok = out != null && out.contains("GRANT_DONE");
            }
            String line = (ok ? Tr.t("Плитка: выдано ") : Tr.t("Плитка: не выдано "))
                    + (pkg.length() == 0 ? "" : pkg + " user " + user + "\n")
                    + (out == null ? "" : out);
            TargetStore.put(GrantTile.this, "tile_last", line);
            final String shown = pkg.length() == 0 ? Tr.t("нет пакета") : pkg;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                Tile done = getQsTile();
                if (done != null) {
                    done.setState(Tile.STATE_INACTIVE);
                    done.setSubtitle(shown);
                    done.updateTile();
                }
            });
        }, "tile-grant").start();
    }
}
