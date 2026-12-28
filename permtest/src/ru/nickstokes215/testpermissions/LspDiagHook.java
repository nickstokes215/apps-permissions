package ru.nickstokes215.testpermissions;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import androidx.annotation.Keep;

import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Только диагностика. Входящее SMS и пропущенный вызов здесь не обрабатываются.
 */
@Keep
public final class LspDiagHook implements IXposedHookLoadPackage {

    private static final AtomicBoolean ARMED = new AtomicBoolean(false);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            if (lpparam == null || lpparam.packageName == null) {
                return;
            }
            if (BuildConfig.APPLICATION_ID.equals(lpparam.packageName)) {
                hookSelf(lpparam);
            }
            if (lpparam.isFirstApplication
                    && !BuildConfig.APPLICATION_ID.equals(lpparam.packageName)
                    && !"android".equals(lpparam.packageName)) {
                hookPing(lpparam);
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static void hookSelf(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        Class<?> status = lpparam.classLoader.loadClass("ru.nickstokes215.testpermissions.LspStatus");
        XposedBridge.hookAllMethods(status, "isSelfHooked", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                param.setResult(Boolean.TRUE);
            }
        });
        XposedBridge.hookAllMethods(status, "getXposedApiVersion", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    param.setResult(Integer.valueOf(XposedBridge.getXposedVersion()));
                } catch (Throwable t) {
                    XposedBridge.log(t);
                    param.setResult(Integer.valueOf(-1));
                }
            }
        });
    }

    private static void hookPing(final XC_LoadPackage.LoadPackageParam lpparam) {
        XposedBridge.hookAllMethods(Application.class, "onCreate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (!(param.thisObject instanceof Application)) {
                        return;
                    }
                    if (!ARMED.compareAndSet(false, true)) {
                        return;
                    }
                    register((Application) param.thisObject, lpparam);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
    }

    private static void register(Application app, final XC_LoadPackage.LoadPackageParam lpparam) {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                try {
                    if (intent == null || !LspStatus.ACTION_PING.equals(intent.getAction())) {
                        return;
                    }
                    String nonce = intent.getStringExtra("nonce");
                    if (nonce == null || nonce.length() == 0) {
                        return;
                    }
                    Intent pong = new Intent(LspStatus.ACTION_PONG);
                    pong.setPackage(BuildConfig.APPLICATION_ID);
                    pong.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                    pong.putExtra("nonce", nonce);
                    pong.putExtra("packageName", lpparam.packageName);
                    pong.putExtra("processName", lpparam.processName);
                    pong.putExtra("pid", android.os.Process.myPid());
                    pong.putExtra("uid", android.os.Process.myUid());
                    pong.putExtra("apiVersion", XposedBridge.getXposedVersion());
                    context.sendBroadcast(pong);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        };
        IntentFilter filter = new IntentFilter(LspStatus.ACTION_PING);
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }
    }
}
