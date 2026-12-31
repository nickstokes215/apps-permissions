package ru.nickstokes215.testpermissions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Приёмник точного будильника. Считает, насколько секунда срабатывания уехала от +10 с. */
public final class LiveAlarm extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        long planned = context.getSharedPreferences("probe", Context.MODE_PRIVATE).getLong("alarm_at", 0L);
        long now = System.currentTimeMillis();
        if (planned <= 0L) {
            LiveLab.report("Будильник проснулся, но время постановки потеряно.");
            return;
        }
        long late = now - planned;
        LiveLab.report(Tr.t("Будильник: план +10 с, фактическая задержка ") + late + Tr.t(" мс от назначенной точки")
                + (late > 2500L ? Tr.t(". Система сдвинула точный будильник.") : "."));
    }
}
