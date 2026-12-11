package org.fintrax.service;

import org.fintrax.service.ProductionPersistence;

import org.fintrax.store.FintraxProperties;

import org.fintrax.store.StoreManager;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.ProductionPersistence;

import org.fintrax.model.AppSetting;

import org.junit.jupiter.api.AfterEach;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import java.nio.file.Path;

import java.util.Comparator;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsServiceTest {
    private Path tempDir;

    private StoreManager storeManager;
        private PersistenceService persistence;

    private FintraxProperties fintraxProperties;

    private SettingsService settings;

    @BeforeEach
    void setUp() throws Exception {
        tempDir = Files.createTempDirectory("fintrax-settings-test");
        Path storagePath = tempDir.resolve("data");

        storeManager = new StoreManager(storagePath);
        persistence = new ProductionPersistence(storeManager);
        persistence = new ProductionPersistence(storeManager);

        fintraxProperties = new FintraxProperties(tempDir.resolve("fintrax.properties"),
                storagePath.toString(), tempDir.resolve("backups").toString());

        settings = new SettingsService(persistence, fintraxProperties);
    }

    @AfterEach
    void tearDown() throws Exception {
        storeManager.shutdown();
        Files.walk(tempDir).sorted(Comparator.reverseOrder()).forEach(path -> {
            try {
                Files.delete(path);
            } catch (Exception ignored) {
            }
        });
    }

    @Test
    void savesAndReadsSupportedPreferences() {
        settings.saveLanguage("de");

        settings.saveTheme("dark");

        assertEquals("de", settings.getLanguage());

        assertEquals("dark", settings.getTheme());
    }

    @Test
    void savedPreferencesSurviveStoreRestart() {
        settings.saveLanguage("de");

        settings.saveTheme("dark");

        settings.saveSettingValue("transaction.columns", "purpose=false");

        storeManager.shutdown();

        storeManager = new StoreManager(tempDir.resolve("data"));
        persistence = new ProductionPersistence(storeManager);

        settings = new SettingsService(persistence, fintraxProperties);

        assertEquals("de", settings.getLanguage());

        assertEquals("dark", settings.getTheme());

        assertEquals("purpose=false", settings.getSettingValue("transaction.columns"));
    }

    @Test
    void invalidOrMissingPreferencesUseDefaults() {
        persistence.root().getSettings().put("language", new AppSetting("language", "fr"));

        persistence.root().getSettings().put("theme", new AppSetting("theme", "solarized"));

        assertEquals(SettingsService.DEFAULT_LANGUAGE, settings.getLanguage());

        assertEquals(SettingsService.DEFAULT_THEME, settings.getTheme());
    }
}
