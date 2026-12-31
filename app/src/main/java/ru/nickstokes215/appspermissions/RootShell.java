package ru.nickstokes215.appspermissions;

import java.nio.charset.StandardCharsets;

/** Один процесс su и один скрипт в stdin. Вывод возвращается целиком. */
public final class RootShell {

    private RootShell() {
    }

    public static String exec(String script, int timeoutSec) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        StringBuilder why = new StringBuilder();
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                StringBuilder buf = new StringBuilder();
                Thread reader = new Thread(() -> {
                    try {
                        byte[] raw = new byte[2048];
                        java.io.InputStream in = process.getInputStream();
                        int n;
                        while ((n = in.read(raw)) >= 0) {
                            buf.append(new String(raw, 0, n, StandardCharsets.UTF_8));
                        }
                    } catch (Throwable ignored) {
                    }
                });
                reader.start();
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(StandardCharsets.UTF_8));
                raw.write('\n');
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(Math.max(5, timeoutSec), java.util.concurrent.TimeUnit.SECONDS);
                reader.join(1500);
                if (!finished) {
                    process.destroyForcibly();
                    why.append(bins[i]).append(Tr.t(": таймаут\n"));
                    continue;
                }
                if (process.exitValue() == 0) {
                    return buf.toString();
                }
                why.append(bins[i]).append(Tr.t(" код ")).append(process.exitValue()).append('\n').append(buf);
            } catch (Throwable t) {
                why.append(bins[i]).append(Tr.t(": нет\n"));
            }
        }
        return why.length() == 0 ? Tr.t("root не ответил") : why.toString();
    }
}
