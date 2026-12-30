package org.fintrax.app;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Properties;

import org.fintrax.store.ProfilePathIsolation;
import org.fintrax.store.ProfilePathResolver;

/** Refuses demo locations that can alias the conventional personal profile. */
final class DemoProfilePaths {
    private static final String STORAGE_PATH_KEY = "fintrax.storage.path";
    private static final String BACKUP_PATH_KEY = "fintrax.backup.path";

    private DemoProfilePaths() {
    }

    static void validate(Path userHome) {
        Path home = userHome.toAbsolutePath().normalize();
        Path demoRoot = home.resolve(".fintrax-demo");
        Path personalRoot = home.resolve(".fintrax");
        Path[] demoPaths = {demoRoot, demoRoot.resolve("fintrax.properties"),
                demoRoot.resolve("data"), demoRoot.resolve("backups")};
        Path[] personalPaths = {personalRoot.resolve("fintrax.properties"),
                personalRoot.resolve("backup.properties"), personalRoot.resolve("data"),
                personalRoot.resolve("backups")};
        try {
            if (Files.isSymbolicLink(personalRoot)) {
                throw new IllegalStateException("Personal profile root cannot be a symbolic link in demo mode: "
                        + personalRoot);
            }
            for (Path personalPath : personalPaths) {
                if (Files.isSymbolicLink(personalPath)) {
                    throw new IllegalStateException("Personal profile path cannot be a symbolic link in demo mode: "
                            + personalPath);
                }
            }
            for (Path personalDestination : configuredPersonalDestinations(home, personalRoot)) {
                if (ProfilePathIsolation.overlaps(personalDestination, demoRoot)) {
                    throw new IllegalStateException("Personal profile destination overlaps demo profile: "
                            + personalDestination);
                }
            }
            for (Path demoPath : demoPaths) {
                if (Files.isSymbolicLink(demoPath)) {
                    throw new IllegalStateException("Demo profile path cannot be a symbolic link: " + demoPath);
                }
                for (Path personalPath : personalPaths) {
                    if (Files.exists(demoPath, LinkOption.NOFOLLOW_LINKS)
                            && Files.exists(personalPath, LinkOption.NOFOLLOW_LINKS)
                            && Files.isSameFile(demoPath, personalPath)) {
                        throw new IllegalStateException("Demo profile path aliases personal data: " + demoPath);
                    }
                }
            }
        } catch (IOException | SecurityException exception) {
            throw new IllegalStateException("Cannot verify demo profile isolation", exception);
        }
    }

    private static List<Path> configuredPersonalDestinations(Path home, Path personalRoot) throws IOException {
        Properties current = readProperties(personalRoot.resolve("fintrax.properties"));
        Properties legacy = readProperties(personalRoot.resolve("backup.properties"));
        Path defaultStorage = personalRoot.resolve("data");
        Path defaultBackup = personalRoot.resolve("backups");
        Path storage = configuredPath(home, current.getProperty(STORAGE_PATH_KEY), defaultStorage);
        String backupValue = current.getProperty(BACKUP_PATH_KEY);
        if (backupValue == null || backupValue.isBlank()) {
            backupValue = legacy.getProperty("destination");
        }
        Path backup = configuredPath(home, backupValue, defaultBackup);
        return List.of(storage, backup);
    }

    private static Properties readProperties(Path file) throws IOException {
        Properties properties = new Properties();
        BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        } catch (NoSuchFileException exception) {
            return properties;
        }
        if (!attributes.isRegularFile()) {
            throw new IOException("Profile configuration is not a regular file: " + file);
        }
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Cannot parse profile configuration: " + file, exception);
        }
        return properties;
    }

    private static Path configuredPath(Path home, String value, Path defaultPath) throws IOException {
        if (value == null || value.isBlank()) {
            return defaultPath;
        }
        try {
            return ProfilePathResolver.resolve(home, value);
        } catch (RuntimeException exception) {
            throw new IOException("Cannot resolve configured personal profile path: " + value, exception);
        }
    }
}
