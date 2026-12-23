package org.fintrax.service;

import org.fintrax.fintx.PinStorage;
import org.fintrax.store.ResetGroup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.fintrax.model.BankAccount;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResetServiceTest {
    @TempDir
    Path tempDir;

    private InMemoryPersistence persistence;
    private DemoProfileService demoProfileService;
    private ResetService resetService;

    @BeforeEach
    void setUp() {
        persistence = new InMemoryPersistence();
        demoProfileService = new DemoProfileService(persistence, true,
                Clock.fixed(LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                        ZoneId.systemDefault()));
        demoProfileService.initializeIfNeeded();
        resetService = new ResetService(persistence, new PinStorage(tempDir), demoProfileService);
    }

    @Test
    void reseedIsNotScheduledWhenOnlyOneSeedBearingGroupIsReset() {
        resetService.reset(Set.of(ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY));

        assertFalse(persistence.root().getDemoProfileState().isReseedPending());
    }

    @Test
    void reseedIsScheduledWhenBothSeedBearingGroupsAreReset() {
        resetService.reset(Set.of(ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY,
                ResetGroup.CATEGORIES_RULES_LABELS));

        assertTrue(persistence.root().getDemoProfileState().isReseedPending());
    }

    @Test
    void reseedTriggerIsIndependentOfApplicationSettingsAndCredentialsGroups() {
        resetService.reset(Set.of(ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY,
                ResetGroup.CATEGORIES_RULES_LABELS, ResetGroup.APPLICATION_SETTINGS,
                ResetGroup.STORED_CREDENTIALS));

        assertTrue(persistence.root().getDemoProfileState().isReseedPending());
    }

    @Test
    void nextDemoLaunchRestoresSampleDataAndInitialFeedCursors() {
        BankAccount account = persistence.root().getAccounts().getFirst();
        persistence.root().getDemoProfileState().getFeedCursors().put(account.getId(), LocalDate.now().minusDays(1));
        resetService.reset(Set.of(ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY,
                ResetGroup.CATEGORIES_RULES_LABELS));

        demoProfileService.initializeIfNeeded();

        LocalDate today = LocalDate.now();
        LocalDate lastSeededDate = today.withDayOfMonth(1).minusMonths(1);
        lastSeededDate = lastSeededDate.withDayOfMonth(lastSeededDate.lengthOfMonth());
        Map<Long, LocalDate> cursors = persistence.root().getDemoProfileState().getFeedCursors();
        assertEquals(2, persistence.root().getAccounts().size());
        assertFalse(persistence.root().getTransactions().isEmpty());
        assertFalse(persistence.root().getDemoProfileState().isReseedPending());
        assertEquals(Map.of(1L, lastSeededDate, 2L, lastSeededDate), cursors);
    }
}
