package ru.nickstokes215.testpermissions;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Сначала смотрит на устройство без su, затем один раз запускает su и отдаёт ему скрипт в stdin.
 */
public final class RootDiag {

    private static final String[] SU_PATHS = {
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/debug_ramdisk/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su"
    };

    private static final String[][] MANAGERS = {
            {"com.topjohnwu.magisk", "Magisk"},
            {"io.github.huskydg.magisk", "Kitsune"},
            {"me.weishu.kernelsu", "KernelSU"},
            {"com.rifsxd.ksunext", "KernelSU-Next"},
            {"me.bmax.apatch", "APatch"},
            {"com.sukisu.ultra", "SukiSU"},
            {"eu.chainfire.supersu", "SuperSU"}
    };

    public static final int GREEN = 0xFF7DCEA0;
    public static final int RED = 0xFFE74C3C;
    public static final int AMBER = 0xFFF6C445;
    public static final int GRAY = 0xFF8A8A8A;

    public static final class Report {
        public final String headline;
        public final String body;
        public final int color;

        Report(String headline, String body, int color) {
            this.headline = headline;
            this.body = body;
            this.color = color;
        }

        public String full() {
            return headline + "\n\n" + body;
        }
    }

    private RootDiag() {
    }

    public static Report check(Context context) {
        Tr.attach(context);
        StringBuilder passiveSu = new StringBuilder();
        String launch = null;
        for (int i = 0; i < SU_PATHS.length; i++) {
            java.io.File file = new java.io.File(SU_PATHS[i]);
            boolean exists = file.exists();
            boolean exec = exists && file.canExecute();
            if (exists || exec) {
                if (passiveSu.length() > 0) {
                    passiveSu.append('\n');
                }
                passiveSu.append(SU_PATHS[i]).append(exec ? Tr.t(" — исполняемый") : Tr.t(" — виден, запуск не обещан"));
                if (launch == null && exec) {
                    launch = SU_PATHS[i];
                } else if (launch == null && exists) {
                    launch = SU_PATHS[i];
                }
            }
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            String[] dirs = pathEnv.split(":");
            for (int i = 0; i < dirs.length; i++) {
                if (dirs[i].length() == 0) {
                    continue;
                }
                java.io.File file = new java.io.File(dirs[i], "su");
                if (!file.exists()) {
                    continue;
                }
                if (passiveSu.length() > 0) {
                    passiveSu.append('\n');
                }
                passiveSu.append(file.getAbsolutePath()).append(file.canExecute() ? Tr.t(" — в PATH, исполняемый") : Tr.t(" — в PATH"));
                if (launch == null) {
                    launch = file.getAbsolutePath();
                }
            }
        }
        if (passiveSu.length() == 0) {
            passiveSu.append(Tr.t("бинарник su из приложения не виден"));
        }

        StringBuilder managers = new StringBuilder();
        int seen = 0;
        PackageManager pm = context.getPackageManager();
        for (int i = 0; i < MANAGERS.length; i++) {
            try {
                PackageInfo info = pm.getPackageInfo(MANAGERS[i][0], 0);
                if (managers.length() > 0) {
                    managers.append('\n');
                }
                managers.append(MANAGERS[i][1]).append(" — ").append(MANAGERS[i][0]);
                if (info.versionName != null) {
                    managers.append(" ").append(info.versionName);
                }
                seen++;
            } catch (Throwable ignored) {
            }
        }
        if (seen == 0) {
            managers.append(Tr.t("Не обнаружены (или скрыты)"));
        }

        String props = readProps();
        String verified = prop(props, "ro.boot.verifiedbootstate");
        String vbmeta = prop(props, "ro.boot.vbmeta.device_state");
        String debug = prop(props, "ro.debuggable");

        String bin = launch == null ? "su" : launch;
        SuRun run = execSu(bin);
        LinkedHashMap<String, String> map = new LinkedHashMap<String, String>();
        ArrayList<String> mods = new ArrayList<String>();
        parse(run.out, map, mods);

        boolean uid0 = map.get("ID_RAW") != null && map.get("ID_RAW").contains("uid=0");
        String headline;
        int color;
        if (uid0) {
            headline = Tr.t("Root активен • ") + providerLine(map) + " • " + run.ms + Tr.t(" мс");
            color = GREEN;
        } else if (run.missing) {
            headline = Tr.t("Root не найден • бинарник su отсутствует");
            color = GRAY;
        } else if (run.timeout) {
            headline = Tr.t("Root не получен • таймаут 12 с, менеджер не ответил");
            color = AMBER;
        } else if (run.code != 0) {
            headline = Tr.t("Root не получен • отказано менеджером (код ") + run.code + ")";
            color = RED;
        } else {
            headline = Tr.t("Root не получен • сессия не дала uid 0 (код ") + run.code + ", " + run.ms + Tr.t(" мс)");
            color = RED;
        }

        String body = buildBody(map, mods, passiveSu.toString(), managers.toString(), verified, vbmeta, debug, run);
        return new Report(headline, body, color);
    }

    private static String providerLine(LinkedHashMap<String, String> map) {
        String ver = text(map, "SU_VER_STR");
        String ksud = text(map, "KSUD_VER");
        String blob = (ver + " " + ksud).toLowerCase(Locale.ROOT);
        boolean magisk = text(map, "MAGISK_VER").length() > 0 || "1".equals(text(map, "MAGISK_DIR"))
                || blob.contains("magisk") || blob.contains("kitsune");
        boolean ksu = blob.contains("kernelsu") || blob.contains("sukisu") || ksud.length() > 0
                || text(map, "KSU_MODULE").length() > 0
                || ("1".equals(text(map, "KSU_DIR")) && !magisk);
        String parent = text(map, "PARENT_COMM");
        boolean apatch = text(map, "APD_VER").length() > 0 || "1".equals(text(map, "AP_DIR")) || text(map, "KPATCH").length() > 0;
        if (ksu) {
            String name = "KernelSU";
            if (blob.contains("sukisu")) {
                name = "SukiSU";
            } else if (blob.contains("next")) {
                name = "KernelSU-Next";
            } else if (blob.contains("rksu")) {
                name = "RKSU";
            }
            String mode = text(map, "KSU_MODULE").length() > 0 || blob.contains("lkm") ? "LKM" : "GKI";
            return name + " (" + mode + ")";
        }
        if (apatch) {
            String version = text(map, "APD_VER");
            return "APatch" + (version.length() == 0 ? "" : " " + version) + " (KernelPatch)";
        }
        if (magisk) {
            String version = text(map, "MAGISK_VER");
            String name = "Magisk";
            String low = version.toLowerCase(Locale.ROOT);
            if (low.contains("kitsune") || blob.contains("kitsune")) {
                name = "Kitsune";
            } else if (low.contains("alpha")) {
                name = "Magisk Alpha";
            }
            String who = parent.length() == 0 ? "magiskd" : parent;
            return name + (version.length() == 0 ? "" : " " + version) + " (" + who + ")";
        }
        if (blob.contains("supersu") || "daemonsu".equals(parent)) {
            return "SuperSU" + (ver.length() == 0 ? "" : " " + ver);
        }
        return Tr.t("другое") + (ver.length() == 0 ? "" : " " + ver);
    }

    private static String buildBody(LinkedHashMap<String, String> map, ArrayList<String> mods,
            String passiveSu, String managers, String verified, String vbmeta, String debug, SuRun run) {
        String id = text(map, "ID_RAW");
        String method = methodText(map);
        String ns = namespace(text(map, "MNT_SELF"), text(map, "MNT_INIT"));
        StringBuilder out = new StringBuilder();
        out.append("1. Провайдер и способ\n");
        out.append("кто: ").append(providerLine(map)).append('\n');
        out.append("способ: ").append(method).append('\n');
        out.append("su -v: ").append(empty(text(map, "SU_VER_STR"))).append('\n');
        out.append("su -V: ").append(empty(text(map, "SU_VER_CODE"))).append('\n');
        out.append("путь: ").append(empty(text(map, "SU_PATH"))).append('\n');
        out.append("which: ").append(empty(text(map, "SU_WHICH"))).append('\n');
        out.append("демон: ").append(empty(text(map, "PARENT_COMM")));
        if (text(map, "PARENT_CMD").length() > 0) {
            out.append(" — ").append(text(map, "PARENT_CMD"));
        }
        out.append("\n\n2. Параметры сессии\n");
        out.append("uid: ").append(empty(token(id, "uid="))).append('\n');
        out.append("gid: ").append(empty(token(id, "gid="))).append('\n');
        out.append("контекст: ").append(empty(token(id, "context="))).append('\n');
        out.append("id: ").append(empty(id)).append('\n');
        out.append("SELinux: ").append(empty(text(map, "SELINUX"))).append('\n');
        out.append("CapEff: ").append(empty(text(map, "CAP_EFF"))).append('\n');
        out.append("пространство имён: ").append(ns).append('\n');
        out.append("/data/adb: ").append("1".equals(text(map, "ADB_OK")) ? "доступен" : "нет доступа").append("\n\n");
        out.append("3. Ядро и экосистема\n");
        out.append("ядро: ").append(empty(text(map, "KERNEL"))).append('\n');
        out.append("Verified Boot: ").append(empty(verified)).append(" / vbmeta ").append(empty(vbmeta)).append('\n');
        out.append("ro.debuggable: ").append(empty(debug)).append('\n');
        out.append("Zygisk: ").append(zygisk(map)).append('\n');
        out.append("SuSFS: ").append(susfs(map)).append('\n');
        out.append("активные модули: ").append(empty(text(map, "MOD_COUNT"))).append('\n');
        if (mods.isEmpty()) {
            out.append("список: нет\n");
        } else {
            for (int i = 0; i < mods.size(); i++) {
                String[] parts = mods.get(i).split("\\|", 3);
                String name = parts.length > 1 && parts[1].length() > 0 ? parts[1] : parts[0];
                String version = parts.length > 2 ? parts[2] : "";
                out.append("• ").append(name);
                if (version.length() > 0) {
                    out.append(" ").append(version);
                }
                out.append('\n');
            }
        }
        out.append("\n4. Видимость без root\n");
        out.append(passiveSu).append('\n');
        out.append("менеджеры:\n").append(managers).append('\n');
        if (run.missing) {
            out.append("\nsu не запустился: ").append(empty(run.error)).append('\n');
        } else {
            out.append("\nзапуск: ").append(run.bin).append(", код ").append(run.code);
            if (run.timeout) {
                out.append(", оборвано по таймауту");
            }
            out.append(", ").append(run.ms).append(" мс\n");
        }
        if (run.err != null && run.err.trim().length() > 0) {
            out.append("stderr:\n").append(run.err.trim()).append('\n');
        }
        return out.toString().trim();
    }

    private static String methodText(LinkedHashMap<String, String> map) {
        String ver = (text(map, "SU_VER_STR") + " " + text(map, "KSUD_VER")).toLowerCase(Locale.ROOT);
        boolean magisk = text(map, "MAGISK_VER").length() > 0 || "1".equals(text(map, "MAGISK_DIR"));
        boolean ksu = ver.contains("kernelsu") || ver.contains("sukisu")
                || text(map, "KSUD_VER").length() > 0 || text(map, "KSU_MODULE").length() > 0
                || ("1".equals(text(map, "KSU_DIR")) && !magisk);
        if (ksu) {
            if (text(map, "KSU_MODULE").length() > 0 || ver.contains("lkm")) {
                return Tr.t("LKM (загружаемый модуль ядра)");
            }
            return Tr.t("GKI (встроен в ядро)");
        }
        if (text(map, "APD_VER").length() > 0 || "1".equals(text(map, "AP_DIR")) || text(map, "KPATCH").length() > 0) {
            return Tr.t("KernelPatch (патч ядра)");
        }
        if (text(map, "MAGISK_VER").length() > 0 || "1".equals(text(map, "MAGISK_DIR"))) {
            return Tr.t("MagiskSU (патч boot/init_boot + magiskd)");
        }
        String raw = text(map, "SU_VER_STR");
        String path = text(map, "SU_PATH");
        if (raw.length() == 0 && path.length() == 0) {
            return Tr.t("не определён");
        }
        return Tr.t("другое, сырая строка «") + empty(raw) + Tr.t("», путь ") + empty(path);
    }

    private static String zygisk(LinkedHashMap<String, String> map) {
        ArrayList<String> bits = new ArrayList<String>();
        if (text(map, "ZYGISK_PID").length() > 0) {
            bits.add("процесс zygiskd " + text(map, "ZYGISK_PID"));
        }
        if (text(map, "ZYGISK_MODS").length() > 0) {
            bits.add("модули " + text(map, "ZYGISK_MODS"));
        }
        if ("1".equals(text(map, "ZYGISK_DB"))) {
            bits.add("встроенный Magisk Zygisk");
        }
        if (bits.isEmpty()) {
            return Tr.t("не найден");
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < bits.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append(bits.get(i));
        }
        return out.toString();
    }

    private static String susfs(LinkedHashMap<String, String> map) {
        if (text(map, "SUSFS_VER").length() > 0) {
            return text(map, "SUSFS_VER");
        }
        if (text(map, "SUSFS_BIN").length() > 0) {
            return Tr.t("бинарник есть, версия не прочиталась");
        }
        if ("1".equals(text(map, "SUSFS_UNAME")) || "1".equals(text(map, "SUSFS_MOD"))) {
            return Tr.t("упоминание в ядре или списке модулей, версии нет");
        }
        return Tr.t("не найден");
    }

    private static String namespace(String self, String init) {
        if (self.length() == 0 || init.length() == 0) {
            return Tr.t("не прочитано");
        }
        if (self.equals(init)) {
            return Tr.t("Глобальное (как у init)");
        }
        return Tr.t("Изолированное");
    }

    private static SuRun execSu(String bin) {
        SuRun run = new SuRun();
        run.bin = bin;
        long started = android.os.SystemClock.elapsedRealtime();
        Process process = null;
        try {
            process = new ProcessBuilder(bin).redirectErrorStream(false).start();
            final StringBuilder out = new StringBuilder();
            final StringBuilder err = new StringBuilder();
            final Process current = process;
            Thread outThread = pump(current.getInputStream(), out);
            Thread errThread = pump(current.getErrorStream(), err);
            java.io.OutputStream raw = process.getOutputStream();
            raw.write(script().getBytes(StandardCharsets.UTF_8));
            raw.flush();
            raw.close();
            boolean done = process.waitFor(12, TimeUnit.SECONDS);
            outThread.join(800);
            errThread.join(800);
            run.ms = android.os.SystemClock.elapsedRealtime() - started;
            run.out = out.toString();
            run.err = err.toString();
            if (!done) {
                process.destroyForcibly();
                run.timeout = true;
                run.code = -1;
                return run;
            }
            run.code = process.exitValue();
            return run;
        } catch (Throwable t) {
            run.ms = android.os.SystemClock.elapsedRealtime() - started;
            run.missing = true;
            run.code = -1;
            run.error = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
            if (process != null) {
                process.destroyForcibly();
            }
            return run;
        }
    }

    private static Thread pump(InputStream in, StringBuilder buf) {
        Thread thread = new Thread(() -> {
            try {
                byte[] raw = new byte[2048];
                int n;
                while ((n = in.read(raw)) >= 0 && buf.length() < 48000) {
                    buf.append(new String(raw, 0, n, StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        });
        thread.start();
        return thread;
    }

    private static void parse(String raw, LinkedHashMap<String, String> map, ArrayList<String> mods) {
        if (raw == null) {
            return;
        }
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            int cut = line.indexOf('=');
            if (cut <= 0) {
                continue;
            }
            String key = line.substring(0, cut).trim();
            String value = line.substring(cut + 1).trim();
            if ("MOD".equals(key)) {
                mods.add(value);
            } else if (key.startsWith("MARK") || key.length() > 32) {
                continue;
            } else {
                map.put(key, value);
            }
        }
    }

    private static String readProps() {
        try {
            Process process = new ProcessBuilder("getprop").redirectErrorStream(true).start();
            StringBuilder buf = new StringBuilder();
            Thread reader = pump(process.getInputStream(), buf);
            process.waitFor(2, TimeUnit.SECONDS);
            reader.join(400);
            return buf.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String prop(String dump, String key) {
        String mark = "[" + key + "]: [";
        int at = dump.indexOf(mark);
        if (at < 0) {
            return "";
        }
        int start = at + mark.length();
        int end = dump.indexOf(']', start);
        if (end < 0) {
            return "";
        }
        return dump.substring(start, end).trim();
    }

    private static String token(String raw, String key) {
        int at = raw.indexOf(key);
        if (at < 0) {
            return "";
        }
        int start = at + key.length();
        int end = raw.indexOf(' ', start);
        if (end < 0) {
            end = raw.length();
        }
        return raw.substring(start, end);
    }

    private static String text(LinkedHashMap<String, String> map, String key) {
        String value = map.get(key);
        return value == null ? "" : value;
    }

    private static String empty(String value) {
        return value == null || value.length() == 0 ? "—" : value;
    }

    private static String script() {
        return "set +e\n"
                + "echo MARK=BEGIN\n"
                + "p=$(command -v su </dev/null 2>/dev/null)\n"
                + "echo SU_WHICH=$p\n"
                + "if [ -n \"$p\" ]; then echo SU_PATH=$(readlink -f \"$p\" </dev/null 2>/dev/null); else echo SU_PATH=; fi\n"
                + "echo SU_VER_STR=$(su -v </dev/null 2>/dev/null | tr '\\n' ' ')\n"
                + "echo SU_VER_CODE=$(su -V </dev/null 2>/dev/null | tr -cd '0-9' | head -c 12)\n"
                + "pp=$PPID\n"
                + "comm=$(cat /proc/$pp/comm 2>/dev/null | tr -d '\\n')\n"
                + "if [ \"$comm\" = \"sh\" ] || [ \"$comm\" = \"bash\" ]; then\n"
                + "  up=$(awk '/^PPid:/{print $2}' /proc/$pp/status 2>/dev/null)\n"
                + "  if [ -n \"$up\" ]; then pp=$up; comm=$(cat /proc/$pp/comm 2>/dev/null | tr -d '\\n'); fi\n"
                + "fi\n"
                + "if [ \"$comm\" = \"su\" ] || [ \"$comm\" = \"daemonsu\" ]; then\n"
                + "  up=$(awk '/^PPid:/{print $2}' /proc/$pp/status 2>/dev/null)\n"
                + "  if [ -n \"$up\" ]; then pp=$up; comm=$(cat /proc/$pp/comm 2>/dev/null | tr -d '\\n'); fi\n"
                + "fi\n"
                + "echo PARENT_PID=$pp\n"
                + "echo PARENT_COMM=$comm\n"
                + "echo PARENT_CMD=$(tr '\\0' ' ' < /proc/$pp/cmdline 2>/dev/null)\n"
                + "if [ -x /data/adb/ksud ]; then echo KSUD_VER=$(/data/adb/ksud -V </dev/null 2>/dev/null | tr '\\n' ' '); else echo KSUD_VER=; fi\n"
                + "if [ -d /data/adb/ksu ]; then echo KSU_DIR=1; else echo KSU_DIR=0; fi\n"
                + "echo KSU_MODULE=$(grep -i -E 'kernelsu|sukisu' /proc/modules 2>/dev/null | head -n 1 | tr ' ' '_')\n"
                + "if [ -x /data/adb/apd ]; then echo APD_VER=$(/data/adb/apd -V </dev/null 2>/dev/null | tr '\\n' ' '); else echo APD_VER=; fi\n"
                + "if [ -d /data/adb/ap ]; then echo AP_DIR=1; else echo AP_DIR=0; fi\n"
                + "echo KPATCH=$(command -v kpatch </dev/null 2>/dev/null)\n"
                + "echo MAGISK_VER=$(magisk -v </dev/null 2>/dev/null | tr '\\n' ' ')\n"
                + "echo MAGISK_CODE=$(magisk -V </dev/null 2>/dev/null | tr -cd '0-9' | head -c 12)\n"
                + "if [ -d /data/adb/magisk ]; then echo MAGISK_DIR=1; else echo MAGISK_DIR=0; fi\n"
                + "echo ID_RAW=$(id </dev/null 2>/dev/null | tr '\\n' ' ')\n"
                + "echo SELINUX=$(getenforce </dev/null 2>/dev/null | tr -d '\\n')\n"
                + "echo CAP_EFF=$(awk '/^CapEff:/{print $2}' /proc/self/status 2>/dev/null)\n"
                + "echo MNT_SELF=$(readlink /proc/self/ns/mnt 2>/dev/null)\n"
                + "echo MNT_INIT=$(readlink /proc/1/ns/mnt 2>/dev/null)\n"
                + "if ls /data/adb >/dev/null 2>&1; then echo ADB_OK=1; else echo ADB_OK=0; fi\n"
                + "echo KERNEL=$(uname -r </dev/null 2>/dev/null | tr -d '\\n')\n"
                + "echo ZYGISK_PID=$(pidof zygiskd </dev/null 2>/dev/null | tr '\\n' ' ')\n"
                + "zlist=\n"
                + "for z in zygisksu rezygisk zygisk neozygisk zn_zygisk; do\n"
                + "  if [ -d \"/data/adb/modules/$z\" ]; then zlist=\"$zlist $z\"; fi\n"
                + "done\n"
                + "echo ZYGISK_MODS=$zlist\n"
                + "echo ZYGISK_DB=$(magisk --sqlite \"SELECT value FROM settings WHERE key='zygisk'\" </dev/null 2>/dev/null | tr -cd '0-9' | head -c 2)\n"
                + "sfs=$(command -v ksu_susfs </dev/null 2>/dev/null)\n"
                + "if [ -z \"$sfs\" ] && [ -x /data/adb/ksu/bin/ksu_susfs ]; then sfs=/data/adb/ksu/bin/ksu_susfs; fi\n"
                + "echo SUSFS_BIN=$sfs\n"
                + "if [ -n \"$sfs\" ]; then echo SUSFS_VER=$($sfs show version </dev/null 2>/dev/null | tr '\\n' ' '); else echo SUSFS_VER=; fi\n"
                + "if uname -a </dev/null 2>/dev/null | grep -qi susfs; then echo SUSFS_UNAME=1; else echo SUSFS_UNAME=0; fi\n"
                + "if grep -qi susfs /proc/modules 2>/dev/null; then echo SUSFS_MOD=1; else echo SUSFS_MOD=0; fi\n"
                + "count=0\n"
                + "for d in /data/adb/modules/*; do\n"
                + "  [ -d \"$d\" ] || continue\n"
                + "  [ -e \"$d/disable\" ] && continue\n"
                + "  [ -e \"$d/remove\" ] && continue\n"
                + "  name=$(sed -n 's/^name=//p' \"$d/module.prop\" 2>/dev/null | head -n 1 | tr '\\n' ' ')\n"
                + "  ver=$(sed -n 's/^version=//p' \"$d/module.prop\" 2>/dev/null | head -n 1 | tr '\\n' ' ')\n"
                + "  id=$(basename \"$d\" 2>/dev/null | tr '\\n' ' ')\n"
                + "  echo \"MOD=$id|$name|$ver\"\n"
                + "  count=$((count + 1))\n"
                + "done\n"
                + "echo MOD_COUNT=$count\n"
                + "echo MARK=END\n"
                + "exit 0\n";
    }

    private static final class SuRun {
        String bin = "";
        String out = "";
        String err = "";
        String error = "";
        int code = -1;
        long ms;
        boolean timeout;
        boolean missing;
    }
}
