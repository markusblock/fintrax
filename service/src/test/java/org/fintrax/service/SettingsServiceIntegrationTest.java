package org.fintrax.service;

import org.fintrax.store.FintraxProperties;
import org.fintrax.store.StoreManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsServiceIntegrationTest {
    @TempDir
    Path tempDir;

    @Test
    void savedPreferencesSurviveStoreRestart() {
        Path storagePath = tempDir.resolve("data");
        FintraxProperties properties = new FintraxProperties(tempDir.resolve("fintrax.properties"),
                storagePath.toString(), tempDir.resolve("backups").toString());

        StoreManager initialStore = new StoreManager(storagePath);
        ProductionPersistence initialPersistence = new ProductionPersistence(initialStore);
        try {
            SettingsService settings = new SettingsService(initialPersistence, properties);
            settings.saveLanguage("de");
            settings.saveTheme("dark");
            settings.saveSettingValue("transaction.columns", "purpose=false");
        } finally {
            initialPersistence.shutdown();
        }

        StoreManager reopenedStore = new StoreManager(storagePath);
        ProductionPersistence reopenedPersistence = new ProductionPersistence(reopenedStore);
        try {
            SettingsService reopenedSettings = new SettingsService(reopenedPersistence, properties);
            assertEquals("de", reopenedSettings.getLanguage());
            assertEquals("dark", reopenedSettings.getTheme());
            assertEquals("purpose=false", reopenedSettings.getSettingValue("transaction.columns"));
        } finally {
            reopenedPersistence.shutdown();
        }
    }
}
