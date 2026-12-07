package com.rsos.sshmanager;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NetworkMonitor {

    public interface NetworkChangeListener {
        void onNetworkChanged(List<TermuxManager.NetworkAddress> currentIPs, boolean sshReloaded);
    }

    private final Context context;
    private final ConnectivityManager connectivityManager;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ConnectivityManager.NetworkCallback networkCallback;
    private NetworkChangeListener listener;

    private String lastKnownPrimaryIP = "";
    private long lastReloadTimestamp = 0;
    private static final long DEBOUNCE_MS = 3000;

    public NetworkMonitor(Context context) {
        this.context = context.getApplicationContext();
        this.connectivityManager = (ConnectivityManager) this.context.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    public void setListener(NetworkChangeListener listener) {
        this.listener = listener;
    }

    public synchronized void startMonitoring() {
        if (networkCallback != null || connectivityManager == null) return;

        List<TermuxManager.NetworkAddress> initialIPs = TermuxManager.getNetworkIPs();
        if (!initialIPs.isEmpty()) {
            lastKnownPrimaryIP = initialIPs.get(0).ipAddress;
        }

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onLinkPropertiesChanged(@androidx.annotation.NonNull Network network, @androidx.annotation.NonNull LinkProperties linkProperties) {
                handleNetworkEvent("onLinkPropertiesChanged");
            }

            @Override
            public void onAvailable(@androidx.annotation.NonNull Network network) {
                handleNetworkEvent("onAvailable");
            }

            @Override
            public void onLost(@androidx.annotation.NonNull Network network) {
                handleNetworkEvent("onLost");
            }
        };

        try {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            connectivityManager.registerNetworkCallback(request, networkCallback);
            FileLogger.log("[NETWORK_MONITOR] Network monitoring started.");
        } catch (Exception e) {
            FileLogger.log("[NETWORK_MONITOR_ERROR] Failed to register network callback: " + e.getMessage());
        }
    }

    public synchronized void stopMonitoring() {
        if (networkCallback != null && connectivityManager != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
                FileLogger.log("[NETWORK_MONITOR] Network monitoring stopped.");
            } catch (Exception ignored) {
            }
            networkCallback = null;
        }
    }

    private void handleNetworkEvent(String source) {
        executor.execute(() -> {
            List<TermuxManager.NetworkAddress> currentIPs = TermuxManager.getNetworkIPs();
            String currentPrimaryIP = !currentIPs.isEmpty() ? currentIPs.get(0).ipAddress : "127.0.0.1";

            if (currentPrimaryIP.equals(lastKnownPrimaryIP)) {
                return;
            }

            long now = System.currentTimeMillis();
            if (now - lastReloadTimestamp < DEBOUNCE_MS) {
                return;
            }

            String oldIP = lastKnownPrimaryIP;
            lastKnownPrimaryIP = currentPrimaryIP;
            lastReloadTimestamp = now;

            boolean autoReloadEnabled = PreferencesManager.isAutoReloadOnIPChangeEnabled(context);
            FileLogger.log("[NETWORK] IP change detected (" + source + "): " + oldIP + " -> " + currentPrimaryIP + " | Auto-Reload Setting: " + autoReloadEnabled);

            if (!autoReloadEnabled) {
                FileLogger.log("[NETWORK] Auto Reload on IP Change is DISABLED (false). No SSH reload performed.");
                if (listener != null) {
                    mainHandler.post(() -> listener.onNetworkChanged(currentIPs, false));
                }
                return;
            }

            TermuxManager.TermuxInfo termuxInfo = TermuxManager.getTermuxInfo(context);
            if (!termuxInfo.isInstalled || !termuxInfo.isInitialized || termuxInfo.uid <= 0) {
                FileLogger.log("[NETWORK] Termux not installed or not initialized. Skipping auto-reload.");
                if (listener != null) {
                    mainHandler.post(() -> listener.onNetworkChanged(currentIPs, false));
                }
                return;
            }

            TermuxManager.SSHStatus sshStatus = TermuxManager.getSSHStatus(termuxInfo.uid);
            if (!sshStatus.isRunning) {
                FileLogger.log("[NETWORK] IP change detected, but SSH is currently STOPPED. Skipping auto-reload.");
                if (listener != null) {
                    mainHandler.post(() -> listener.onNetworkChanged(currentIPs, false));
                }
                return;
            }

            FileLogger.log("[NETWORK] Auto-reloading SSH server due to IP change...");
            TermuxManager.stopSSH(termuxInfo.uid, line -> FileLogger.log("[RELOAD_LOG] " + line));
            boolean started = TermuxManager.startSSH(termuxInfo.uid, line -> FileLogger.log("[RELOAD_LOG] " + line));

            if (started) {
                FileLogger.log("[NETWORK_SUCCESS] SSH server reloaded successfully on new IP: " + currentPrimaryIP);
                PreferencesManager.setWasSSHRunning(context, true);
            } else {
                FileLogger.log("[NETWORK_ERROR] Failed to auto-reload SSH server on IP change.");
                PreferencesManager.setWasSSHRunning(context, false);
            }

            if (listener != null) {
                mainHandler.post(() -> listener.onNetworkChanged(currentIPs, started));
            }
        });
    }
}
