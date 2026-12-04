package com.rsos.sshmanager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class RootShell {

    private static volatile Boolean supportsMountMaster = null;

    public static boolean checkRoot() {
        ShellResult res = executeCommand("id");
        return res.isSuccess() && (res.stdout.contains("uid=0") || res.stdout.contains("root"));
    }

    public static ShellResult executeCommand(String command) {
        return executeCommand(command, null);
    }

    public static ShellResult executeCommand(String command, LogListener listener) {
        if (command != null && !command.startsWith("mkdir -p /storage/emulated/0/Download")) {
            FileLogger.log("[EXEC] " + command);
        }

        if (supportsMountMaster != Boolean.FALSE) {
            // Run in global mount namespace so Android app-data isolation does not hide /data/data/com.termux.
            ShellResult res = runSu(new String[]{"su", "--mount-master", "-c", command}, listener);
            if (res.isSuccess() || !isMountMasterFlagUnsupported(res)) {
                if (res.isSuccess()) {
                    supportsMountMaster = Boolean.TRUE;
                }
                return res;
            }
            supportsMountMaster = Boolean.FALSE;
        }

        return runSu(new String[]{"su", "-c", command}, listener);
    }

    private static boolean isMountMasterFlagUnsupported(ShellResult res) {
        String err = res.stderr.toLowerCase(java.util.Locale.US);
        return err.contains("mount-master") || err.contains("unknown option")
                || err.contains("unrecognized option") || err.contains("invalid option")
                || err.contains("usage: su");
    }

    private static ShellResult runSu(String[] cmd, LogListener listener) {
        StringBuilder stdout = new StringBuilder();
        StringBuilder stderr = new StringBuilder();
        int exitCode = -1;

        try {
            Process process = Runtime.getRuntime().exec(cmd);

            ExecutorService streamPool = Executors.newFixedThreadPool(2);

            Future<?> stdoutFuture = streamPool.submit(() -> {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        synchronized (stdout) {
                            stdout.append(line).append("\n");
                        }
                        if (listener != null) {
                            listener.onLog(line);
                        }
                        FileLogger.log("[STDOUT] " + line);
                    }
                } catch (Exception ignored) {
                }
            });

            Future<?> stderrFuture = streamPool.submit(() -> {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        synchronized (stderr) {
                            stderr.append(line).append("\n");
                        }
                        if (listener != null) {
                            listener.onLog("[ERR] " + line);
                        }
                        FileLogger.log("[STDERR] " + line);
                    }
                } catch (Exception ignored) {
                }
            });

            exitCode = process.waitFor();
            stdoutFuture.get();
            stderrFuture.get();
            streamPool.shutdown();

        } catch (Exception e) {
            String err = "[EXCEPTION] " + e.getMessage();
            if (listener != null) {
                listener.onLog(err);
            }
            FileLogger.log(err);
            stderr.append(e.getMessage());
        }

        return new ShellResult(exitCode, stdout.toString().trim(), stderr.toString().trim());
    }

    public static ShellResult executeInTermux(int termuxUid, String command, LogListener listener) {
        String marker = "__SSHMANAGER_TERMUX_CMD_" + System.nanoTime() + "__";
        String uidArg = String.valueOf(termuxUid);

        StringBuilder finalScript = new StringBuilder();
        finalScript.append("if [ -d /data/data/com.termux/files/usr ]; then\n")
                   .append("  PREFIX=/data/data/com.termux/files/usr\n")
                   .append("  HOME=/data/data/com.termux/files/home\n")
                   .append("elif [ -d /data/user/0/com.termux/files/usr ]; then\n")
                   .append("  PREFIX=/data/user/0/com.termux/files/usr\n")
                   .append("  HOME=/data/user/0/com.termux/files/home\n")
                   .append("else\n")
                   .append("  PREFIX=/data/data/com.termux/files/usr\n")
                   .append("  HOME=/data/data/com.termux/files/home\n")
                   .append("fi\n")
                   .append("TMPDIR=\"$PREFIX/tmp\"\n")
                   .append("mkdir -p \"$TMPDIR\" \"$HOME\" \"$PREFIX/etc/ssh\" \"$PREFIX/var/run\"\n");

        if (termuxUid > 0) {
            finalScript.append("chown ").append(uidArg).append(":").append(uidArg)
                       .append(" \"$TMPDIR\" \"$HOME\" \"$PREFIX/etc/ssh\" \"$PREFIX/var/run\" 2>/dev/null || true\n");
        }

        finalScript.append("SCRIPT_FILE=\"$TMPDIR/.sshmanager_cmd_$$.sh\"\n")
                   .append("{\n")
                   .append("  printf 'export PREFIX=%s\\nexport HOME=%s\\n' \"$PREFIX\" \"$HOME\"\n")
                   .append("  cat <<'").append(marker).append("'\n")
                   .append("export PATH=\"$PREFIX/bin:$PREFIX/bin/applets:/system/bin:/system/xbin:$PATH\"\n")
                   .append("export LD_LIBRARY_PATH=\"$PREFIX/lib:${LD_LIBRARY_PATH:-}\"\n")
                   .append("if [ -r \"$PREFIX/lib/libtermux-exec.so\" ]; then\n")
                   .append("  export LD_PRELOAD=\"$PREFIX/lib/libtermux-exec.so\"\n")
                   .append("fi\n")
                   .append("if [ -r \"$PREFIX/etc/tls/cert.pem\" ]; then\n")
                   .append("  export SSL_CERT_FILE=\"$PREFIX/etc/tls/cert.pem\"\n")
                   .append("fi\n")
                   .append("export TMPDIR=\"$PREFIX/tmp\"\n")
                   .append("export TERM=xterm-256color\n")
                   .append("export DEBIAN_FRONTEND=noninteractive\n")
                   .append("cd \"$HOME\" 2>/dev/null || true\n")
                   .append(command).append("\n")
                   .append(marker).append("\n")
                   .append("} > \"$SCRIPT_FILE\"\n")
                   .append("chmod 700 \"$SCRIPT_FILE\" 2>/dev/null || true\n");

        if (termuxUid > 0) {
            finalScript.append("chown ").append(uidArg).append(":").append(uidArg)
                       .append(" \"$SCRIPT_FILE\" 2>/dev/null || true\n");
        }

        finalScript.append("SHELL_BIN=/system/bin/sh\n")
                   .append("if [ -x \"$PREFIX/bin/sh\" ]; then SHELL_BIN=\"$PREFIX/bin/sh\"; fi\n");

        if (termuxUid > 0) {
            // Drop privileges to Termux UID with inet supplementary group (3003) so apt/sshd have network access.
            finalScript.append("if su -g ").append(uidArg).append(" -G 3003 ").append(uidArg).append(" -c true 2>/dev/null; then\n")
                       .append("  su -g ").append(uidArg).append(" -G 3003 ").append(uidArg).append(" -c \"$SHELL_BIN $SCRIPT_FILE\"\n")
                       .append("elif su ").append(uidArg).append(" -c true 2>/dev/null; then\n")
                       .append("  su ").append(uidArg).append(" -c \"$SHELL_BIN $SCRIPT_FILE\"\n")
                       .append("else\n")
                       .append("  \"$SHELL_BIN\" \"$SCRIPT_FILE\"\n")
                       .append("fi\n");
        } else {
            finalScript.append("\"$SHELL_BIN\" \"$SCRIPT_FILE\"\n");
        }

        finalScript.append("RC=$?\n")
                   .append("rm -f \"$SCRIPT_FILE\" 2>/dev/null || true\n")
                   .append("exit $RC");

        return executeCommand(finalScript.toString(), listener);
    }
}
