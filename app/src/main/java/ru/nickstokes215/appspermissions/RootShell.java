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
        // Сначала быстрый зонд: если su отвечает на -c echo, дальше пишем скрипт в файл.
        String probe = "echo ROOT_OK\n";
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i], "-c", "echo ROOT_OK").redirectErrorStream(true).start();
                boolean finished = process.waitFor(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (finished && process.exitValue() == 0) {
                    // Хороший su найден. Пишем скрипт во временный файл и запускаем его.
                    String path = "/data/local/tmp/apps_permissions_grant.sh";
                    // Скрипт уходит в файл как base64. Одинарные кавычки внутри
                    // (sed и oplus_put) иначе рвут su -c и for остаётся без done.
                    String b64 = android.util.Base64.encodeToString(
                            script.getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
                    String write = "printf %s '" + b64 + "' | base64 -d > " + path
                            + " && chmod 700 " + path
                            + " && sh " + path
                            + "; rc=$?; rm -f " + path + "; exit $rc";
                    Process run = new ProcessBuilder(bins[i], "-c", write).redirectErrorStream(true).start();
                    StringBuilder buf = new StringBuilder();
                    Thread reader = new Thread(() -> {
                        try {
                            byte[] raw = new byte[4096];
                            java.io.InputStream in = run.getInputStream();
                            int n;
                            while ((n = in.read(raw)) >= 0) {
                                buf.append(new String(raw, 0, n, StandardCharsets.UTF_8));
                            }
                        } catch (Throwable ignored) {
                        }
                    });
                    reader.start();
                    boolean done = run.waitFor(Math.max(5, timeoutSec), java.util.concurrent.TimeUnit.SECONDS);
                    reader.join(2000);
                    if (done && run.exitValue() == 0) {
                        return buf.toString();
                    }
                    if (!done) {
                        run.destroyForcibly();
                    }
                }
                process.destroyForcibly();
            } catch (Throwable ignored) {
            }
        }
        // Если зонд не сработал, старый путь.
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
