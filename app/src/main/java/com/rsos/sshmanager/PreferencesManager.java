package com.rsos.sshmanager;

import android.content.Context;
import android.content.SharedPreferences;

public class PreferencesManager {
    private static final String PREF_NAME = "ssh_manager_prefs";
    private static final String KEY_REBOOT_PROTECTION = "reboot_protection";
    private static final String KEY_WAS_SSH_RUNNING = "was_ssh_running";
    private static final String KEY_AUTO_RELOAD_ON_IP_CHANGE = "auto_reload_on_ip_change";

    private static SharedPreferences getPrefs(Context context) {
        Context targetContext = context.isDeviceProtectedStorage()
                ? context
                : context.createDeviceProtectedStorageContext();
        Context finalContext = (targetContext != null) ? targetContext : context;
        return finalContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isRebootProtectionEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_REBOOT_PROTECTION, false);
    }

    public static void setRebootProtectionEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_REBOOT_PROTECTION, enabled).apply();
    }

    public static boolean wasSSHRunning(Context context) {
        return getPrefs(context).getBoolean(KEY_WAS_SSH_RUNNING, false);
    }

    public static void setWasSSHRunning(Context context, boolean running) {
        getPrefs(context).edit().putBoolean(KEY_WAS_SSH_RUNNING, running).apply();
    }

    public static boolean isAutoReloadOnIPChangeEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_AUTO_RELOAD_ON_IP_CHANGE, false);
    }

    public static void setAutoReloadOnIPChangeEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_RELOAD_ON_IP_CHANGE, enabled).apply();
    }
}
