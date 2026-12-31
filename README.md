# Fintrax

Fintrax is a desktop personal-finance app for syncing, importing, and organizing banking transactions.

## For users

The [latest GitHub Release](https://github.com/markusblock/fintrax/releases/latest) includes Windows x64 (`.exe`), macOS Intel and Apple silicon (`.dmg`), and Linux x64 (`.AppImage`) packages. Java 21 is bundled; no separate Java installation is needed.

Packages are unsigned and macOS packages are not notarized. Windows SmartScreen or macOS Gatekeeper may warn that the publisher is unknown. Continue only if you downloaded Fintrax from the official GitHub Releases page and trust its source.

### Install or update

- **Windows:** Download and run the Windows x64 installer. If SmartScreen blocks it, select **More info → Run anyway** only after verifying the download. Update by running the newer installer.
- **macOS:** Download the DMG for your Mac (Intel or Apple silicon), then drag `Fintrax.app` to **Applications**. If Gatekeeper blocks first launch, Control-click the app and choose **Open**. Update by replacing the app with the one from the newest DMG.
- **Linux:** Download the x64 AppImage, run `chmod +x fintrax-VERSION-linux-x64.AppImage`, then launch it. Your distribution may require FUSE 2 compatibility. Update by replacing the old AppImage.

Uninstalling the app does not delete Fintrax data or backups.

User guides: [English](docs/user-guide/user-guide.en.md) · [Deutsch](docs/user-guide/user-guide.de.md)

[Backup and recovery](docs/backup-recovery.md)

## For developers

Prerequisite: JDK 21 and a desktop environment for the JavaFX app. Gradle is included through the wrapper.

```sh
git clone https://github.com/markusblock/fintrax.git
cd fintrax
./gradlew :app:run
./gradlew build
./gradlew test
```

On Windows, use `gradlew.bat` instead of `./gradlew`. To run with isolated sample data, use `./gradlew :app:run --args="--demo"` (or `gradlew.bat :app:run --args="--demo"` on Windows). The demo profile and its simulated bank sync are separate from your personal profile.
