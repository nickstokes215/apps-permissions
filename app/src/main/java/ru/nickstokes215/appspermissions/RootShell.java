package ru.nickstokes215.appspermissions;

import java.nio.charset.StandardCharsets;

/** Один процесс su и один скрипт в stdin. Вывод возвращается целиком. */
public final class RootShell {

    /** Строка скрипта, которая начинается с STAGE. Плитка по ней показывает короткий тост. */
    public interface Line {
        void onLine(String line);
    }

    private RootShell() {
    }

    public static String exec(String script, int timeoutSec) {
        return exec(script, timeoutSec, null);
    }

    public static String exec(String script, int timeoutSec, Line line) {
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
                    Thread reader = new Thread(() -> pump(run.getInputStream(), buf, line));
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
                Thread reader = new Thread(() -> pump(process.getInputStream(), buf, line));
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
                    why.append(bins[i]).append(Tr.t(": таймаут")).append('\n');
                    continue;
                }
                if (process.exitValue() == 0) {
                    return buf.toString();
                }
                why.append(bins[i]).append(" ").append(Tr.t("код")).append(" ").append(process.exitValue()).append('\n').append(buf);
            } catch (Throwable t) {
                why.append(bins[i]).append(Tr.t(": нет")).append('\n');
            }
        }
        return why.length() == 0 ? Tr.t("root не ответил") : why.toString();
    }

    /** Читает вывод и сразу отдаёт строки STAGE, не дожидаясь конца скрипта. */
    private static void pump(java.io.InputStream in, StringBuilder buf, Line line) {
        try {
            byte[] raw = new byte[4096];
            StringBuilder hold = new StringBuilder();
            int n;
            while ((n = in.read(raw)) >= 0) {
                String chunk = new String(raw, 0, n, StandardCharsets.UTF_8);
                buf.append(chunk);
                if (line == null) {
                    continue;
                }
                hold.append(chunk);
                int cut;
                while ((cut = indexNl(hold)) >= 0) {
                    String row = hold.substring(0, cut);
                    hold.delete(0, cut + 1);
                    if (row.endsWith("\r")) {
                        row = row.substring(0, row.length() - 1);
                    }
                    if (row.startsWith("STAGE")) {
                        try {
                            line.onLine(row);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static int indexNl(StringBuilder hold) {
        for (int i = 0; i < hold.length(); i++) {
            if (hold.charAt(i) == '\n') {
                return i;
            }
        }
        return -1;
    }
}
