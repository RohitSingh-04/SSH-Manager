package com.rsos.sshmanager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class RootShell {

    public static boolean checkRoot() {
        ShellResult res = executeCommand("id");
        return res.isSuccess() && (res.stdout.contains("uid=0") || res.stdout.contains("root"));
    }

    public static ShellResult executeCommand(String command) {
        return executeCommand(command, null);
    }

    public static ShellResult executeCommand(String command, LogListener listener) {
        StringBuilder stdout = new StringBuilder();
        StringBuilder stderr = new StringBuilder();
        int exitCode = -1;

        if (command != null && !command.startsWith("mkdir -p /storage/emulated/0/Download")) {
            FileLogger.log("[EXEC] " + command);
        }

        try {
            Process process = Runtime.getRuntime().exec(new String[]{"su", "-c", command});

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
        String envExports =
                "if [ -d /data/data/com.termux/files/usr ]; then\n" +
                "  export PREFIX=/data/data/com.termux/files/usr\n" +
                "  export HOME=/data/data/com.termux/files/home\n" +
                "elif [ -d /data/user/0/com.termux/files/usr ]; then\n" +
                "  export PREFIX=/data/user/0/com.termux/files/usr\n" +
                "  export HOME=/data/user/0/com.termux/files/home\n" +
                "else\n" +
                "  export PREFIX=/data/data/com.termux/files/usr\n" +
                "  export HOME=/data/data/com.termux/files/home\n" +
                "fi\n" +
                "export PATH=$PREFIX/bin:$PREFIX/bin/applets:/system/bin:/system/xbin:$PATH\n" +
                "export LD_LIBRARY_PATH=$PREFIX/lib:$LD_LIBRARY_PATH\n" +
                "export TMPDIR=$PREFIX/tmp\n" +
                "mkdir -p $TMPDIR $HOME $PREFIX/etc/ssh $PREFIX/var/run\n";

        String fullScript = envExports + command;

        ShellResult result = executeCommand(fullScript, listener);

        if (termuxUid > 0) {
            executeCommand("chown -R " + termuxUid + ":" + termuxUid + " /data/data/com.termux/files 2>/dev/null || chown -R " + termuxUid + ":" + termuxUid + " /data/user/0/com.termux/files 2>/dev/null || true");
        }

        return result;
    }
}
