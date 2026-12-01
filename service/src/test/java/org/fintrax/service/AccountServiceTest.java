package org.fintrax.service;

import org.fintrax.service.PersistenceService;

import org.fintrax.service.ProductionPersistence;

import org.fintrax.store.StoreManager;

import org.fintrax.model.*;

import org.junit.jupiter.api.AfterEach;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import java.nio.file.Files;

import java.nio.file.Path;

import java.time.LocalDateTime;

import java.util.Comparator;

import static org.junit.jupiter.api.Assertions.*;

class AccountServiceTest {
    private Path tempDir;

    private StoreManager store;
        private PersistenceService persistence;

private ActivityLogger activityLogger;

    private AccountService accountService;

    @BeforeEach
    void setUp() throws Exception {
        tempDir = Files.createTempDirectory("fintrax-test");

        store = new StoreManager(tempDir);
        persistence = new ProductionPersistence(store);

        persistence = new ProductionPersistence(store);
        activityLogger = new ActivityLogger(persistence);

        accountService = new AccountService(persistence, activityLogger);
    }

    @AfterEach
    void tearDown() throws Exception {
        persistence.shutdown();
        Files.walk(tempDir).sorted(Comparator.reverseOrder()).forEach(p -> {
            try { Files.delete(p); } catch (Exception e) {}
        });
    }

    @Test
    void testCreateAccount() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", "COBADEFFXXX", "Commerzbank",
                "Max Mustermann", AccountType.GIRO, "Test account");

        assertNotNull(account.getId());

        assertEquals("DE89370400440532013000", account.getIban());

        assertEquals("Commerzbank", account.getBankName());

        assertEquals(AccountType.GIRO, account.getAccountType());
    }

    @Test
    void testGetAllAccounts() {
        accountService.createAccount("DE111111111111111111", null, "Bank A", "User A", AccountType.GIRO, null);

        accountService.createAccount("DE222222222222222222", null, "Bank B", "User B", AccountType.SAVINGS, null);

        assertEquals(2, accountService.getAllAccounts().size());
    }

    @Test
    void updateAccountChangesEditableDetailsAndPreservesIdentityAndSyncState() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", "COBADEFFXXX", "Commerzbank",
                "Max Mustermann", AccountType.GIRO, null);
        LocalDateTime balanceDate = LocalDateTime.of(2025, 1, 2, 3, 4);
        LocalDateTime syncDate = LocalDateTime.of(2025, 2, 3, 4, 5);

        accountService.updateBalance(account.getId(), new BigDecimal("42.50"), balanceDate);

        accountService.updateLastSync(account.getId(), syncDate);
        LocalDateTime createdAt = account.getCreatedAt();

        BankAccount updated = accountService.updateAccount(account.getId(), "Updated Bank", "NEWBIC",
                "Updated holder", AccountType.SAVINGS, "New comment");

        assertEquals("Updated Bank", updated.getBankName());

        assertEquals("NEWBIC", updated.getBic());

        assertEquals("Updated holder", updated.getAccountHolder());

        assertEquals(AccountType.SAVINGS, updated.getAccountType());

        assertEquals("New comment", updated.getComment());

        assertEquals(account.getId(), updated.getId());

        assertEquals("DE89370400440532013000", updated.getIban());

        assertEquals("EUR", updated.getCurrency());

        assertEquals(new BigDecimal("42.50"), updated.getBalance());

        assertEquals(balanceDate, updated.getBalanceDate());

        assertEquals(syncDate, updated.getLastSyncAt());

        assertEquals(createdAt, updated.getCreatedAt());
    }

    @Test
    void syncExclusionPersistsAndSurvivesAccountEdits() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", "COBADEFFXXX", "Commerzbank",
                "Max Mustermann", AccountType.GIRO, null);

        assertFalse(account.isSyncExcluded());

        accountService.setSyncExcluded(account.getId(), true);

        accountService.updateAccount(account.getId(), "Updated Bank", "NEWBIC",
                "Updated holder", AccountType.SAVINGS, "New comment");

        assertTrue(account.isSyncExcluded());

        persistence.shutdown();

        store = new StoreManager(tempDir);
        persistence = new ProductionPersistence(store);

        persistence = new ProductionPersistence(store);
        assertTrue(persistence.findAccount(account.getId()).isSyncExcluded());
    }

    @Test
    void testDeleteAccount() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", "COBADEFFXXX", "Commerzbank",
                "Max Mustermann", AccountType.GIRO, null);

        accountService.deleteAccount(account.getId());

        assertTrue(accountService.getAllAccounts().isEmpty());
    }
}
