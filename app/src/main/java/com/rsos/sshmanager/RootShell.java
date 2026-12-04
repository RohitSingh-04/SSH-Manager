package com.rsos.sshmanager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class RootShell {

    public static boolean checkRoot() {
        ShellResult res = executeCommand("id");
        return res.isSuccess() && res.stdout.contains("uid=0");
    }

    public static ShellResult executeCommand(String command) {
        return executeCommand(command, null);
    }

    public static ShellResult executeCommand(String command, LogListener listener) {
        StringBuilder stdout = new StringBuilder();
        StringBuilder stderr = new StringBuilder();
        int exitCode = -1;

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
                    }
                } catch (Exception ignored) {
                }
            });

            exitCode = process.waitFor();
            stdoutFuture.get();
            stderrFuture.get();
            streamPool.shutdown();

        } catch (Exception e) {
            if (listener != null) {
                listener.onLog("[EXCEPTION] " + e.getMessage());
            }
            stderr.append(e.getMessage());
        }

        return new ShellResult(exitCode, stdout.toString().trim(), stderr.toString().trim());
    }

    public static ShellResult executeInTermux(int termuxUid, String command, LogListener listener) {
        String envExports = "export PREFIX=/data/data/com.termux/files/usr; " +
                "export HOME=/data/data/com.termux/files/home; " +
                "export PATH=$PREFIX/bin:$PATH; " +
                "export LD_LIBRARY_PATH=$PREFIX/lib; " +
                "export TMPDIR=$PREFIX/tmp; ";

        String fullScript = envExports + command;

        // Try running as termux UID first if UID > 0
        if (termuxUid > 0) {
            String uidStr = String.valueOf(termuxUid);
            // su <uid> -c "<cmd>"
            String suUidCmd = "su " + uidStr + " -c " + escapeShellArg(fullScript);
            ShellResult result = executeCommand(suUidCmd, listener);

            if (result.isSuccess() || !result.stderr.contains("unknown user") && !result.stderr.contains("No such user")) {
                return result;
            }

            // Fallback: runuser or su -c "su <uid> ..."
            String runUserCmd = "runuser -u " + uidStr + " -- sh -c " + escapeShellArg(fullScript);
            result = executeCommand(runUserCmd, listener);
            if (result.isSuccess()) {
                return result;
            }
        }

        // Fallback: run directly under root su and fix ownership
        ShellResult result = executeCommand(fullScript, listener);
        if (termuxUid > 0) {
            executeCommand("chown -R " + termuxUid + ":" + termuxUid + " /data/data/com.termux/files");
        }
        return result;
    }

    private static String escapeShellArg(String arg) {
        return "'" + arg.replace("'", "'\"'\"'") + "'";
    }
}
