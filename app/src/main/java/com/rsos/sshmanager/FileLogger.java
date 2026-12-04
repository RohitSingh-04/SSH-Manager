package com.rsos.sshmanager;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.Locale;

public class FileLogger {

    public static final String LOG_FILE_PATH = "/storage/emulated/0/Download/logs.log";
    private static final int MAX_BUFFERED_LINES = 5000;
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private static final Deque<String> LOG_BUFFER = new ArrayDeque<>();

    public static synchronized void log(String message) {
        if (message == null) return;

        String timestamp = DATE_FORMAT.format(new Date());
        String logLine = "[" + timestamp + "] " + message;

        if (LOG_BUFFER.size() >= MAX_BUFFERED_LINES) {
            LOG_BUFFER.removeFirst();
        }
        LOG_BUFFER.addLast(logLine);
    }

    public static synchronized void clearLogs() {
        LOG_BUFFER.clear();
    }

    public static boolean saveLogs(String fallbackContent) {
        String content;
        synchronized (FileLogger.class) {
            if (!LOG_BUFFER.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (String line : LOG_BUFFER) {
                    sb.append(line).append('\n');
                }
                content = sb.toString();
            } else {
                content = fallbackContent != null ? fallbackContent : "";
            }
        }

        // Try writing directly via Java
        try {
            File file = new File(LOG_FILE_PATH);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try (PrintWriter writer = new PrintWriter(new FileWriter(file, false))) {
                writer.print(content);
                return true;
            }
        } catch (Exception ignored) {
        }

        // Fallback: write via root shell in one command
        String marker = "__SSHMANAGER_LOGS_" + System.nanoTime() + "__";
        while (content.contains(marker)) {
            marker += "_X";
        }
        String body = content.endsWith("\n") ? content : content + "\n";
        String cmd = "mkdir -p /storage/emulated/0/Download && " +
                "cat <<'" + marker + "' > " + LOG_FILE_PATH + "\n" +
                body +
                marker + "\n" +
                "chmod 644 " + LOG_FILE_PATH + " 2>/dev/null || true";
        ShellResult result = RootShell.executeCommand(cmd);
        return result.isSuccess();
    }
}
