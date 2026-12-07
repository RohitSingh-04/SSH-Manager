package com.rsos.sshmanager;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private Toolbar toolbar;
    private View cardRootWarning;
    private View cardTermuxWarning;
    private View layoutMainContent;
    private View cardConnectionDetails;
    private View cardAuthentication;
    private FrameLayout layoutLoadingOverlay;
    private TextView tvLoadingStatus;

    private TextView tvSSHStatusBadge;
    private TextView tvTermuxUidInfo;
    private MaterialButton btnInstallSSH;
    private MaterialButton btnStartSSH;
    private MaterialButton btnStopSSH;
    private MaterialButton btnUninstallSSH;

    private MaterialSwitch switchRebootProtection;
    private MaterialSwitch switchAutoReloadIP;

    private Spinner spinnerIPAddress;
    private TextView tvPort;
    private TextView tvUsername;
    private TextView tvHostname;
    private TextView tvSSHCommand;
    private ImageButton btnCopyCommand;

    private TextView tvPassAuthStatus;
    private MaterialButton btnChangePassword;
    private MaterialButton btnGenerateKey;

    private MaterialButton btnClearLogs;
    private MaterialButton btnSaveLogs;
    private TextView tvConsoleLogs;
    private ScrollView scrollConsole;

    private MaterialButton btnExitApp;
    private MaterialButton btnRetryRoot;
    private MaterialButton btnRecheckTermux;
    private MaterialButton btnLaunchTermux;
    private TextView tvTermuxWarningText;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TermuxManager.TermuxInfo currentTermuxInfo;
    private TermuxManager.SSHStatus currentSSHStatus;
    private NetworkMonitor networkMonitor;

    private final LogListener logListener = this::appendLog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

        View mainView = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        setupListeners();
        initNetworkMonitor();
        checkEnvironmentAndRefresh(true);
    }

    private void initNetworkMonitor() {
        networkMonitor = new NetworkMonitor(this);
        networkMonitor.setListener((currentIPs, sshReloaded) -> {
            appendLog("[NETWORK] Network IP change detected. Refreshing UI...");
            checkEnvironmentAndRefresh(false);
            if (sshReloaded) {
                Toast.makeText(MainActivity.this, "SSH reloaded due to IP change", Toast.LENGTH_SHORT).show();
            }
        });
        networkMonitor.startMonitoring();
    }

    private void initViews() {
        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(R.string.app_name);
            getSupportActionBar().setSubtitle("Root: Active | Termux SSH");
        }

        cardRootWarning = findViewById(R.id.cardRootWarning);
        cardTermuxWarning = findViewById(R.id.cardTermuxWarning);
        layoutMainContent = findViewById(R.id.layoutMainContent);
        cardConnectionDetails = findViewById(R.id.cardConnectionDetails);
        cardAuthentication = findViewById(R.id.cardAuthentication);
        layoutLoadingOverlay = findViewById(R.id.layoutLoadingOverlay);
        tvLoadingStatus = findViewById(R.id.tvLoadingStatus);

        tvSSHStatusBadge = findViewById(R.id.tvSSHStatusBadge);
        tvTermuxUidInfo = findViewById(R.id.tvTermuxUidInfo);
        btnInstallSSH = findViewById(R.id.btnInstallSSH);
        btnStartSSH = findViewById(R.id.btnStartSSH);
        btnStopSSH = findViewById(R.id.btnStopSSH);
        btnUninstallSSH = findViewById(R.id.btnUninstallSSH);

        spinnerIPAddress = findViewById(R.id.spinnerIPAddress);
        tvPort = findViewById(R.id.tvPort);
        tvUsername = findViewById(R.id.tvUsername);
        tvHostname = findViewById(R.id.tvHostname);
        tvSSHCommand = findViewById(R.id.tvSSHCommand);
        btnCopyCommand = findViewById(R.id.btnCopyCommand);

        tvPassAuthStatus = findViewById(R.id.tvPassAuthStatus);
        btnChangePassword = findViewById(R.id.btnChangePassword);
        btnGenerateKey = findViewById(R.id.btnGenerateKey);

        btnClearLogs = findViewById(R.id.btnClearLogs);
        btnSaveLogs = findViewById(R.id.btnSaveLogs);
        tvConsoleLogs = findViewById(R.id.tvConsoleLogs);
        scrollConsole = findViewById(R.id.scrollConsole);

        btnExitApp = findViewById(R.id.btnExitApp);
        btnRetryRoot = findViewById(R.id.btnRetryRoot);
        btnRecheckTermux = findViewById(R.id.btnRecheckTermux);
        btnLaunchTermux = findViewById(R.id.btnLaunchTermux);
        tvTermuxWarningText = findViewById(R.id.tvTermuxWarningText);
        switchRebootProtection = findViewById(R.id.switchRebootProtection);
        switchAutoReloadIP = findViewById(R.id.switchAutoReloadIP);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_refresh) {
            checkEnvironmentAndRefresh(true);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void setupListeners() {
        btnExitApp.setOnClickListener(v -> finish());
        btnRetryRoot.setOnClickListener(v -> checkEnvironmentAndRefresh(true));
        btnRecheckTermux.setOnClickListener(v -> checkEnvironmentAndRefresh(false));
        btnLaunchTermux.setOnClickListener(v -> TermuxManager.launchTermux(MainActivity.this));

        btnInstallSSH.setOnClickListener(v -> performInstallSSH());
        btnStartSSH.setOnClickListener(v -> performStartSSH());
        btnStopSSH.setOnClickListener(v -> performStopSSH());
        btnUninstallSSH.setOnClickListener(v -> confirmUninstallSSH());

        btnChangePassword.setOnClickListener(v -> showPasswordDialog());
        btnGenerateKey.setOnClickListener(v -> performGenerateKey());
        btnCopyCommand.setOnClickListener(v -> copySSHCommandToClipboard());

        btnClearLogs.setOnClickListener(v -> {
            tvConsoleLogs.setText("Logs cleared.\n");
            FileLogger.clearLogs();
        });

        btnSaveLogs.setOnClickListener(v -> performSaveLogs());

        spinnerIPAddress.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateConnectCommand();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        switchRebootProtection.setChecked(PreferencesManager.isRebootProtectionEnabled(this));
        switchRebootProtection.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferencesManager.setRebootProtectionEnabled(MainActivity.this, isChecked);
            appendLog("[PREF] Reboot Protection set to: " + (isChecked ? "ENABLED" : "DISABLED"));
            Toast.makeText(MainActivity.this, "Reboot Protection " + (isChecked ? "Enabled" : "Disabled"), Toast.LENGTH_SHORT).show();
        });

        switchAutoReloadIP.setChecked(PreferencesManager.isAutoReloadOnIPChangeEnabled(this));
        switchAutoReloadIP.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferencesManager.setAutoReloadOnIPChangeEnabled(MainActivity.this, isChecked);
            appendLog("[PREF] Auto Reload on IP Change set to: " + (isChecked ? "ENABLED" : "DISABLED"));
            Toast.makeText(MainActivity.this, "Auto Reload on IP Change " + (isChecked ? "Enabled" : "Disabled"), Toast.LENGTH_SHORT).show();
        });
    }

    private void showLoading(String message) {
        runOnUiThread(() -> {
            tvLoadingStatus.setText(message);
            layoutLoadingOverlay.setVisibility(View.VISIBLE);
        });
    }

    private void hideLoading() {
        runOnUiThread(() -> layoutLoadingOverlay.setVisibility(View.GONE));
    }

    private void appendLog(String line) {
        runOnUiThread(() -> {
            tvConsoleLogs.append(line + "\n");
            scrollConsole.post(() -> scrollConsole.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void checkEnvironmentAndRefresh(boolean checkRootFirst) {
        showLoading("Checking root & environment permissions...");

        executor.execute(() -> {
            boolean rootAvailable = true;
            if (checkRootFirst) {
                appendLog("[INIT] Testing root access (su -c id)...");
                rootAvailable = RootShell.checkRoot();
            }

            if (!rootAvailable) {
                appendLog("[INIT] Root check FAILED or denied.");
                runOnUiThread(() -> {
                    hideLoading();
                    if (getSupportActionBar() != null) {
                        getSupportActionBar().setSubtitle("Root: DENIED");
                    }
                    cardRootWarning.setVisibility(View.VISIBLE);
                    cardTermuxWarning.setVisibility(View.GONE);
                    setMainContentEnabled(false);
                });
                return;
            }

            appendLog("[INIT] Root access confirmed.");
            appendLog("[INIT] Checking Termux (com.termux) installation & UID...");

            TermuxManager.TermuxInfo termuxInfo = TermuxManager.getTermuxInfo(MainActivity.this);
            currentTermuxInfo = termuxInfo;

            if (!termuxInfo.isInstalled) {
                appendLog("[INIT] Termux package (com.termux) NOT found.");
                runOnUiThread(() -> {
                    hideLoading();
                    if (getSupportActionBar() != null) {
                        getSupportActionBar().setSubtitle("Root: OK | Termux: NOT INSTALLED");
                    }
                    tvTermuxWarningText.setText("Termux package (com.termux) was not found on this device in user or system partitions.");
                    cardRootWarning.setVisibility(View.GONE);
                    cardTermuxWarning.setVisibility(View.VISIBLE);
                    setMainContentEnabled(false);
                });
                return;
            }

            if (!termuxInfo.isInitialized) {
                appendLog("[INIT] Termux environment NOT initialized (usr/bin missing). Setup required.");
                runOnUiThread(() -> {
                    hideLoading();
                    if (getSupportActionBar() != null) {
                        getSupportActionBar().setSubtitle("Root: OK | Termux: SETUP REQUIRED");
                    }
                    String pathInfo = !termuxInfo.packagePath.isEmpty() ? "\nPath: " + termuxInfo.packagePath : "";
                    tvTermuxWarningText.setText("Termux is installed" + (termuxInfo.isSystemApp ? " as a System App" : "") + pathInfo + ", but its command environment (usr/bin) was not found or has not been initialized. If Termux was recently installed or updated, please tap Launch Termux to open Termux once, then tap Re-check Termux.");
                    cardRootWarning.setVisibility(View.GONE);
                    cardTermuxWarning.setVisibility(View.VISIBLE);
                    setMainContentEnabled(false);
                });
                return;
            }

            appendLog("[INIT] Termux found! UID: " + termuxInfo.uid + " Username: " + termuxInfo.username);
            appendLog("[INIT] Querying OpenSSH status...");

            TermuxManager.SSHStatus sshStatus = TermuxManager.getSSHStatus(termuxInfo.uid);
            currentSSHStatus = sshStatus;
            PreferencesManager.setWasSSHRunning(MainActivity.this, sshStatus.isRunning);

            List<TermuxManager.NetworkAddress> ips = TermuxManager.getNetworkIPs();
            String hostname = TermuxManager.getHostname();

            runOnUiThread(() -> {
                hideLoading();
                if (getSupportActionBar() != null) {
                    String sysLabel = termuxInfo.isSystemApp ? " (System)" : "";
                    getSupportActionBar().setSubtitle("UID: " + termuxInfo.uid + sysLabel + " | " + (sshStatus.isRunning ? "SSH Running" : "SSH Stopped"));
                }
                cardRootWarning.setVisibility(View.GONE);
                cardTermuxWarning.setVisibility(View.GONE);
                setMainContentEnabled(true);
                updateUI(termuxInfo, sshStatus, ips, hostname);
            });
        });
    }

    private void setMainContentEnabled(boolean enabled) {
        layoutMainContent.setAlpha(enabled ? 1.0f : 0.4f);
        setViewGroupEnabled(layoutMainContent, enabled);
    }

    private void setViewGroupEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setViewGroupEnabled(group.getChildAt(i), enabled);
            }
        }
    }

    private void updateUI(TermuxManager.TermuxInfo termuxInfo, TermuxManager.SSHStatus sshStatus, List<TermuxManager.NetworkAddress> ips, String hostname) {
        tvTermuxUidInfo.setText(String.format(Locale.US, "UID: %d (%s)", termuxInfo.uid, termuxInfo.username));
        tvUsername.setText(termuxInfo.username);
        tvHostname.setText(hostname);
        tvPort.setText(String.valueOf(sshStatus.port));
        tvPassAuthStatus.setText(String.format("Password Login: %s", sshStatus.passwordAuthEnabled ? "Enabled" : "Disabled"));

        if (!sshStatus.isInstalled) {
            setBadgeStatus("Not Installed", "#757575");
            btnInstallSSH.setVisibility(View.VISIBLE);
            btnStartSSH.setVisibility(View.GONE);
            btnStopSSH.setVisibility(View.GONE);
            btnUninstallSSH.setVisibility(View.GONE);

            cardConnectionDetails.setVisibility(View.GONE);
            cardAuthentication.setVisibility(View.GONE);
        } else if (!sshStatus.isRunning) {
            setBadgeStatus("Stopped", "#F57C00");
            btnInstallSSH.setVisibility(View.GONE);
            btnStartSSH.setVisibility(View.VISIBLE);
            btnStopSSH.setVisibility(View.GONE);
            btnUninstallSSH.setVisibility(View.VISIBLE);

            cardConnectionDetails.setVisibility(View.VISIBLE);
            cardAuthentication.setVisibility(View.VISIBLE);
        } else {
            setBadgeStatus("Running", "#388E3C");
            btnInstallSSH.setVisibility(View.GONE);
            btnStartSSH.setVisibility(View.GONE);
            btnStopSSH.setVisibility(View.VISIBLE);
            btnUninstallSSH.setVisibility(View.VISIBLE);

            cardConnectionDetails.setVisibility(View.VISIBLE);
            cardAuthentication.setVisibility(View.VISIBLE);
        }

        switchRebootProtection.setOnCheckedChangeListener(null);
        switchRebootProtection.setChecked(PreferencesManager.isRebootProtectionEnabled(this));
        switchRebootProtection.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferencesManager.setRebootProtectionEnabled(MainActivity.this, isChecked);
            appendLog("[PREF] Reboot Protection set to: " + (isChecked ? "ENABLED" : "DISABLED"));
            Toast.makeText(MainActivity.this, "Reboot Protection " + (isChecked ? "Enabled" : "Disabled"), Toast.LENGTH_SHORT).show();
        });

        switchAutoReloadIP.setOnCheckedChangeListener(null);
        switchAutoReloadIP.setChecked(PreferencesManager.isAutoReloadOnIPChangeEnabled(this));
        switchAutoReloadIP.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferencesManager.setAutoReloadOnIPChangeEnabled(MainActivity.this, isChecked);
            appendLog("[PREF] Auto Reload on IP Change set to: " + (isChecked ? "ENABLED" : "DISABLED"));
            Toast.makeText(MainActivity.this, "Auto Reload on IP Change " + (isChecked ? "Enabled" : "Disabled"), Toast.LENGTH_SHORT).show();
        });

        ArrayAdapter<TermuxManager.NetworkAddress> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ips);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerIPAddress.setAdapter(adapter);

        updateConnectCommand();
    }

    private void setBadgeStatus(String text, String colorHex) {
        tvSSHStatusBadge.setText(text);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setCornerRadius(16);
        drawable.setColor(Color.parseColor(colorHex));
        tvSSHStatusBadge.setBackground(drawable);
    }

    private void updateConnectCommand() {
        TermuxManager.NetworkAddress selected = (TermuxManager.NetworkAddress) spinnerIPAddress.getSelectedItem();
        String ip = (selected != null) ? selected.ipAddress : "127.0.0.1";
        String user = (currentTermuxInfo != null && !currentTermuxInfo.username.isEmpty()) ? currentTermuxInfo.username : "user";
        int port = (currentSSHStatus != null) ? currentSSHStatus.port : 8022;

        String command = String.format(Locale.US, "ssh -p %d %s@%s", port, user, ip);
        tvSSHCommand.setText(command);
    }

    private void performInstallSSH() {
        if (currentTermuxInfo == null || !currentTermuxInfo.isInstalled) return;

        showLoading("Installing OpenSSH package... Please wait.");
        executor.execute(() -> {
            appendLog("[ACTION] Installing OpenSSH...");
            boolean success = TermuxManager.installSSH(currentTermuxInfo.uid, logListener);

            runOnUiThread(() -> {
                hideLoading();
                Toast.makeText(MainActivity.this, success ? "OpenSSH installed successfully!" : "Failed to install OpenSSH", Toast.LENGTH_SHORT).show();
                checkEnvironmentAndRefresh(false);
            });
        });
    }

    private void performStartSSH() {
        if (currentTermuxInfo == null || !currentTermuxInfo.isInstalled) return;

        showLoading("Starting sshd daemon...");
        executor.execute(() -> {
            appendLog("[ACTION] Starting sshd daemon...");
            boolean success = TermuxManager.startSSH(currentTermuxInfo.uid, logListener);
            if (success) {
                PreferencesManager.setWasSSHRunning(MainActivity.this, true);
            }

            runOnUiThread(() -> {
                hideLoading();
                Toast.makeText(MainActivity.this, success ? "SSH server started!" : "Failed to start SSH server", Toast.LENGTH_SHORT).show();
                checkEnvironmentAndRefresh(false);
            });
        });
    }

    private void performStopSSH() {
        if (currentTermuxInfo == null || !currentTermuxInfo.isInstalled) return;

        showLoading("Stopping sshd daemon...");
        executor.execute(() -> {
            appendLog("[ACTION] Stopping sshd daemon...");
            boolean success = TermuxManager.stopSSH(currentTermuxInfo.uid, logListener);
            if (success) {
                PreferencesManager.setWasSSHRunning(MainActivity.this, false);
            }

            runOnUiThread(() -> {
                hideLoading();
                Toast.makeText(MainActivity.this, success ? "SSH server stopped" : "Failed to stop SSH server", Toast.LENGTH_SHORT).show();
                checkEnvironmentAndRefresh(false);
            });
        });
    }

    private void confirmUninstallSSH() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Uninstall OpenSSH")
                .setMessage("Are you sure you want to uninstall openssh package from Termux?")
                .setPositiveButton("Uninstall", (dialog, which) -> performUninstallSSH())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performUninstallSSH() {
        if (currentTermuxInfo == null || !currentTermuxInfo.isInstalled) return;

        showLoading("Uninstalling OpenSSH...");
        executor.execute(() -> {
            appendLog("[ACTION] Uninstalling OpenSSH package...");
            boolean success = TermuxManager.uninstallSSH(currentTermuxInfo.uid, logListener);
            if (success) {
                PreferencesManager.setWasSSHRunning(MainActivity.this, false);
            }

            runOnUiThread(() -> {
                hideLoading();
                Toast.makeText(MainActivity.this, success ? "OpenSSH uninstalled" : "Failed to uninstall OpenSSH", Toast.LENGTH_SHORT).show();
                checkEnvironmentAndRefresh(false);
            });
        });
    }

    private void showPasswordDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_change_password, null);
        TextInputEditText etPassword = dialogView.findViewById(R.id.etPassword);
        TextInputEditText etConfirmPassword = dialogView.findViewById(R.id.etConfirmPassword);

        new MaterialAlertDialogBuilder(this)
                .setView(dialogView)
                .setPositiveButton("Set Password", (dialog, which) -> {
                    CharSequence passSeq = etPassword.getText();
                    CharSequence confirmSeq = etConfirmPassword.getText();

                    if (passSeq == null || passSeq.length() == 0) {
                        Toast.makeText(MainActivity.this, "Password cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (!passSeq.toString().equals(confirmSeq != null ? confirmSeq.toString() : "")) {
                        Toast.makeText(MainActivity.this, "Passwords do not match", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    char[] passwordChars = new char[passSeq.length()];
                    for (int i = 0; i < passSeq.length(); i++) {
                        passwordChars[i] = passSeq.charAt(i);
                    }

                    etPassword.setText("");
                    etConfirmPassword.setText("");

                    performSetPassword(passwordChars);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    etPassword.setText("");
                    etConfirmPassword.setText("");
                })
                .show();
    }

    private void performSetPassword(char[] passwordChars) {
        if (currentTermuxInfo == null || !currentTermuxInfo.isInstalled) return;

        showLoading("Updating password...");
        executor.execute(() -> {
            appendLog("[ACTION] Setting Termux password...");
            boolean success = TermuxManager.setPassword(currentTermuxInfo.uid, passwordChars, logListener);

            runOnUiThread(() -> {
                hideLoading();
                Toast.makeText(MainActivity.this, success ? "Password set successfully!" : "Failed to set password", Toast.LENGTH_SHORT).show();
                checkEnvironmentAndRefresh(false);
            });
        });
    }

    private void performGenerateKey() {
        if (currentTermuxInfo == null || !currentTermuxInfo.isInstalled) return;

        showLoading("Generating SSH key pair...");
        executor.execute(() -> {
            appendLog("[ACTION] Generating SSH ed25519 key pair...");
            boolean success = TermuxManager.generateSSHKey(currentTermuxInfo.uid, logListener);

            runOnUiThread(() -> {
                hideLoading();
                if (success) {
                    Toast.makeText(MainActivity.this, "SSH Key exported to " + TermuxManager.EXPORT_DIR, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(MainActivity.this, "Failed to generate SSH key pair", Toast.LENGTH_SHORT).show();
                }
                checkEnvironmentAndRefresh(false);
            });
        });
    }

    private void performSaveLogs() {
        String consoleSnapshot = tvConsoleLogs.getText() != null ? tvConsoleLogs.getText().toString() : "";
        btnSaveLogs.setEnabled(false);
        executor.execute(() -> {
            boolean saved = FileLogger.saveLogs(consoleSnapshot);
            runOnUiThread(() -> {
                btnSaveLogs.setEnabled(true);
                Toast.makeText(
                        MainActivity.this,
                        saved ? "Logs have been saved to Downloads" : "Failed to save logs",
                        Toast.LENGTH_SHORT
                ).show();
            });
        });
    }

    private void copySSHCommandToClipboard() {
        String cmd = tvSSHCommand.getText().toString();
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("SSH Command", cmd);
        if (clipboard != null) {
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "SSH command copied to clipboard!", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (networkMonitor != null) {
            networkMonitor.stopMonitoring();
        }
        executor.shutdown();
    }
}
