package org.fintrax.service;

import org.fintrax.model.Category;
import org.fintrax.store.StoreManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CategoryServiceIntegrationTest {
    @TempDir
    Path tempDir;

    @Test
    void createdCategorySurvivesStorageRestart() {
        Path storagePath = tempDir.resolve("storage");
        StoreManager initialStore = new StoreManager(storagePath);
        ProductionPersistence initialPersistence = new ProductionPersistence(initialStore);
        Long categoryId;
        try {
            ActivityLogger activityLogger = new ActivityLogger(initialPersistence);
            CategoryService categoryService = new CategoryService(initialPersistence, activityLogger);
            Category category = categoryService.createCategory("Food", null, "initial comment");
            categoryService.updateCategory(category.getId(), "Groceries", "persisted category");
            categoryId = category.getId();
        } finally {
            initialPersistence.shutdown();
        }

        StoreManager reopenedStore = new StoreManager(storagePath);
        ProductionPersistence reopenedPersistence = new ProductionPersistence(reopenedStore);
        try {
            Category restored = reopenedPersistence.findCategory(categoryId);

            assertNotNull(restored);
            assertEquals("Groceries", restored.getName());
            assertEquals("persisted category", restored.getComment());
        } finally {
            reopenedPersistence.shutdown();
        }
    }
}
