package org.fintrax.service;

import org.fintrax.store.FintraxProperties;

import org.fintrax.model.AppSetting;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsServiceTest {
    @TempDir
    private Path tempDir;
    private InMemoryPersistence persistence;

    private FintraxProperties fintraxProperties;

    private SettingsService settings;

    @BeforeEach
    void setUp() {
        Path storagePath = tempDir.resolve("data");

        persistence = new InMemoryPersistence();

        fintraxProperties = new FintraxProperties(tempDir.resolve("fintrax.properties"),
                storagePath.toString(), tempDir.resolve("backups").toString());

        settings = new SettingsService(persistence, fintraxProperties);
    }

    @Test
    void savesAndReadsSupportedPreferences() {
        settings.saveLanguage("de");

        settings.saveTheme("dark");

        assertEquals("de", settings.getLanguage());

        assertEquals("dark", settings.getTheme());
    }

    @Test
    void invalidOrMissingPreferencesUseDefaults() {
        persistence.root().getSettings().put("language", new AppSetting("language", "fr"));

        persistence.root().getSettings().put("theme", new AppSetting("theme", "solarized"));

        assertEquals("de", settings.getLanguage());

        assertEquals(SettingsService.DEFAULT_THEME, settings.getTheme());
    }

    @Test
    void keepsEnglishAvailableAsAnExplicitPreference() {
        settings.saveLanguage("en");

        assertEquals("en", settings.getLanguage());
    }
}
