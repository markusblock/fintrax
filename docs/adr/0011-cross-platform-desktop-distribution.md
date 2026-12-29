# Cross-platform desktop distribution

Status: accepted

Fintrax will distribute self-contained Java 21 desktop packages through GitHub Releases triggered by semantic version tags. Windows x64 uses an unsigned EXE installer, macOS x64 and arm64 each use an unsigned DMG, and Linux x64 uses an unsigned AppImage built from the Linux application image. This platform-specific distribution avoids requiring a source checkout or local JDK; AppImage avoids choosing one Linux package manager. The first release has no in-app updater, and install, upgrade, and uninstall must leave existing per-user data and backups untouched.

## Consequences

- Package asset names and GitHub Release versions retain the tag's semantic version.
- macOS `jpackage` rejects app versions whose major component is zero. For `0.MINOR.PATCH` tags, macOS bundle metadata uses `1.MINOR.PATCH`; the release asset name remains `0.MINOR.PATCH`.
