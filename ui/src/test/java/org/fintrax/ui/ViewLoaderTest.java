package org.fintrax.ui;

import javafx.scene.Parent;
import org.fintrax.service.InMemoryPersistence;
import org.fintrax.service.PersistenceService;
import org.fintrax.store.StoreManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewLoaderTest extends AbstractUITest {
    private static final String[] SUPPORTED_VIEWS = {
            "main", "bankAccounts", "transactions", "classifications", "rules",
            "activityLog", "settings", "addAccountDialog", "editAccountDialog"
    };

    @Test
    void uiTestContextDoesNotInitializeEclipseStore() {
        assertInstanceOf(InMemoryPersistence.class, applicationContext.getBean(PersistenceService.class));
        assertTrue(applicationContext.getBeansOfType(StoreManager.class).isEmpty());
    }

    @Test
    void loadsEveryViewWithSpringPrototypeController() throws Exception {
        ViewLoader viewLoader = applicationContext.getBean(ViewLoader.class);

        for (String view : SUPPORTED_VIEWS) {
            Parent firstRoot = viewLoader.load(view);
            Object firstController = controllerFor(firstRoot);
            Object secondController = controllerFor(viewLoader.load(view));

            assertNotNull(firstController, view);
            assertNotSame(firstController, secondController, view);
            assertNotSame(firstController, applicationContext.getBean(firstController.getClass()), view);
        }
    }

    @Test
    void loadsSettingsWhenThreadContextClassLoaderIsNull() throws Exception {
        ViewLoader viewLoader = applicationContext.getBean(ViewLoader.class);
        // Initialize JavaFX's FXML loader before simulating a missing thread context classloader.
        viewLoader.load("settings");
        ClassLoader originalClassLoader = Thread.currentThread().getContextClassLoader();

        try {
            Thread.currentThread().setContextClassLoader(null);

            Parent settingsRoot = viewLoader.load("settings");

            assertNotNull(settingsRoot);
            assertNotNull(controllerFor(settingsRoot));
        } finally {
            Thread.currentThread().setContextClassLoader(originalClassLoader);
        }
    }

    private Object controllerFor(Parent root) {
        return root.getProperties().values().stream()
                .filter(value -> value.getClass().getPackageName().equals("org.fintrax.ui.controller"))
                .findFirst()
                .orElseThrow();
    }
}
