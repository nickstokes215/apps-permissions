package ru.nickstokes215.testpermissions;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Telephony;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Запуск: CLASSPATH=apk app_process /system/bin ru.nickstokes215.testpermissions.SmsRootInjector subId pduHex
 * Сначала ISms.injectSmsPduForSubscriber. Если сервис или сигнатура чужие — явный SMS_DELIVER.
 */
public final class SmsRootInjector {

    private SmsRootInjector() {
    }

    public static void main(String[] args) {
        int code = 1;
        try {
            if (args == null || args.length < 2) {
                System.out.println("ERR нужны subId и pduHex");
                System.exit(1);
                return;
            }
            int subId = Integer.parseInt(args[0]);
            byte[] pdu = hex(args[1]);
            System.out.println("STEP subId " + subId);
            System.out.println("STEP pdu " + pdu.length + " байт");
            System.out.flush();
            try {
                inject(subId, pdu);
                System.out.println("INJECT_OK");
                code = 0;
            } catch (Throwable primary) {
                System.out.println("ERR isms " + text(primary));
                primary.printStackTrace(System.err);
                System.out.flush();
                fallback(subId, pdu);
                System.out.println("FALLBACK_OK");
                code = 0;
            }
        } catch (Throwable t) {
            System.out.println("ERR " + text(t));
            t.printStackTrace(System.err);
            code = 1;
        }
        System.out.flush();
        System.err.flush();
        System.exit(code);
    }

    private static void inject(int subId, byte[] pdu) throws Exception {
        Class<?> manager = Class.forName("android.os.ServiceManager");
        IBinder binder = (IBinder) manager.getMethod("getService", String.class).invoke(null, "isms");
        if (binder == null) {
            throw new IllegalStateException("сервис isms не найден");
        }
        System.out.println("STEP isms есть");
        Class<?> stub = Class.forName("com.android.internal.telephony.ISms$Stub");
        Object sms = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
        if (sms == null) {
            throw new IllegalStateException("ISms пустой");
        }
        Method exact = null;
        try {
            exact = sms.getClass().getMethod("injectSmsPduForSubscriber",
                    int.class, byte[].class, String.class, android.app.PendingIntent.class);
        } catch (NoSuchMethodException ignored) {
            exact = null;
        }
        if (exact != null) {
            System.out.println("STEP вызов injectSmsPduForSubscriber(int, byte[], String, PendingIntent)");
            exact.invoke(sms, Integer.valueOf(subId), pdu, "3gpp", null);
            return;
        }
        Method[] methods = sms.getClass().getMethods();
        for (int i = 0; i < methods.length; i++) {
            Method method = methods[i];
            if (!"injectSmsPduForSubscriber".equals(method.getName())) {
                continue;
            }
            Class<?>[] types = method.getParameterTypes();
            System.out.println("STEP другая сигнатура " + method);
            if (types.length < 3 || types[0] != int.class || types[1] != byte[].class || types[2] != String.class) {
                continue;
            }
            Object[] call = new Object[types.length];
            call[0] = Integer.valueOf(subId);
            call[1] = pdu;
            call[2] = "3gpp";
            method.invoke(sms, call);
            return;
        }
        throw new NoSuchMethodException("injectSmsPduForSubscriber нет на этом ISms");
    }

    /** Явный SMS_DELIVER приложению по умолчанию, затем общий SMS_RECEIVED. Не am broadcast. */
    private static void fallback(int subId, byte[] pdu) throws Exception {
        if (Looper.myLooper() == null) {
            Looper.prepareMainLooper();
        }
        Class<?> threadClass = Class.forName("android.app.ActivityThread");
        Object thread = threadClass.getMethod("systemMain").invoke(null);
        Context context = (Context) threadClass.getMethod("getSystemContext").invoke(thread);
        String pkg = Telephony.Sms.getDefaultSmsPackage(context);
        System.out.println("STEP sms-пакет " + (pkg == null ? "нет" : pkg));
        Object[] pdus = new Object[] {pdu};
        Intent deliver = new Intent("android.provider.Telephony.SMS_DELIVER");
        fill(deliver, pdus, subId);
        if (pkg != null) {
            ComponentName component = receiver(context, pkg);
            if (component != null) {
                deliver.setComponent(component);
                System.out.println("STEP компонент " + component.flattenToShortString());
            } else {
                deliver.setPackage(pkg);
                System.out.println("STEP пакет без компонента " + pkg);
            }
        }
        context.sendBroadcast(deliver, "android.permission.RECEIVE_SMS");
        System.out.println("STEP SMS_DELIVER отправлен");
        Intent received = new Intent("android.provider.Telephony.SMS_RECEIVED");
        fill(received, pdus, subId);
        context.sendBroadcast(received, "android.permission.RECEIVE_SMS");
        System.out.println("STEP SMS_RECEIVED отправлен");
    }

    private static void fill(Intent intent, Object[] pdus, int subId) {
        intent.putExtra("pdus", pdus);
        intent.putExtra("format", "3gpp");
        intent.putExtra("subscription", subId);
        intent.putExtra("android.telephony.extra.SUBSCRIPTION_INDEX", subId);
        intent.putExtra("slot", 0);
        // FLAG_RECEIVER_INCLUDE_BACKGROUND: в SDK спрятан, на устройстве это 0x01000000.
        intent.addFlags(0x01000000);
    }

    private static ComponentName receiver(Context context, String pkg) {
        try {
            Intent probe = new Intent("android.provider.Telephony.SMS_DELIVER");
            probe.setPackage(pkg);
            List<ResolveInfo> list = context.getPackageManager().queryBroadcastReceivers(probe, 0);
            if (list == null) {
                return null;
            }
            for (int i = 0; i < list.size(); i++) {
                ResolveInfo info = list.get(i);
                if (info.activityInfo != null && pkg.equals(info.activityInfo.packageName)) {
                    return new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static byte[] hex(String raw) {
        String text = raw.trim();
        if ((text.length() & 1) == 1) {
            throw new IllegalArgumentException("нечётный hex");
        }
        byte[] out = new byte[text.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static String text(Throwable t) {
        Throwable cur = t;
        if (cur instanceof java.lang.reflect.InvocationTargetException && cur.getCause() != null) {
            cur = cur.getCause();
        }
        String message = cur.getMessage();
        return cur.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }
}
