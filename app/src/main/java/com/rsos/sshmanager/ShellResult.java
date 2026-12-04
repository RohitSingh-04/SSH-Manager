package com.rsos.sshmanager;

public class ShellResult {
    public final int exitCode;
    public final String stdout;
    public final String stderr;

    public ShellResult(int exitCode, String stdout, String stderr) {
        this.exitCode = exitCode;
        this.stdout = stdout != null ? stdout : "";
        this.stderr = stderr != null ? stderr : "";
    }

    public boolean isSuccess() {
        return exitCode == 0;
    }

    public String getCombinedOutput() {
        if (stdout.isEmpty()) return stderr;
        if (stderr.isEmpty()) return stdout;
        return stdout + "\n" + stderr;
    }
}
