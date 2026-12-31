package ru.nickstokes215.testpermissions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Кнопка на тестовом уведомлении. Слушатель, если включён, увидит его отдельно. */
public final class LiveNoteTap extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        String which = intent == null ? "" : intent.getStringExtra("which");
        LiveLab.report(Tr.t("Кнопка уведомления нажата: ") + (which == null || which.length() == 0 ? Tr.t("без имени") : Tr.t(which)) + ".");
    }
}
