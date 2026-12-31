package ru.nickstokes215.testpermissions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Пинг счётчика, окно из фона и полный экран. Будильник будит процесс, даже если экран погашен. */
public final class SurviveTick extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (Bench.BAL.equals(action)) {
            Bench.onBal(context);
        } else if (Bench.FSI.equals(action)) {
            Bench.onFsi(context);
        } else {
            Bench.onTick(context);
        }
    }
}
