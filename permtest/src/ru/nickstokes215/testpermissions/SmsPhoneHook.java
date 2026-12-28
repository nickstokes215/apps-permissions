package ru.nickstokes215.testpermissions;

import android.app.Application;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.telephony.SmsManager;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Только com.android.phone. Чужой трафик не смотрит.
 * Тестовое приложение шлёт явный интент, здесь вызывается SmsManager.injectSmsPdu.
 */
public final class SmsPhoneHook implements IXposedHookLoadPackage {

    public static final String ACTION = "ru.nickstokes215.testpermissions.INJECT_SMS";
    public static final String RESULT = "ru.nickstokes215.testpermissions.INJECT_SMS_RESULT";
    private static boolean armed;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !"com.android.phone".equals(lpparam.packageName)) {
            return;
        }
        XposedBridge.hookAllMethods(Application.class, "onCreate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof Application)) {
                    return;
                }
                arm((Application) param.thisObject);
            }
        });
    }

    private static void arm(Application app) {
        if (armed) {
            return;
        }
        armed = true;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || !ACTION.equals(intent.getAction())) {
                    return;
                }
                byte[] pdu = intent.getByteArrayExtra("pdu");
                int subId = intent.getIntExtra("subId", -1);
                String line;
                try {
                    if (pdu == null || pdu.length == 0) {
                        throw new IllegalArgumentException("пустой pdu");
                    }
                    SmsManager manager = SmsManager.getSmsManagerForSubscriptionId(subId);
                    manager.getClass()
                            .getMethod("injectSmsPdu", byte[].class, String.class, PendingIntent.class)
                            .invoke(manager, pdu, "3gpp", null);
                    line = "INJECT_OK phone subId " + subId;
                } catch (Throwable t) {
                    Throwable cur = t.getCause() == null ? t : t.getCause();
                    line = "ERR phone " + cur.getClass().getSimpleName()
                            + (cur.getMessage() == null ? "" : ": " + cur.getMessage());
                }
                Intent back = new Intent(RESULT);
                back.setPackage("ru.nickstokes215.testpermissions");
                back.putExtra("line", line);
                context.sendBroadcast(back);
            }
        };
        IntentFilter filter = new IntentFilter(ACTION);
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }
        XposedBridge.log("TestPermissions: приём тестового SMS в com.android.phone");
    }
}
