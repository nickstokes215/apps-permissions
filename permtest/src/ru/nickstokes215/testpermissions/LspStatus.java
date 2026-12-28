package ru.nickstokes215.testpermissions;

import androidx.annotation.Keep;

/**
 * Две точки для проверки, что LSPosed реально загрузил этот пакет.
 * Пока хука нет, оба ответа пустые. Методы статические: в Java это то же,
 * что @JvmStatic в Kotlin, R8 их не заинлайнит из-за @Keep.
 */
@Keep
public final class LspStatus {

    public static final String ACTION_PING = BuildConfig.APPLICATION_ID + ".LSPOSED_PING";
    public static final String ACTION_PONG = BuildConfig.APPLICATION_ID + ".LSPOSED_PONG";

    private LspStatus() {
    }

    @Keep
    public static boolean isSelfHooked() {
        return false;
    }

    @Keep
    public static int getXposedApiVersion() {
        return -1;
    }
}
