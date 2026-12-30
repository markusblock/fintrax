package org.fintrax.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.fintrax.store.FintraxProperties;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FintraxUIRelaunchTest {
    @TempDir
    Path tempDir;

    @Test
    void demoRelaunchDropsNormalProfileOverridesAndAddsOneShotFlag() {
        List<String> arguments = FintraxUI.demoRelaunchArguments(new String[]{
                "-Dfintrax.config.path=/personal/config.properties",
                "-Dfintrax.storage.path=/personal/data",
                "-Dfintrax.backup.path=/personal/backups",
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
                        "-Xmx1g -Dfintrax.config.path=/personal/config.properties "
                                + "-Dfintrax.storage.path=\"/personal profile/data\" "
                                + "-Dfintrax.backup.path=/personal/backups -Duser.home=/home/demo"));
    }

    @Test
    void demoRelaunchRemovesPathOverridesFromAllInheritedEnvironmentVariables() {
        Map<String, String> environment = new HashMap<>();
        environment.put("FINTRAX_CONFIG_PATH", "/personal/config.properties");
        environment.put("FINTRAX_STORAGE_PATH", "/personal/data");
        environment.put("FINTRAX_BACKUP_PATH", "/personal/backups");
        environment.put("JAVA_TOOL_OPTIONS", "-Xmx1g -Dfintrax.config.path=/personal/config.properties");
        environment.put("JDK_JAVA_OPTIONS", "-Dfintrax.storage.path=/personal/data -Duser.home=/home/demo");
        environment.put("_JAVA_OPTIONS", "-Dfintrax.backup.path='/personal backups'");

        FintraxUI.sanitizeDemoEnvironment(environment);

        assertEquals("-Xmx1g", environment.get("JAVA_TOOL_OPTIONS"));
        assertEquals("-Duser.home=/home/demo", environment.get("JDK_JAVA_OPTIONS"));
        assertFalse(environment.containsKey("_JAVA_OPTIONS"));
        assertFalse(environment.containsKey("FINTRAX_CONFIG_PATH"));
        assertFalse(environment.containsKey("FINTRAX_STORAGE_PATH"));
        assertFalse(environment.containsKey("FINTRAX_BACKUP_PATH"));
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
