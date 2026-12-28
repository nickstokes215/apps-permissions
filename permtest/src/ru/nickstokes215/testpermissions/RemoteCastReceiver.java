package ru.nickstokes215.testpermissions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** adb shell am broadcast -a ru.nickstokes215.testpermissions.SIMULATE_REMOTE_CAST */
public final class RemoteCastReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null || !CastIncoming.ACTION.equals(intent.getAction())) {
                return;
            }
            CastIncoming.show(context);
        } catch (Throwable t) {
            ScreenCastService.noteError(ScreenCastService.describe(t), true);
        }
    }
}
