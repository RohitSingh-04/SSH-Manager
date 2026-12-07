# SSH Manager

**Manage an OpenSSH server on Android through Termux - without manually navigating the terminal.**

SSH Manager is an Android application that uses root privileges to manage OpenSSH inside Termux. It provides a graphical interface for installing, configuring, starting, and stopping the SSH server, as well as managing authentication and retrieving connection details.

Built with Java and Android SDK, SSH Manager bridges Android's root environment with Termux's Linux userspace to make running an SSH server on an Android device easier.

---

## Features

- **One-Tap SSH Management** - Install OpenSSH and start or stop the SSH daemon directly from the application.
- **Termux Integration** - Detects Termux, retrieves its application UID, and executes package-management commands in the correct user environment.
- **Reboot Protection** - Toggle auto-start for the SSH daemon on device reboot, intelligently starting SSH only if it was running prior to reboot.
- **Auto Reload on IP Change** - Monitors network IP changes in real-time, automatically restarting the SSH daemon and updating connection strings when changing networks.
- **Root Integration** - Uses root privileges to interact with Termux, including support for system-installed Termux configurations.
- **SSH Authentication** - Supports password-based and SSH key-based authentication.
- **Connection Information** - Retrieve device IP addresses, SSH port, hostname, and connection commands.
- **SSH Key Generation** - Generate SSH keys for secure authentication.
- **Execution Logs** - View command execution logs and export them manually to the Downloads folder.
- **Service Monitoring** - Check SSH daemon status and manage its lifecycle.
- **Material Design UI** - Manage SSH services through a straightforward Android interface.

## Screenshots

| SSH Not Installed | Installing SSH |
|---|---|
| <img src="docs/screenshots/not_installed.png" alt="SSH not installed" width="300"> | <img src="docs/screenshots/installing_ssh.png" alt="Installing SSH" width="300"> |

| SSH Installed | Reboot and IP Persistence |
|---|---|
| <img src="docs/screenshots/installed_ssh.png" alt="SSH installed" width="300"> | <img src="docs/screenshots/reboot_and_ip_persist.png" alt="Reboot and IP persistence settings" width="300"> |

| Execution Logs |
|---|
| <img src="docs/screenshots/logs.png" alt="Execution logs" width="300"> |

## Requirements

| Requirement | Details |
|---|---|
| Android | Android 10 (API 29) or later |
| Root Access | Required |
| Root Manager | Magisk or compatible `su` implementation |
| Terminal Environment | Termux |
| SSH Server | OpenSSH (installed through Termux) |
| Network | Wi-Fi or another active network connection |

**Important:** SSH Manager requires root access to perform privileged operations. A rooted device with Magisk and a working Termux installation is recommended.

## How It Works

SSH Manager acts as a management layer between Android's root environment and the Termux userspace.

```text
             SSH Manager
                  |
                  v
             RootShell
                  |
          Root Privileges
                  |
          +-------+-------+
          |               |
          v               v
    Mount Master     Termux UID
    Namespace        + inet Group
          |               |
          v               v
     Android System    Termux
                       Userspace
                          |
                          v
                     Package Manager
                       (apt/dpkg)
                          |
                          v
                      OpenSSH
                          |
                          v
                        sshd
                          |
                          v
                   SSH Connections
```

### Command Execution

The application uses two execution paths:

- **Root execution:** Uses `su --mount-master` where supported, with a fallback to standard `su -c`, to access files across Android application mount namespaces.
- **Termux execution:** Runs package-management operations using Termux's application UID and the supplementary `inet` group, preserving the required Termux environment.

This separation is important because Termux's package manager does not allow package operations to run directly as root.

## Installation

### 1. Install Termux

Install Termux on your Android device and complete its initial setup.

Make sure Termux is accessible to SSH Manager.

### 2. Install SSH Manager

Download the latest APK from the repository's Releases section.

[**Download Latest Release**](https://github.com/RohitSingh-04/SSH-Manager/releases)

Install the APK on your Android device.

### 3. Grant Root Access

Open SSH Manager and grant the requested root permission through Magisk or your installed root manager.

### 4. Install OpenSSH

Use the application's **Install SSH** option to install and configure OpenSSH inside Termux.

### 5. Start SSH Server

Once installation is complete, use **Start SSH** to launch the SSH daemon.

The application will display the relevant connection information.

## Connecting to Your Device

Once the SSH server is running, connect from another device on the same network.

Example:

```bash
ssh username@192.168.1.100 -p 8022
```

Replace the username and IP address with the values displayed by SSH Manager.

The default SSH port used by the tested configuration is `8022`.

For key-based authentication:

```bash
ssh -i ~/.ssh/id_ed25519 username@192.168.1.100 -p 8022
```

You can also use SSH Manager's generated connection command.

## Logging

SSH Manager includes an execution logging system to help diagnose installation and service-management issues.

- Execution logs are buffered in memory.
- Logs are not automatically written to shared storage.
- Use **Save Logs** to export the available logs.
- Saved logs are stored at:

```text
/storage/emulated/0/Download/logs.log
```

## Security Considerations

- Root access is required for privileged operations.
- Use SSH key authentication whenever possible.
- Use a strong password if password authentication is enabled.
- Avoid exposing SSH directly to the public internet without appropriate security controls.
- Keep Termux and OpenSSH updated.
- Review SSH authentication settings before allowing remote connections.

**Note:** A working SSH connection over your local network does not automatically make the device accessible over the internet. Remote access requires an appropriately secured networking solution.

## Building From Source

### Prerequisites

- Android Studio
- JDK 11
- Android SDK
- Gradle wrapper included in the repository

### Clone the Repository

```bash
git clone https://github.com/RohitSingh-04/SSH-Manager.git

cd SSH-Manager
```

### Build Debug APK

On Windows:

```powershell
.\gradlew.bat assembleDebug
```

On Linux/macOS:

```bash
./gradlew assembleDebug
```

### Run Unit Tests

```bash
./gradlew testDebugUnitTest
```

The generated debug APK will be available at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Technology Stack

| Technology | Purpose |
|---|---|
| Java 11 | Application development |
| Android SDK | Android platform integration |
| Android Gradle Plugin | Build system |
| Material Components | User interface |
| Magisk / SU | Root command execution |
| Termux | Linux userspace |
| OpenSSH | SSH server and authentication |
| ADB | Device debugging and verification |

## Project Structure

```text
SSH-Manager/
├── app/
│   └── src/
│       └── main/
│           ├── java/
│           │   └── com/rsos/sshmanager/
│           │       ├── MainActivity.java
│           │       ├── BootReceiver.java
│           │       ├── NetworkMonitor.java
│           │       ├── PreferencesManager.java
│           │       ├── RootShell.java
│           │       ├── TermuxManager.java
│           │       ├── FileLogger.java
│           │       └── ShellResult.java
│           ├── res/
│           └── AndroidManifest.xml
│
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── gradlew
```

## Verification

SSH Manager has been tested on a rooted Redmi Y3 running a custom Android ROM.

Verified functionality includes:

- Termux detection as a system application.
- Correct Termux UID detection (`10080`).
- Successful OpenSSH installation through Termux.
- Successful SSH daemon startup.
- SSH service running on port `8022`.
- On-demand execution log export to Downloads.
- Successful debug build and unit tests.

## Troubleshooting

| Problem | Possible Solution |
|---|---|
| Root access unavailable | Check Magisk and grant SSH Manager root permission. |
| Termux not detected | Verify that Termux is installed and accessible. |
| OpenSSH installation fails | Check Termux initialization, network access, and package repositories. |
| DNS resolution fails | Verify network connectivity and Termux's supplementary `inet` group. |
| SSH server fails to start | Check OpenSSH installation and execution logs. |
| Cannot connect over Wi-Fi | Verify the device IP, SSH port, network connectivity, and firewall settings. |

## Contributing

Contributions, bug reports, and feature requests are welcome.

1. Fork this repository.
2. Create a feature branch.
3. Make your changes.
4. Test your changes on a suitable Android device.
5. Submit a pull request with a clear description.

Please include relevant execution logs when reporting installation or SSH service issues.

## License

Add your chosen open-source license here before distributing the project.

---

**Developed by [Rohit Singh](https://github.com/RohitSingh-04)**

[GitHub Repository](https://github.com/RohitSingh-04/SSH-Manager) • [Report an Issue](https://github.com/RohitSingh-04/SSH-Manager/issues) • [Releases](https://github.com/RohitSingh-04/SSH-Manager/releases)
