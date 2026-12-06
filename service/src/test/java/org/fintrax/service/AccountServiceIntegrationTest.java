package org.fintrax.service;

import org.fintrax.model.AccountType;
import org.fintrax.model.BankAccount;
import org.fintrax.store.StoreManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountServiceIntegrationTest {
    @TempDir
    Path tempDir;

    @Test
    void syncExclusionSurvivesAccountEditsAndStorageRestart() {
        StoreManager initialStore = new StoreManager(tempDir);
        ProductionPersistence initialPersistence = new ProductionPersistence(initialStore);
        Long accountId;
        try {
            ActivityLogger activityLogger = new ActivityLogger(initialPersistence);
            AccountService accountService = new AccountService(initialPersistence, activityLogger);
            BankAccount account = accountService.createAccount(
                    "DE89370400440532013000", "COBADEFFXXX", "Commerzbank",
                    "Max Mustermann", AccountType.GIRO, null);
            accountId = account.getId();

            assertFalse(account.isSyncExcluded());
            accountService.setSyncExcluded(accountId, true);
            accountService.updateAccount(accountId, "Updated Bank", "NEWBIC",
                    "Updated holder", AccountType.SAVINGS, "New comment");
            assertTrue(account.isSyncExcluded());
        } finally {
            initialPersistence.shutdown();
        }

        StoreManager reopenedStore = new StoreManager(tempDir);
        ProductionPersistence reopenedPersistence = new ProductionPersistence(reopenedStore);
        try {
            assertTrue(reopenedPersistence.findAccount(accountId).isSyncExcluded());
        } finally {
            reopenedPersistence.shutdown();
        }
    }
}
