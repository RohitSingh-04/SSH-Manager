package com.rsos.sshmanager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BootReceiver extends BroadcastReceiver {

    private static final ExecutorService bootExecutor = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;

        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) ||
            "android.intent.action.QUICKBOOT_POWERON".equals(action) ||
            "com.htc.intent.action.QUICKBOOT_POWERON".equals(action) ||
            Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action) ||
            Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {

            FileLogger.log("[BOOT] Received boot intent: " + action);

            final PendingResult pendingResult = goAsync();

            bootExecutor.execute(() -> {
                try {
                    boolean rebootProtection = PreferencesManager.isRebootProtectionEnabled(context);
                    boolean wasRunning = PreferencesManager.wasSSHRunning(context);

                    FileLogger.log("[BOOT] Reboot Protection: " + rebootProtection + " | Was Running Before Reboot: " + wasRunning);

                    // Logic table:
                    // reboot_protection | previous state | after reboot
                    // true              | on (true)      | on (start SSH)
                    // true              | off (false)    | off (do nothing)
                    // false             | on (true)      | off (do nothing, update stored state)
                    // false             | off (false)    | off (do nothing)

                    if (!rebootProtection) {
                        FileLogger.log("[BOOT] Reboot protection is DISABLED (false). SSH will NOT start on boot.");
                        PreferencesManager.setWasSSHRunning(context, false);
                        return;
                    }

                    if (!wasRunning) {
                        FileLogger.log("[BOOT] Reboot protection is ENABLED (true), but SSH was NOT running before reboot (previous state = off). SSH will NOT start on boot.");
                        return;
                    }

                    FileLogger.log("[BOOT] Reboot protection is ENABLED and SSH was ON before reboot (true | on). Starting SSH...");

                    // Edge case check 1: Root availability
                    if (!RootShell.checkRoot()) {
                        FileLogger.log("[BOOT_ERROR] Root check failed on boot. Cannot auto-start SSH.");
                        PreferencesManager.setWasSSHRunning(context, false);
                        return;
                    }

                    // Edge case check 2: Termux installation & initialization
                    TermuxManager.TermuxInfo termuxInfo = TermuxManager.getTermuxInfo(context);
                    if (!termuxInfo.isInstalled || !termuxInfo.isInitialized || termuxInfo.uid <= 0) {
                        FileLogger.log("[BOOT_ERROR] Termux not installed or not initialized on boot. Cannot auto-start SSH.");
                        PreferencesManager.setWasSSHRunning(context, false);
                        return;
                    }

                    // Edge case check 3: OpenSSH package installation
                    TermuxManager.SSHStatus status = TermuxManager.getSSHStatus(termuxInfo.uid);
                    if (!status.isInstalled) {
                        FileLogger.log("[BOOT_ERROR] OpenSSH package is not installed in Termux. Cannot auto-start SSH.");
                        PreferencesManager.setWasSSHRunning(context, false);
                        return;
                    }

                    // Edge case check 4: SSH already running
                    if (status.isRunning) {
                        FileLogger.log("[BOOT] SSH is already running on boot.");
                        PreferencesManager.setWasSSHRunning(context, true);
                        return;
                    }

                    // Perform auto-start
                    boolean started = TermuxManager.startSSH(termuxInfo.uid, line -> FileLogger.log("[BOOT_LOG] " + line));
                    if (started) {
                        FileLogger.log("[BOOT_SUCCESS] SSH server auto-started successfully after reboot!");
                        PreferencesManager.setWasSSHRunning(context, true);
                    } else {
                        FileLogger.log("[BOOT_ERROR] Failed to auto-start SSH server on boot.");
                        PreferencesManager.setWasSSHRunning(context, false);
                    }
                } catch (Exception e) {
                    FileLogger.log("[BOOT_EXCEPTION] Exception during boot receiver execution: " + e.getMessage());
                } finally {
                    pendingResult.finish();
                }
            });
        }
    }
}
