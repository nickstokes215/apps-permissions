package ru.nickstokes215.appspermissions;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Плитка шторки: пакет на переднем плане получает полный доступ. */
public final class GrantTile extends TileService {

    @Override
    public void onStartListening() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setLabel("Выдать текущему");
        tile.setState(Tile.STATE_INACTIVE);
        tile.updateTile();
    }

    @Override
    public void onClick() {
        unlockAndRun(() -> {
            Tile tile = getQsTile();
            if (tile != null) {
                tile.setState(Tile.STATE_ACTIVE);
                tile.setSubtitle("смотрю экран");
                tile.updateTile();
            }
            new Thread(() -> {
                String pkg = GrantEngine.front();
                int user = GrantEngine.user(this);
                if (pkg.length() > 0) {
                    GrantEngine.grant(this, pkg, user);
                }
                final String shown = pkg.length() == 0 ? "нет пакета" : pkg;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    Tile done = getQsTile();
                    if (done != null) {
                        done.setState(Tile.STATE_INACTIVE);
                        done.setSubtitle(shown);
                        done.updateTile();
                    }
                });
            }, "tile-grant").start();
        });
    }
}
