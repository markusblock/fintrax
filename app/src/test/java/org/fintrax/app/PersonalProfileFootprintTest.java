package org.fintrax.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonalProfileFootprintTest {
    @TempDir
    Path home;

    @Test
    void noPersonalPathsMeansFirstRun() throws IOException {
        assertNull(find(new String[0], Map.of(), Map.of()));
    }

    @Test
    void existingEmptyCurrentOrLegacyConfigurationCounts() throws IOException {
        Path currentConfig = home.resolve(".fintrax/fintrax.properties");
        Files.createDirectories(currentConfig.getParent());
        Files.createFile(currentConfig);
        assertEquals(currentConfig, find(new String[0], Map.of(), Map.of()).path());

        Files.delete(currentConfig);
        Path legacyConfig = home.resolve(".fintrax/backup.properties");
        Files.createFile(legacyConfig);
        assertEquals(legacyConfig, find(new String[0], Map.of(), Map.of()).path());
    }

    @Test
    void existingDefaultStoreOrBackupCountsEvenWhenEmpty() throws IOException {
        Path storage = home.resolve(".fintrax/data");
        Files.createDirectories(storage);
        assertEquals(storage, find(new String[0], Map.of(), Map.of()).path());

        Files.delete(storage);
        Path backup = home.resolve(".fintrax/backups");
        Files.createDirectories(backup);
        assertEquals(backup, find(new String[0], Map.of(), Map.of()).path());
    }

    @Test
    void detectsExplicitAndEnvironmentConfiguredStoreAndBackupLocations() throws IOException {
        Path configuredStore = home.resolve("external-store");
        Files.createDirectories(configuredStore);
        assertEquals(configuredStore, find(new String[]{"--fintrax.storage.path=" + configuredStore},
                Map.of(), Map.of()).path());

        Files.delete(configuredStore);
        Path configuredBackup = home.resolve("external-backups");
        Files.createDirectories(configuredBackup);
        assertEquals(configuredBackup, find(new String[0], Map.of(),
                Map.of("FINTRAX_BACKUP_PATH", configuredBackup.toString())).path());
    }

    @Test
    void existingConfiguredCurrentFileAndConfiguredLegacyFileCount() throws IOException {
        Path customConfig = home.resolve("custom.properties");
        Files.createFile(customConfig);
        assertEquals(customConfig, find(new String[]{"--fintrax.config.path", customConfig.toString()},
                Map.of(), Map.of()).path());

        Files.delete(customConfig);
        Path legacyConfig = home.resolve("alternate/backup.properties");
        Files.createDirectories(legacyConfig.getParent());
        Files.createFile(legacyConfig);
        assertEquals(legacyConfig, find(new String[]{"--fintrax.config.path="
                + legacyConfig.resolveSibling("fintrax.properties")}, Map.of(), Map.of()).path());
    }

    @Test
    void demoProfilePathsAreNotPersonalFootprints() throws IOException {
        Files.createDirectories(home.resolve(".fintrax-demo/data"));

        assertNull(find(new String[0], Map.of(), Map.of()));
    }

    @Test
    void invalidConfiguredPathFailsClosed() {
        assertThrows(InvalidPathException.class,
                () -> find(new String[]{"--fintrax.storage.path=\0"}, Map.of(), Map.of()));
    }

    @Test
    void profileChoiceOnlyAddsOneShotDemoArgument() throws IOException {
        String[] regularArguments = {"--spring.main.banner-mode=off"};

        assertEquals("--spring.main.banner-mode=off",
                FintraxApplication.applyStartupChoice(regularArguments,
                        StartupProfileChoice.Selection.PERSONAL)[0]);
        assertEquals("--demo", FintraxApplication.applyStartupChoice(regularArguments,
                StartupProfileChoice.Selection.DEMO)[1]);
        assertNull(FintraxApplication.applyStartupChoice(regularArguments,
                StartupProfileChoice.Selection.CANCEL));
        assertNull(find(new String[0], Map.of(), Map.of()));
    }

    @Test
    void startupShowsChoiceBeforeAnyProfileIsInitializedAndCancelKeepsProfilesAbsent() {
        String previousUserHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try {
            Path personalProfile = home.resolve(".fintrax");
            Path demoProfile = home.resolve(".fintrax-demo");
            List<String> errors = new java.util.ArrayList<>();

            String[] arguments = FintraxApplication.resolveStartupArguments(new String[0], errors::add, () -> {
                assertFalse(Files.exists(personalProfile));
                assertFalse(Files.exists(demoProfile));
                return StartupProfileChoice.Selection.CANCEL;
            });

            assertNull(arguments);
            assertTrue(errors.isEmpty());
            assertFalse(Files.exists(personalProfile));
            assertFalse(Files.exists(demoProfile));
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
        }
    }

    @Test
    void personalFootprintRoutesDirectlyToNormalAndDemoChoiceIsNotRemembered() {
        String[] regularArguments = {"--spring.main.banner-mode=off"};

        assertEquals("--spring.main.banner-mode=off", FintraxApplication.routeStartupArguments(
                regularArguments, true, StartupProfileChoice.Selection.DEMO)[0]);
        assertEquals("--demo", FintraxApplication.routeStartupArguments(
                regularArguments, false, StartupProfileChoice.Selection.DEMO)[1]);
        assertEquals("--fintrax.demo=false", FintraxSpringBootstrap.prepareArguments(regularArguments)[1]);
    }

    @Test
    void followingRegularLaunchReturnsToNormalAfterOneShotDemoSelection() {
        String[] regularArguments = {"--spring.main.banner-mode=off"};
        String[] demoArguments = FintraxApplication.routeStartupArguments(
                regularArguments, false, StartupProfileChoice.Selection.DEMO);
        String[] nextRegularLaunch = FintraxApplication.routeStartupArguments(
                regularArguments, true, null);

        assertEquals("--demo", demoArguments[1]);
        assertEquals("--spring.main.banner-mode=off", nextRegularLaunch[0]);
        assertEquals("--fintrax.demo=false", FintraxSpringBootstrap.prepareArguments(nextRegularLaunch)[1]);
    }

    @Test
    void explicitDemoLaunchFailsClosedWhenPersonalFootprintCannotBeChecked() {
        String previousUserHome = System.getProperty("user.home");
        String previousStoragePath = System.getProperty("fintrax.storage.path");
        System.setProperty("user.home", home.toString());
        System.setProperty("fintrax.storage.path", "\0");
        try {
            List<String> errors = new ArrayList<>();
            assertNull(FintraxApplication.resolveStartupArguments(new String[]{"--demo"}, errors::add));
            assertEquals(1, errors.size());
            assertFalse(errors.get(0).isBlank());
        } finally {
            restoreProperty("user.home", previousUserHome);
            restoreProperty("fintrax.storage.path", previousStoragePath);
        }
    }

    @Test
    void explicitDemoLaunchChecksFootprintWithoutRedirectingToPersonalProfile() throws IOException {
        String previousUserHome = System.getProperty("user.home");
        Path personalConfig = home.resolve(".fintrax/fintrax.properties");
        Files.createDirectories(personalConfig.getParent());
        Files.createFile(personalConfig);
        System.setProperty("user.home", home.toString());
        try {
            assertArrayEquals(new String[]{"--demo"},
                    FintraxApplication.resolveStartupArguments(new String[]{"--demo"}, ignored -> { }));
        } finally {
            restoreProperty("user.home", previousUserHome);
        }
    }

    private static void restoreProperty(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private PersonalProfileFootprint.Footprint find(String[] args, Map<String, String> properties,
                                                      Map<String, String> environment) throws IOException {
        PersonalProfileFootprint.Footprint footprint = PersonalProfileFootprint.find(
                home, args, properties, environment);
        if (footprint != null) {
            assertNotNull(footprint.path());
        }
        return footprint;
    }
}
