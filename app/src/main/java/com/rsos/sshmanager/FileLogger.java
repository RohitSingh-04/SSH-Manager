package com.rsos.sshmanager;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class FileLogger {

    public static final String LOG_FILE_PATH = "/storage/emulated/0/Download/logs.log";
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);

    public static synchronized void log(String message) {
        if (message == null) return;

        String timestamp = DATE_FORMAT.format(new Date());
        String logLine = "[" + timestamp + "] " + message;

        // Try writing directly via Java
        try {
            File file = new File(LOG_FILE_PATH);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try (PrintWriter writer = new PrintWriter(new FileWriter(file, true))) {
                writer.println(logLine);
                return;
            }
        } catch (Exception ignored) {
        }

        // Fallback: append via root command
        String escaped = logLine.replace("'", "'\"'\"'");
        RootShell.executeCommand("mkdir -p /storage/emulated/0/Download && echo '" + escaped + "' >> " + LOG_FILE_PATH);
    }

    public static synchronized void clearLogs() {
        try {
            File file = new File(LOG_FILE_PATH);
            if (file.exists()) {
                file.delete();
            }
        } catch (Exception ignored) {
        }
        RootShell.executeCommand("rm -f " + LOG_FILE_PATH + " && touch " + LOG_FILE_PATH);
    }
}
