package org.fintrax.service;

import org.fintrax.model.BankAccount;
import org.fintrax.model.Transaction;
import org.fintrax.store.DataRoot;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoProfileServiceTest {
    private static final LocalDate TODAY = LocalDate.now();

    @Test
    void seedsFictionalFamilyDataOnlyOnce() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);

        profile.initializeIfNeeded();

        DataRoot root = persistence.root();
        assertEquals(2, root.getAccounts().size());
        assertEquals("Familie Mustermann", root.getAccounts().getFirst().getAccountHolder());
        assertEquals(1, root.getBanks().size());
        assertEquals(24, root.getTransactions().stream()
                .filter(transaction -> transaction.getPurpose().contains("Gehalt"))
                .count());
        assertTrue(root.getTransactions().size() >= 150);
        assertTrue(root.getLabels().size() >= 3);
        assertTrue(root.getRules().size() >= 3);
        assertTrue(root.getTransactions().stream()
                .anyMatch(transaction -> transaction.getCategoryId() != null
                        && categoryName(root, transaction.getCategoryId()).equals("Haushalt")
                        && transaction.getPurpose().contains("Garten")));
        assertTrue(root.getTransactions().stream()
                .anyMatch(transaction -> transaction.getPurpose().contains("Familie Mustermann")));
        assertFalse(containsBeispielInSeededEntities(root));

        root.getAccounts().getFirst().setAccountName("Presenter edit");
        int transactionCount = root.getTransactions().size();
        demoProfile(persistence).initializeIfNeeded();

        assertEquals("Presenter edit", root.getAccounts().getFirst().getAccountName());
        assertEquals(transactionCount, root.getTransactions().size());
        assertFalse(root.getDemoProfileState().isReseedPending());
    }

    @Test
    void returnsStableNonOverlappingBatchesBoundedByToday() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);
        profile.initializeIfNeeded();
        BankAccount account = persistence.root().getAccounts().getFirst();

        LocalDateTime syncTime = TODAY.atTime(12, 0);
        DemoProfileService.FeedBatch firstAttempt = profile.nextBatch(account, syncTime);
        DemoProfileService.FeedBatch retry = profile.nextBatch(account, syncTime);

        assertEquals(firstAttempt.transactions().stream().map(Transaction::getChecksum).toList(),
                retry.transactions().stream().map(Transaction::getChecksum).toList());
        assertTrue(firstAttempt.transactions().size() >= 1 && firstAttempt.transactions().size() <= 20);
        assertFalse(firstAttempt.transactions().stream().anyMatch(this::containsBeispiel));
        assertTrue(firstAttempt.transactions().stream().allMatch(transaction ->
                !transaction.getBookingDate().isAfter(TODAY)
                        && transaction.getBookingDate().equals(transaction.getValueDate())
                        && transaction.getCategoryId() == null
                        && transaction.getLabelIds().isEmpty()));

        profile.completeBatch(account.getId(), firstAttempt.endDate());
        DemoProfileService.FeedBatch second = profile.nextBatch(account, syncTime);

        assertTrue(second.startDate().isAfter(firstAttempt.endDate()));
        assertTrue(second.transactions().stream().allMatch(transaction ->
                transaction.getBookingDate().isAfter(firstAttempt.endDate())));
        assertTrue(second.transactions().stream().allMatch(transaction ->
                transaction.getCreatedAt().equals(syncTime) && transaction.getUpdatedAt().equals(syncTime)));
    }

    @Test
    void keepsPerAccountFeedCursorsIndependentAndStopsAtToday() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);
        profile.initializeIfNeeded();
        List<BankAccount> accounts = persistence.root().getAccounts();

        DemoProfileService.FeedBatch giroBatch = profile.nextBatch(accounts.getFirst(),
                TODAY.atTime(12, 0));
        profile.completeBatch(accounts.getFirst().getId(), giroBatch.endDate());
        DemoProfileService.FeedBatch savingsBatch = profile.nextBatch(accounts.get(1),
                TODAY.atTime(12, 0));

        assertEquals(giroBatch.startDate(), savingsBatch.startDate());
        assertNotEquals(giroBatch.transactions().getFirst().getChecksum(),
                savingsBatch.transactions().getFirst().getChecksum());

        for (int index = 0; index < 20; index++) {
            DemoProfileService.FeedBatch batch = profile.nextBatch(accounts.getFirst(),
                    TODAY.atTime(12, 0));
            profile.completeBatch(accounts.getFirst().getId(), batch.endDate());
            if (batch.transactions().isEmpty()) {
                break;
            }
        }
        DemoProfileService.FeedBatch caughtUp = profile.nextBatch(accounts.getFirst(),
                TODAY.atTime(12, 0));

        assertTrue(caughtUp.transactions().isEmpty());
        assertNull(caughtUp.nextCursor());
    }

    @Test
    void retryKeepsTheSameBatchWhenTodayAdvances() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);
        profile.initializeIfNeeded();
        BankAccount account = persistence.root().getAccounts().getFirst();
        persistence.root().getDemoProfileState().getFeedCursors().put(account.getId(), TODAY.minusDays(2));

        DemoProfileService.FeedBatch attempted = profile.nextBatch(account, TODAY.atTime(12, 0));
        DemoProfileService nextLaunch = new DemoProfileService(persistence, true,
                Clock.fixed(TODAY.plusDays(1).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                        ZoneId.systemDefault()));
        DemoProfileService.FeedBatch retried = nextLaunch.nextBatch(account, TODAY.plusDays(1).atTime(12, 0));

        assertEquals(attempted.endDate(), retried.endDate());
        assertEquals(attempted.transactions().stream().map(Transaction::getChecksum).toList(),
                retried.transactions().stream().map(Transaction::getChecksum).toList());
        assertTrue(retried.transactions().stream().allMatch(transaction ->
                !transaction.getBookingDate().isAfter(TODAY)));
    }

    private DemoProfileService demoProfile(InMemoryPersistence persistence) {
        return new DemoProfileService(persistence, true,
                Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                        ZoneId.systemDefault()));
    }

    private String categoryName(DataRoot root, Long categoryId) {
        return root.getCategories().stream().filter(category -> category.getId().equals(categoryId))
                .map(org.fintrax.model.Category::getName).findFirst().orElse("");
    }

    private boolean containsBeispielInSeededEntities(DataRoot root) {
        return root.getBanks().stream().anyMatch(bank -> containsBeispiel(bank.getName(), bank.getComment()))
                || root.getAccounts().stream().anyMatch(account -> containsBeispiel(account.getAccountName(),
                account.getAccountHolder(), account.getComment()))
                || root.getTransactions().stream().anyMatch(transaction -> containsBeispiel(
                transaction.getOriginalPayee(), transaction.getPayeeDisplay(), transaction.getPurpose()))
                || root.getCategories().stream().anyMatch(category -> containsBeispiel(category.getName()))
                || root.getLabels().stream().anyMatch(label -> containsBeispiel(label.getName()))
                || root.getRules().stream().anyMatch(rule -> containsBeispiel(rule.getName())
                || rule.getConditions().stream().anyMatch(condition -> containsBeispiel(condition.getValue())));
    }

    private boolean containsBeispiel(String... values) {
        return java.util.Arrays.stream(values)
                .filter(java.util.Objects::nonNull)
                .anyMatch(value -> value.contains("Beispiel"));
    }

    private boolean containsBeispiel(Transaction transaction) {
        return containsBeispiel(transaction.getOriginalPayee(), transaction.getPayeeDisplay(),
                transaction.getPurpose());
    }
}
