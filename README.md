# Fintrax

Fintrax is a desktop personal-finance application for 
- syncing banking data with a bank account
- import and export banking data
- organizing transactions with automatic categorization and labeling 

## End-user installation and updates

Download the latest release from [GitHub Releases](https://github.com/markusblock/fintrax/releases/latest). Choose the package matching your operating system and processor: Windows x64, macOS x64 (Intel), macOS arm64 (Apple silicon), or Linux x64. Packages include Java 21; no source checkout, JDK, or Gradle installation is needed.

All packages are unsigned and are not notarized. Your operating system may warn that the publisher is unknown or the download cannot be verified. Only continue if you downloaded the package from the Fintrax GitHub Releases page and trust its source. Fintrax does not currently publish a separate signature or checksum.

### Windows x64

1. Download `fintrax-VERSION-windows-x64.exe` from [GitHub Releases](https://github.com/markusblock/fintrax/releases/latest) and run it. The installer creates a Start menu entry and desktop shortcut for the current Windows user.
2. If SmartScreen says **Windows protected your PC**, verify the download source, select **More info**, then **Run anyway** if you choose to continue.
3. Start Fintrax from the Start menu or desktop shortcut.

To update manually, close Fintrax, download the newest EXE, and run it. The installer upgrades the existing per-user installation. To uninstall, use **Settings → Apps → Installed apps**. Neither update nor uninstall removes Fintrax data or backups.

### macOS x64 and arm64

1. Download `fintrax-VERSION-macos-x64.dmg` for Intel Macs or `fintrax-VERSION-macos-arm64.dmg` for Apple silicon from [GitHub Releases](https://github.com/markusblock/fintrax/releases/latest).
2. Open the DMG and drag `Fintrax.app` to **Applications**.
3. On first launch, macOS may say the app is from an unidentified developer. If you trust the release download, Control-click `Fintrax.app`, choose **Open**, then confirm **Open** in the prompt.

To update manually, quit Fintrax, open the newest matching DMG, and drag its app into **Applications**, choosing **Replace** when prompted. To uninstall, move `Fintrax.app` from Applications to Trash. Installing, replacing, or removing the app does not move or delete your data or backups.

### Linux x64

1. Download `fintrax-VERSION-linux-x64.AppImage` from [GitHub Releases](https://github.com/markusblock/fintrax/releases/latest).
2. Make it executable and start it:

   ```sh
   chmod +x fintrax-VERSION-linux-x64.AppImage
   ./fintrax-VERSION-linux-x64.AppImage
   ```

   Your file manager may ask you to confirm that the downloaded app is trusted. AppImage launch may require your distribution's FUSE 2 compatibility package.

To update manually, close Fintrax, download the newest AppImage, and replace the old file. To uninstall, close Fintrax and delete the AppImage file. AppImages do not install into a system package manager; changing or removing the file does not affect your data or backups.

Fintrax keeps its per-user data and backups outside the application installation: by default, database data is in `~/.fintrax/data`, backups are in `~/.fintrax/backups`, and configuration is in `~/.fintrax/fintrax.properties` (on Windows, `~` means your user profile). Installing, updating, and uninstalling Fintrax does not move or delete these paths.

## Requirements

The following requirements apply to building Fintrax from source:

- Java Development Kit (JDK) 21
- A desktop environment to run the JavaFX application

Gradle is included through the wrapper; no separate Gradle installation is needed.

## Get started

Clone the repository and move into the project directory:

```sh
git clone https://github.com/markusblock/fintrax.git
cd fintrax
```

Start the application on macOS or Linux:

```sh
./gradlew :app:run
```

On Windows, run `gradlew.bat :app:run` instead.

Start the isolated demo profile on macOS or Linux:

```sh
./gradlew :app:run --args="--demo"
```

Demo data, configuration, and backups use `~/.fintrax-demo`; the regular profile remains unchanged.

## Database storage

By default, Fintrax stores its database in `~/.fintrax/data` (`~` is your user home directory; for example, `~/` on macOS/Linux and `%USERPROFILE%` on Windows).

To use a different directory, pass `fintrax.storage.path` as an application argument:

```sh
./gradlew :app:run --args="--fintrax.storage.path=$HOME/.fintrax/data-empty"
```

On Windows:

```bat
gradlew.bat :app:run --args="--fintrax.storage.path=%USERPROFILE%\.fintrax\data-empty"
```

Fintrax creates the directory if it does not exist. Using a different path keeps the default database unchanged and starts with a separate, empty database.

Fintrax keeps the active storage directory in `~/.fintrax/fintrax.properties`, outside the database. Change it in **Settings → Data**; restart Fintrax for the new path to take effect. The `fintrax.storage.path` application argument overrides the configured path for that launch.

## Backups and recovery

Fintrax automatically maintains Eclipse Store backups under `~/.fintrax/backups` by default. Configure another location in Settings; use another disk or storage location to protect against disk failure. See [Local data backups and recovery](docs/backup-recovery.md) for restore instructions and verification steps.

The same external `~/.fintrax/fintrax.properties` file stores both `fintrax.storage.path` and `fintrax.backup.path`; neither path is kept in the Eclipse Store data model.

## Build and test

Build the project and run its tests:

```sh
./gradlew build
```

On Linux without a graphical display, run the build with Xvfb:

```sh
xvfb-run ./gradlew build
```

## Continuous integration

GitHub Actions runs build and tests, then Sonar analysis, as separate steps for pushes to `main` and pull requests from this repository. The separate step timings make build/test time distinguishable from analysis time. Pull requests from forks run the build and tests only because they cannot access the Sonar token.

Sonar analysis generates the aggregated JaCoCo coverage report and may run its prerequisite test tasks when their outputs are missing or stale. It runs under Xvfb for that reason.

The release workflow also builds and smoke-tests each native package on pull requests and semantic version tags. It publishes a GitHub Release only for `vMAJOR.MINOR.PATCH` tags and only after every target build and smoke test succeeds.
