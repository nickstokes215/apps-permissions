package ru.nickstokes215.appspermissions;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Мост живёт только в процессе системы. У этого процесса uid 1000 и пакет android.
 * В остальные приложения модуль не входит: кастомизация «Настроек 1+» сюда не переезжала.
 */
public final class MainHook implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !"android".equals(lpparam.packageName)) {
            return;
        }
        try {
            GrantBridge.install();
        } catch (Throwable t) {
            XposedBridge.log((String) ("AppsPermissions: мост не встал: " + t));
        }
    }
}
