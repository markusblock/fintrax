package org.fintrax.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DemoProfilePathsTest {
    @TempDir
    Path home;

    @Test
    void rejectsDanglingPersonalRootSymlinkToDemoRoot() throws IOException {
        Path personalRoot = home.resolve(".fintrax");
        Path demoRoot = home.resolve(".fintrax-demo");
        createSymbolicLink(personalRoot, demoRoot);

        assertThrows(IllegalStateException.class, () -> DemoProfilePaths.validate(home));
    }

    @Test
    void rejectsDanglingPersonalDataSymlinkToDemoData() throws IOException {
        Path personalData = home.resolve(".fintrax/data");
        Files.createDirectories(personalData.getParent());
        createSymbolicLink(personalData, home.resolve(".fintrax-demo/data"));

        assertThrows(IllegalStateException.class, () -> DemoProfilePaths.validate(home));
    }

    @Test
    void rejectsPersonalStorageConfiguredInsideDemoProfile() throws IOException {
        Path personalConfig = home.resolve(".fintrax/fintrax.properties");
        writeProperties(personalConfig, "fintrax.storage.path", home.resolve(".fintrax-demo/data"));

        assertThrows(IllegalStateException.class, () -> DemoProfilePaths.validate(home));
    }

    @Test
    void rejectsLegacyPersonalBackupConfiguredInsideDemoProfile() throws IOException {
        Path legacyConfig = home.resolve(".fintrax/backup.properties");
        writeProperties(legacyConfig, "destination", home.resolve(".fintrax-demo/backups"));

        assertThrows(IllegalStateException.class, () -> DemoProfilePaths.validate(home));
    }

    private static void writeProperties(Path file, String key, Path value) throws IOException {
        Files.createDirectories(file.getParent());
        Properties properties = new Properties();
        properties.setProperty(key, value.toString());
        try (var output = Files.newOutputStream(file)) {
            properties.store(output, null);
        }
    }

    private static void createSymbolicLink(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | SecurityException exception) {
            assumeTrue(false, "Symbolic links are not supported: " + exception.getMessage());
        } catch (IOException exception) {
            assumeTrue(false, "Cannot create symbolic links: " + exception.getMessage());
        }
    }
}
