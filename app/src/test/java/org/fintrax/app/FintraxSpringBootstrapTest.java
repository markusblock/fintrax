package org.fintrax.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.eclipse.store.storage.exceptions.StorageException;
import org.fintrax.fintx.BankingProtocol;
import org.fintrax.fintx.DemoBankingProtocol;
import org.fintrax.fintx.PinStorage;
import org.fintrax.service.AccountService;
import org.fintrax.service.ActivityLogger;
import org.fintrax.service.CategoryService;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.hibiscus.HibiscusXmlImporter;
import org.fintrax.service.LabelService;
import org.fintrax.service.ResetService;
import org.fintrax.service.RuleEngine;
import org.fintrax.service.RuleService;
import org.fintrax.service.SettingsService;
import org.fintrax.service.DemoProfileService;
import org.fintrax.service.SyncService;
import org.fintrax.service.TransactionService;
import org.fintrax.store.FintraxProperties;
import org.fintrax.store.ResetGroup;
import org.fintrax.store.StorageAlreadyInUseException;
import org.fintrax.store.StoreManager;
import org.fintrax.ui.ViewLoader;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.EnumSet;
import java.util.List;

class FintraxSpringBootstrapTest {
    @TempDir
    Path tempDir;

    @Test
    void startsNonWebContext() {
        try (ConfigurableApplicationContext context = startContext()) {
            assertNotNull(context);
            assertTrue(context.isActive());
            assertFalse(context instanceof WebServerApplicationContext);
            assertFalse(context.getEnvironment().containsProperty("server.port"));
        }
    }

    @Test
    void resolvesDemoPathsUnderDedicatedHomeDirectory() {
        String previousUserHome = System.getProperty("user.home");
        System.setProperty("user.home", tempDir.toString());
        try {
            String[] prepared = FintraxSpringBootstrap.prepareArguments("--demo", "--spring.main.banner-mode=off");

            assertArrayEquals(new String[]{"--spring.main.banner-mode=off", "--fintrax.demo=true",
                    "--fintrax.config.path=" + tempDir.resolve(".fintrax-demo/fintrax.properties"),
                    "--fintrax.storage.path=" + tempDir.resolve(".fintrax-demo/data"),
                    "--fintrax.backup.path=" + tempDir.resolve(".fintrax-demo/backups")}, prepared);
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
        }
    }

    @Test
    void keepsDemoModeDisabledForRegularLaunches() {
        String[] prepared = FintraxSpringBootstrap.prepareArguments("--spring.main.banner-mode=off");

        assertArrayEquals(new String[]{"--spring.main.banner-mode=off", "--fintrax.demo=false"}, prepared);
    }

    @Test
    void rejectsPathOverridesWhenDemoModeIsRequested() {
        for (String option : List.of("fintrax.config.path", "fintrax.storage.path", "fintrax.backup.path")) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> FintraxSpringBootstrap.prepareArguments("--demo", "--" + option + "=/tmp/path"));

            assertTrue(exception.getMessage().contains("--" + option));
        }
    }

    @Test
    void requiresDemoFlagToActivateInternalDemoProperty() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> FintraxSpringBootstrap.prepareArguments("--fintrax.demo=true"));

        assertTrue(exception.getMessage().contains("Use --demo"));
        assertThrows(IllegalArgumentException.class,
                () -> FintraxSpringBootstrap.prepareArguments("--demo", "--fintrax.demo=false"));
    }

    @Test
    void closeIsDeterministic() {
        ConfigurableApplicationContext context = startContext();
        StoreManager storeManager = context.getBean(StoreManager.class);

        context.close();

        assertFalse(context.isActive());
        assertTrue(storeManager.isShutdown());
    }

    @Test
    void registersCompleteApplicationGraph() {
        try (ConfigurableApplicationContext context = startContext()) {
            assertNotNull(context.getBean(StoreManager.class));
            assertNotNull(context.getBean(PersistenceService.class));
            assertNotNull(context.getBean(PinStorage.class));
            assertNotNull(context.getBean(BankingProtocol.class));
            assertNotNull(context.getBean(ActivityLogger.class));
            assertNotNull(context.getBean(AccountService.class));
            assertNotNull(context.getBean(TransactionService.class));
            assertNotNull(context.getBean(CategoryService.class));
            assertNotNull(context.getBean(LabelService.class));
            assertNotNull(context.getBean(RuleEngine.class));
            assertNotNull(context.getBean(RuleService.class));
            assertNotNull(context.getBean(SyncService.class));
            assertNotNull(context.getBean(HibiscusXmlImporter.class));
            assertNotNull(context.getBean(SettingsService.class));
            assertNotNull(context.getBean(ResetService.class));
            assertNotNull(context.getBean(ViewLoader.class));
        }
    }

    @Test
    void startsActiveStoreWhenBackupDestinationIsUnavailable() {
        Path storagePath = tempDir.resolve("unavailable-data");
        try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start(FintraxSpringBootstrap.class,
                "--spring.main.banner-mode=off",
                "--fintrax.storage.path=" + storagePath,
                "--fintrax.backup.path=" + storagePath.resolve("backups"),
                "--fintrax.config.path=" + tempDir.resolve("unavailable-fintrax.properties"))) {
            assertFalse(context.getBean(FintraxProperties.class).isAvailable());
            assertNotNull(context.getBean(StoreManager.class).getRoot());
        }
    }

    @Test
    void startsInitializedDemoProfileWithOfflineBankingProtocol() {
        String previousUserHome = System.getProperty("user.home");
        System.setProperty("user.home", tempDir.toString());
        try {
            try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start(
                    "--demo", "--spring.main.banner-mode=off")) {
                assertTrue(context.getBean(FintraxProperties.class).isDemoMode());
                assertTrue(context.getBean(BankingProtocol.class) instanceof DemoBankingProtocol);
                assertEquals(2, context.getBean(PersistenceService.class).root().getAccounts().size());
                assertTrue(context.getBean(PersistenceService.class).root().getDemoProfileState().isInitialized());
                assertTrue(context.getBean(DemoProfileService.class).isDemoMode());
            }
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
        }
    }

    @Test
    void demoLaunchAndResetLeavePersonalProfileSentinelsUntouched() throws Exception {
        String previousUserHome = System.getProperty("user.home");
        System.setProperty("user.home", tempDir.toString());
        Path personalRoot = tempDir.resolve(".fintrax");
        Path personalConfig = personalRoot.resolve("fintrax.properties");
        Path personalData = personalRoot.resolve("data/personal-sentinel");
        Path personalBackup = personalRoot.resolve("backups/personal-sentinel");
        Files.createDirectories(personalData.getParent());
        Files.createDirectories(personalBackup.getParent());
        Files.writeString(personalConfig, "personal profile sentinel\n");
        Files.writeString(personalData, "personal data sentinel\n");
        Files.writeString(personalBackup, "personal backup sentinel\n");
        try {
            try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start(
                    "--demo", "--spring.main.banner-mode=off")) {
                assertTrue(context.getBean(FintraxProperties.class).storagePath()
                        .startsWith(tempDir.resolve(".fintrax-demo")));
                context.getBean(ResetService.class).reset(EnumSet.allOf(ResetGroup.class));
            }

            assertEquals("personal profile sentinel\n", Files.readString(personalConfig));
            assertEquals("personal data sentinel\n", Files.readString(personalData));
            assertEquals("personal backup sentinel\n", Files.readString(personalBackup));
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
        }
    }

    @Test
    void keepsDemoBankAccountsAfterRestart() {
        String previousUserHome = System.getProperty("user.home");
        System.setProperty("user.home", tempDir.toString());
        try {
            List<Long> accountIds;
            try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start(
                    "--demo", "--spring.main.banner-mode=off")) {
                PersistenceService persistence = context.getBean(PersistenceService.class);
                accountIds = persistence.root().getAccounts().stream()
                        .map(account -> account.getId()).toList();
                context.getBean(SyncService.class).syncAccount(accountIds.getFirst(), null);
                assertEquals(accountIds.size(), persistence.root().getAccounts().size());
            }

            try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start(
                    "--demo", "--spring.main.banner-mode=off")) {
                PersistenceService persistence = context.getBean(PersistenceService.class);
                assertEquals(accountIds, persistence.root().getAccounts().stream()
                        .map(account -> account.getId()).toList());
                assertTrue(persistence.root().getTransactions().stream()
                        .anyMatch(transaction -> accountIds.contains(transaction.getAccountId())));
            }
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
        }
    }

    private ConfigurableApplicationContext startContext() {
        return FintraxSpringBootstrap.start(
                "--spring.main.banner-mode=off",
                "--fintrax.storage.path=" + tempDir.resolve("data"),
                "--fintrax.backup.path=" + tempDir.resolve("backups"),
                "--fintrax.config.path=" + tempDir.resolve("fintrax.properties"));
    }

    @Test
    void identifiesStorageConflictWrappedBySpring() {
        try (ConfigurableApplicationContext context = startContext()) {
            RuntimeException exception = assertThrows(RuntimeException.class, this::startContext);

            StorageAlreadyInUseException storageException =
                    FintraxApplication.findStorageAlreadyInUseException(exception);
            assertNotNull(storageException);
        }
    }

    @Test
    void identifiesStorageFailureWrappedBySpring() {
        StorageException storageException = new StorageException("Unreadable transaction file");

        assertSame(storageException, FintraxApplication.findStorageException(
                new RuntimeException("Spring startup failed", new RuntimeException(storageException))));
    }

    @Test
    void startupFailureIsPropagated() {
        assertThrows(RuntimeException.class, () -> FintraxSpringBootstrap.start(
                FailingConfiguration.class, "--spring.main.banner-mode=off"));
    }

    @Configuration(proxyBeanMethods = false)
    static class FailingConfiguration {
        FailingConfiguration() {
            throw new IllegalStateException("startup failure");
        }
    }
}
