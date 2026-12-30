package org.fintrax.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.fintrax.store.FintraxProperties;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FintraxUIRelaunchTest {
    @TempDir
    Path tempDir;

    @Test
    void demoRelaunchDropsNormalProfileOverridesAndAddsOneShotFlag() {
        List<String> arguments = FintraxUI.demoRelaunchArguments(new String[]{
                "-Dfintrax.storage.path=/personal/data",
                "org.fintrax.app.FintraxApplication",
                "--spring.main.banner-mode=off",
                "--fintrax.config.path", "/personal/config.properties",
                "--fintrax.backup.path=/personal/backups",
        });

        assertEquals(List.of("org.fintrax.app.FintraxApplication", "--spring.main.banner-mode=off", "--demo"),
                arguments);
    }

    @Test
    void demoWindowTitleIsUnmistakable() {
        assertEquals("Fintrax — DEMO", FintraxUI.windowTitle(true));
        assertEquals("Fintrax", FintraxUI.windowTitle(false));
    }

    @Test
    void demoRelaunchRemovesProfilePathsInjectedThroughJvmOptionVariables() {
        assertEquals("-Xmx1g -Duser.home=/home/demo",
                FintraxUI.removeProfilePathJvmOptions(
                        "-Xmx1g -Dfintrax.storage.path=\"/personal profile/data\" -Duser.home=/home/demo"));
    }

    @Test
    void demoStartsBeforeNormalSessionExits() throws IOException {
        List<String> events = new ArrayList<>();
        FintraxProperties personalProfile = personalProfileAt(tempDir.resolve("personal-data"));

        FintraxUI.handoffToDemo(personalProfile, tempDir.resolve(".fintrax-demo"),
                () -> events.add("demo started"), () -> events.add("normal session exited"));

        assertEquals(List.of("demo started", "normal session exited"), events);
    }

    @Test
    void normalSessionStaysOpenIfDemoProcessCannotStart() throws IOException {
        List<String> events = new ArrayList<>();
        FintraxProperties personalProfile = personalProfileAt(tempDir.resolve("personal-data"));

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(personalProfile,
                tempDir.resolve(".fintrax-demo"),
                () -> { throw new IOException("launch failed"); }, () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }

    @Test
    void doesNotStartDemoWhenActivePersonalStorageOverlapsDemoProfile() throws IOException {
        List<String> events = new ArrayList<>();
        FintraxProperties personalProfile = personalProfileAt(tempDir.resolve(".fintrax-demo/data"));

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(personalProfile,
                tempDir.resolve(".fintrax-demo"),
                () -> events.add("demo started"), () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }

    @Test
    void doesNotStartDemoWhenActivePersonalBackupOverlapsDemoProfile() throws IOException {
        List<String> events = new ArrayList<>();
        Path demoRoot = tempDir.resolve(".fintrax-demo");
        FintraxProperties personalProfile = personalProfileWithBackupAt(tempDir.resolve("active-personal-data"),
                demoRoot.resolve("backups"));

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(personalProfile, demoRoot,
                () -> events.add("demo started"), () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }

    @Test
    void doesNotStartDemoWhenSavedPersonalStorageOverlapsDemoProfile() throws IOException {
        List<String> events = new ArrayList<>();
        FintraxProperties personalProfile = personalProfileAt(tempDir.resolve("active-personal-data"));
        personalProfile.saveStoragePath(tempDir.resolve(".fintrax-demo/data"));

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(personalProfile,
                tempDir.resolve(".fintrax-demo"),
                () -> events.add("demo started"), () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }

    @Test
    void doesNotStartDemoWhenSavedPersonalBackupOverlapsDemoProfile() throws IOException {
        List<String> events = new ArrayList<>();
        Path demoRoot = tempDir.resolve(".fintrax-demo");
        FintraxProperties personalProfile = personalProfileAt(tempDir.resolve("active-personal-data"));
        personalProfile.saveDestination(demoRoot.resolve("backups"));

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(personalProfile, demoRoot,
                () -> events.add("demo started"), () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }

    @Test
    void doesNotStartDemoWhenPersonalConfigFileOverlapsDemoProfile() throws IOException {
        List<String> events = new ArrayList<>();
        Path demoRoot = tempDir.resolve(".fintrax-demo");
        FintraxProperties personalProfile = personalProfileWithConfigAt(
                demoRoot.resolve("fintrax.properties"), tempDir.resolve("personal-data"));

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(personalProfile, demoRoot,
                () -> events.add("demo started"), () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }

    private FintraxProperties personalProfileAt(Path storagePath) throws IOException {
        return personalProfileWithConfigAt(tempDir.resolve("custom-profile-config/fintrax.properties"), storagePath,
                tempDir.resolve("personal-backups"));
    }

    private FintraxProperties personalProfileWithBackupAt(Path storagePath, Path backupPath) throws IOException {
        return personalProfileWithConfigAt(tempDir.resolve("custom-profile-config/fintrax.properties"), storagePath,
                backupPath);
    }

    private FintraxProperties personalProfileWithConfigAt(Path propertiesFile, Path storagePath) throws IOException {
        return personalProfileWithConfigAt(propertiesFile, storagePath, tempDir.resolve("personal-backups"));
    }

    private FintraxProperties personalProfileWithConfigAt(Path propertiesFile, Path storagePath, Path backupPath)
            throws IOException {
        Files.createDirectories(propertiesFile.getParent());
        Properties properties = new Properties();
        properties.setProperty("fintrax.storage.path", storagePath.toString());
        properties.setProperty("fintrax.backup.path", backupPath.toString());
        try (OutputStream output = Files.newOutputStream(propertiesFile)) {
            properties.store(output, null);
        }
        return new FintraxProperties(propertiesFile, null, null);
    }
}
