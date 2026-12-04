package com.rsos.sshmanager;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class TermuxManager {

    public static final String TERMUX_PACKAGE = "com.termux";
    public static final String EXPORT_DIR = "/storage/emulated/0/Download/SSH-Installer";

    public static class TermuxInfo {
        public final boolean isInstalled;
        public final int uid;
        public final String username;

        public TermuxInfo(boolean isInstalled, int uid, String username) {
            this.isInstalled = isInstalled;
            this.uid = uid;
            this.username = username != null ? username : "";
        }
    }

    public static class SSHStatus {
        public final boolean isInstalled;
        public final boolean isRunning;
        public final int port;
        public final boolean passwordAuthEnabled;

        public SSHStatus(boolean isInstalled, boolean isRunning, int port, boolean passwordAuthEnabled) {
            this.isInstalled = isInstalled;
            this.isRunning = isRunning;
            this.port = port;
            this.passwordAuthEnabled = passwordAuthEnabled;
        }
    }

    public static class NetworkAddress {
        public final String interfaceName;
        public final String ipAddress;

        public NetworkAddress(String interfaceName, String ipAddress) {
            this.interfaceName = interfaceName;
            this.ipAddress = ipAddress;
        }

        @Override
        public String toString() {
            return ipAddress + " (" + interfaceName + ")";
        }
    }

    public static TermuxInfo getTermuxInfo(Context context) {
        boolean isInstalled = false;
        int uid = -1;

        try {
            ApplicationInfo appInfo = context.getPackageManager().getApplicationInfo(TERMUX_PACKAGE, 0);
            isInstalled = true;
            uid = appInfo.uid;
        } catch (PackageManager.NameNotFoundException ignored) {
        }

        if (!isInstalled) {
            ShellResult checkResult = RootShell.executeCommand("dumpsys package " + TERMUX_PACKAGE + " | grep userId=");
            if (checkResult.isSuccess() && !checkResult.stdout.isEmpty()) {
                isInstalled = true;
                uid = parseUidFromDumpsys(checkResult.stdout);
            } else {
                ShellResult lsResult = RootShell.executeCommand("[ -d /data/data/" + TERMUX_PACKAGE + " ] && echo 1");
                if ("1".equals(lsResult.stdout.trim())) {
                    isInstalled = true;
                    ShellResult statResult = RootShell.executeCommand("stat -c %u /data/data/" + TERMUX_PACKAGE);
                    try {
                        uid = Integer.parseInt(statResult.stdout.trim());
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        String username = "";
        if (isInstalled && uid > 0) {
            ShellResult whoResult = RootShell.executeInTermux(uid, "$PREFIX/bin/whoami", null);
            if (whoResult.isSuccess() && !whoResult.stdout.isEmpty()) {
                username = whoResult.stdout.trim();
            } else {
                int appId = uid >= 10000 ? (uid % 100000) : uid;
                username = "u0_a" + (appId >= 10000 ? (appId - 10000) : appId);
            }
        }

        return new TermuxInfo(isInstalled, uid, username);
    }

    private static int parseUidFromDumpsys(String dumpsysOut) {
        try {
            int idx = dumpsysOut.indexOf("userId=");
            if (idx != -1) {
                String sub = dumpsysOut.substring(idx + 7).trim();
                int end = 0;
                while (end < sub.length() && Character.isDigit(sub.charAt(end))) {
                    end++;
                }
                if (end > 0) {
                    return Integer.parseInt(sub.substring(0, end));
                }
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    public static SSHStatus getSSHStatus(int termuxUid) {
        ShellResult fileCheck = RootShell.executeInTermux(termuxUid, "[ -x $PREFIX/bin/sshd ] && echo 1", null);
        boolean sshdBinaryExists = "1".equals(fileCheck.stdout.trim());

        ShellResult dpkgCheck = RootShell.executeInTermux(termuxUid, "$PREFIX/bin/dpkg -s openssh 2>/dev/null | grep 'Status: install ok installed'", null);
        boolean dpkgInstalled = !dpkgCheck.stdout.trim().isEmpty();

        boolean isInstalled = sshdBinaryExists || dpkgInstalled;

        boolean isRunning = false;
        if (isInstalled) {
            ShellResult pgrepCheck = RootShell.executeCommand("pgrep -f sshd || pidof sshd");
            isRunning = !pgrepCheck.stdout.trim().isEmpty();
        }

        int port = 8022;
        boolean passAuth = true;

        if (isInstalled) {
            ShellResult portCheck = RootShell.executeInTermux(termuxUid, "grep -i '^Port ' $PREFIX/etc/ssh/sshd_config | awk '{print $2}'", null);
            if (!portCheck.stdout.trim().isEmpty()) {
                try {
                    port = Integer.parseInt(portCheck.stdout.trim());
                } catch (Exception ignored) {
                }
            }

            ShellResult passAuthCheck = RootShell.executeInTermux(termuxUid, "grep -i '^PasswordAuthentication ' $PREFIX/etc/ssh/sshd_config | awk '{print $2}'", null);
            if (!passAuthCheck.stdout.trim().isEmpty()) {
                passAuth = "yes".equalsIgnoreCase(passAuthCheck.stdout.trim());
            }
        }

        return new SSHStatus(isInstalled, isRunning, port, passAuth);
    }

    public static boolean installSSH(int termuxUid, LogListener listener) {
        if (listener != null) listener.onLog("=== Updating package repositories... ===");
        RootShell.executeInTermux(termuxUid, "pkg update -y", listener);

        if (listener != null) listener.onLog("=== Installing openssh... ===");
        ShellResult result = RootShell.executeInTermux(termuxUid, "pkg install -y openssh", listener);

        if (result.isSuccess()) {
            if (listener != null) listener.onLog("=== OpenSSH installed successfully! ===");
            return true;
        } else {
            if (listener != null) listener.onLog("=== Primary pkg install failed. Retrying apt-get install... ===");
            ShellResult aptResult = RootShell.executeInTermux(termuxUid, "apt-get update -y && apt-get install -y openssh", listener);
            return aptResult.isSuccess();
        }
    }

    public static boolean startSSH(int termuxUid, LogListener listener) {
        if (listener != null) listener.onLog("=== Ensuring host keys exist... ===");
        RootShell.executeInTermux(termuxUid, "$PREFIX/bin/ssh-keygen -A", listener);

        if (listener != null) listener.onLog("=== Ensuring run runtime dir exists... ===");
        RootShell.executeInTermux(termuxUid, "mkdir -p $PREFIX/var/run", listener);

        if (listener != null) listener.onLog("=== Starting sshd server... ===");
        ShellResult result = RootShell.executeInTermux(termuxUid, "$PREFIX/bin/sshd", listener);

        SSHStatus status = getSSHStatus(termuxUid);
        if (status.isRunning) {
            if (listener != null) listener.onLog("=== sshd is now RUNNING! ===");
            return true;
        } else {
            if (listener != null) listener.onLog("=== sshd failed to start. Standard output/err: " + result.getCombinedOutput() + " ===");
            return false;
        }
    }

    public static boolean stopSSH(int termuxUid, LogListener listener) {
        if (listener != null) listener.onLog("=== Stopping sshd server... ===");
        RootShell.executeCommand("pkill -f sshd || killall sshd || kill -9 $(pgrep sshd)", listener);

        SSHStatus status = getSSHStatus(termuxUid);
        if (!status.isRunning) {
            if (listener != null) listener.onLog("=== sshd stopped cleanly. ===");
            return true;
        } else {
            if (listener != null) listener.onLog("=== Failed to stop sshd. ===");
            return false;
        }
    }

    public static boolean uninstallSSH(int termuxUid, LogListener listener) {
        stopSSH(termuxUid, listener);
        if (listener != null) listener.onLog("=== Uninstalling openssh package... ===");
        ShellResult result = RootShell.executeInTermux(termuxUid, "pkg uninstall -y openssh", listener);

        if (result.isSuccess()) {
            if (listener != null) listener.onLog("=== OpenSSH uninstalled. ===");
            return true;
        } else {
            ShellResult aptResult = RootShell.executeInTermux(termuxUid, "apt-get remove -y openssh", listener);
            return aptResult.isSuccess();
        }
    }

    public static boolean setPassword(int termuxUid, char[] password, LogListener listener) {
        if (password == null || password.length == 0) return false;

        String passStr = new String(password);
        try {
            if (listener != null) listener.onLog("=== Setting Termux account password... ===");
            String cmd = "printf '%s\\n%s\\n' " + escapeShellArg(passStr) + " " + escapeShellArg(passStr) + " | $PREFIX/bin/passwd";
            ShellResult passResult = RootShell.executeInTermux(termuxUid, cmd, listener);

            if (listener != null) listener.onLog("=== Updating sshd_config PasswordAuthentication yes... ===");
            String updateConfigCmd =
                    "mkdir -p $PREFIX/etc/ssh && " +
                    "touch $PREFIX/etc/ssh/sshd_config && " +
                    "sed -i 's/^#*PasswordAuthentication.*/PasswordAuthentication yes/' $PREFIX/etc/ssh/sshd_config && " +
                    "grep -q '^PasswordAuthentication yes' $PREFIX/etc/ssh/sshd_config || echo 'PasswordAuthentication yes' >> $PREFIX/etc/ssh/sshd_config";
            RootShell.executeInTermux(termuxUid, updateConfigCmd, listener);

            if (listener != null) listener.onLog("=== Password updated successfully! ===");
            return passResult.isSuccess();
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public static boolean generateSSHKey(int termuxUid, LogListener listener) {
        if (listener != null) listener.onLog("=== Generating SSH ed25519 key pair... ===");

        String keyGenScript =
                "mkdir -p $HOME/.ssh && " +
                "chmod 700 $HOME/.ssh && " +
                "rm -f $HOME/.ssh/id_ed25519 $HOME/.ssh/id_ed25519.pub && " +
                "$PREFIX/bin/ssh-keygen -t ed25519 -f $HOME/.ssh/id_ed25519 -N '' -C 'SSHManager' && " +
                "cat $HOME/.ssh/id_ed25519.pub >> $HOME/.ssh/authorized_keys && " +
                "sort -u $HOME/.ssh/authorized_keys -o $HOME/.ssh/authorized_keys && " +
                "chmod 600 $HOME/.ssh/authorized_keys";

        ShellResult keyResult = RootShell.executeInTermux(termuxUid, keyGenScript, listener);

        if (!keyResult.isSuccess()) {
            if (listener != null) listener.onLog("=== ed25519 keygen failed. Retrying with RSA... ===");
            String rsaScript =
                    "mkdir -p $HOME/.ssh && " +
                    "chmod 700 $HOME/.ssh && " +
                    "rm -f $HOME/.ssh/id_rsa $HOME/.ssh/id_rsa.pub && " +
                    "$PREFIX/bin/ssh-keygen -t rsa -b 4096 -f $HOME/.ssh/id_rsa -N '' -C 'SSHManager' && " +
                    "cat $HOME/.ssh/id_rsa.pub >> $HOME/.ssh/authorized_keys && " +
                    "sort -u $HOME/.ssh/authorized_keys -o $HOME/.ssh/authorized_keys && " +
                    "chmod 600 $HOME/.ssh/authorized_keys";
            keyResult = RootShell.executeInTermux(termuxUid, rsaScript, listener);
        }

        if (listener != null) listener.onLog("=== Exporting key pair to " + EXPORT_DIR + "... ===");
        String exportScript =
                "mkdir -p " + EXPORT_DIR + " && " +
                "cp $HOME/.ssh/id_* " + EXPORT_DIR + "/ 2>/dev/null || true && " +
                "chmod 644 " + EXPORT_DIR + "/* 2>/dev/null || true";

        RootShell.executeCommand(exportScript, listener);

        if (listener != null) listener.onLog("=== Key pair generation & export complete! ===");
        return keyResult.isSuccess();
    }

    public static List<NetworkAddress> getNetworkIPs() {
        List<NetworkAddress> list = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces != null) {
                for (NetworkInterface netIf : Collections.list(interfaces)) {
                    if (netIf.isLoopback() || !netIf.isUp()) continue;
                    Enumeration<InetAddress> addresses = netIf.getInetAddresses();
                    for (InetAddress addr : Collections.list(addresses)) {
                        if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                            list.add(new NetworkAddress(netIf.getName(), addr.getHostAddress()));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (list.isEmpty()) {
            list.add(new NetworkAddress("local", "127.0.0.1"));
        }
        return list;
    }

    public static String getHostname() {
        ShellResult res = RootShell.executeCommand("getprop net.hostname || hostname");
        if (res.isSuccess() && !res.stdout.isEmpty()) {
            return res.stdout.trim();
        }
        return Build.MODEL;
    }

    private static String escapeShellArg(String arg) {
        return "'" + arg.replace("'", "'\"'\"'") + "'";
    }
}
