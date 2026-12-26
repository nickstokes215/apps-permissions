package ru.nickstokes215.appspermissions;

/**
 * Запускается как uid 1000 через app_process.
 * Кладёт пакет в системные списки «Платные SMS» и «Запуск NFC-меткой».
 * Обычный пакет туда сам не попадает: согласия ещё не было, метку ещё не сканировали.
 */
public final class SysReg {
    public static void main(String[] args) {
        if (args == null || args.length < 1 || args[0].length() == 0) {
            System.out.println("NO PKG");
            return;
        }
        String pkg = args[0];
        Object ctx = systemContext();
        premium(pkg);
        nfc(ctx, pkg);
    }

    private static Object systemContext() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object main = thread.getMethod("systemMain").invoke(null);
            return thread.getMethod("getSystemContext").invoke(main);
        } catch (Throwable t) {
            System.out.println("CONTEXT FAIL " + t);
            return null;
        }
    }

    /** 1 = спрашивать. Пока стоит 0 (UNKNOWN), страницы «Платные SMS» пакет не показывает. */
    private static void premium(String pkg) {
        try {
            Class<?> sms = Class.forName("android.telephony.SmsManager");
            Object manager = sms.getMethod("getDefault").invoke(null);
            sms.getMethod("setPremiumSmsConsent", String.class, int.class).invoke(manager, pkg, Integer.valueOf(1));
            System.out.println("PREMIUM " + pkg + " ask");
        } catch (Throwable t) {
            System.out.println("PREMIUM FAIL " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    /** Список NFC пуст, пока пакету ни разу не уходила метка. Запись от системы кладёт его туда сразу. */
    private static void nfc(Object ctx, String pkg) {
        if (ctx == null) {
            System.out.println("NFC FAIL нет контекста");
            return;
        }
        try {
            Class<?> adapter = Class.forName("android.nfc.NfcAdapter");
            Object nfc = adapter.getMethod("getDefaultAdapter", Class.forName("android.content.Context"))
                    .invoke(null, ctx);
            if (nfc == null) {
                System.out.println("NFC none");
                return;
            }
            Object result = adapter.getMethod("setTagIntentAppPreferenceForUser", int.class, String.class, boolean.class)
                    .invoke(nfc, Integer.valueOf(0), pkg, Boolean.TRUE);
            System.out.println("NFC " + pkg + " " + result);
        } catch (Throwable t) {
            System.out.println("NFC FAIL " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }
}
