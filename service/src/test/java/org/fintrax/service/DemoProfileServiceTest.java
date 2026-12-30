package org.fintrax.service;

import org.fintrax.model.BankAccount;
import org.fintrax.model.Transaction;
import org.fintrax.store.DataRoot;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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
        Map<LocalDate, List<Transaction>> transfersByDate = root.getTransactions().stream()
                .filter(transaction -> transaction.getPurpose().startsWith("Sparrate"))
                .collect(Collectors.groupingBy(Transaction::getBookingDate));
        assertEquals(24, transfersByDate.size());
        assertTrue(transfersByDate.values().stream().allMatch(transfers -> transfers.size() == 2
                && transfers.get(0).getAmount().compareTo(transfers.get(1).getAmount().negate()) == 0));
        assertFalse(containsBeispielInSeededEntities(root));

        root.getAccounts().getFirst().setAccountName("Presenter edit");
        int transactionCount = root.getTransactions().size();
        demoProfile(persistence).initializeIfNeeded();

        assertEquals("Presenter edit", root.getAccounts().getFirst().getAccountName());
        assertEquals(transactionCount, root.getTransactions().size());
        assertFalse(root.getDemoProfileState().isReseedPending());
    }

    @Test
    void restoresSeedWhenInitializedDemoProfileHasSeededAccountsButNoTransactions() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);
        profile.initializeIfNeeded();
        DataRoot root = persistence.root();
        root.getTransactions().clear();
        persistence.save(root.getTransactions());

        profile.initializeIfNeeded();

        assertEquals(2, root.getAccounts().size());
        assertTrue(root.getTransactions().size() >= 150);
        assertTrue(root.getDemoProfileState().isInitialized());
        assertFalse(root.getDemoProfileState().isReseedPending());
    }

    @Test
    void reseedsPartialDemoProfileBeforeMarkingExistingDataInitialized() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);
        profile.initializeIfNeeded();
        DataRoot root = persistence.root();
        root.getTransactions().clear();
        root.getDemoProfileState().setInitialized(false);

        profile.initializeIfNeeded();

        assertEquals(2, root.getAccounts().size());
        assertTrue(root.getTransactions().size() >= 150);
        assertTrue(root.getDemoProfileState().isInitialized());
        assertFalse(root.getDemoProfileState().isReseedPending());
    }

    @Test
    void seedsRestaurantTransactionsWithMatchingCategoryAndLabel() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        DemoProfileService profile = demoProfile(persistence);

        profile.initializeIfNeeded();

        DataRoot root = persistence.root();
        Transaction restaurant = root.getTransactions().stream()
                .filter(transaction -> transaction.getOriginalPayee().equals("Gasthaus Linden"))
                .findFirst()
                .orElseThrow();
        assertEquals("Restaurants", categoryName(root, restaurant.getCategoryId()));
        assertTrue(root.getLabels().stream()
                .filter(label -> restaurant.getLabelIds().contains(label.getId()))
                .anyMatch(label -> label.getName().equals("Familie")));
        assertTrue(restaurant.getAmount().signum() < 0);
        assertTrue(restaurant.getAmount().abs().compareTo(new BigDecimal("15.00")) >= 0);
        assertTrue(restaurant.getAmount().abs().compareTo(new BigDecimal("120.00")) <= 0);
        assertFalse(restaurant.getBookingDate().isAfter(TODAY));
    }

    @Test
    void seedsTransactionsForEveryCategory() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        demoProfile(persistence).initializeIfNeeded();

        DataRoot root = persistence.root();
        Set<Long> allCategoryIds = root.getCategories().stream()
                .map(org.fintrax.model.Category::getId)
                .collect(Collectors.toSet());
        Set<Long> categoryIdsWithTransactions = root.getTransactions().stream()
                .map(Transaction::getCategoryId)
                .collect(Collectors.toSet());

        assertEquals(allCategoryIds, categoryIdsWithTransactions);
    }

    @Test
    void generatesAnnualMainVacationAndQuarterlyWeekendWellnessTrips() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        demoProfile(persistence).initializeIfNeeded();

        List<Transaction> vacations = persistence.root().getTransactions();
        List<Transaction> annualVacations = vacations.stream()
                .filter(transaction -> transaction.getPurpose().startsWith("Jahresurlaub"))
                .toList();
        List<Transaction> wellnessWeekends = vacations.stream()
                .filter(transaction -> transaction.getPurpose().startsWith("Wellness-Wochenende"))
                .toList();

        assertEquals(2, annualVacations.size());
        assertTrue(annualVacations.stream().allMatch(transaction ->
                transaction.getAmount().abs().compareTo(new BigDecimal("1200.00")) >= 0));
        assertEquals(8, wellnessWeekends.size());
        assertTrue(wellnessWeekends.stream().allMatch(transaction -> {
            DayOfWeek day = transaction.getBookingDate().getDayOfWeek();
            return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
        }));
    }

    @Test
    void generatesConfiguredFrequentTransactionsWithRandomAmounts() {
        InMemoryPersistence persistence = new InMemoryPersistence();
        demoProfile(persistence).initializeIfNeeded();

        List<Transaction> bakeryTransactions = persistence.root().getTransactions().stream()
                .filter(transaction -> transaction.getOriginalPayee().startsWith("Bäckerei")
                        || transaction.getOriginalPayee().startsWith("Backstube"))
                .toList();
        Map<YearMonth, Long> countPerMonth = bakeryTransactions.stream().collect(Collectors.groupingBy(
                transaction -> YearMonth.from(transaction.getBookingDate()), Collectors.counting()));

        assertEquals(24, countPerMonth.size());
        assertTrue(countPerMonth.values().stream().allMatch(count -> count >= 6 && count <= 10));
        assertTrue(bakeryTransactions.stream().allMatch(transaction ->
                transaction.getAmount().abs().compareTo(new BigDecimal("2.00")) >= 0
                        && transaction.getAmount().abs().compareTo(new BigDecimal("18.00")) <= 0));
        assertTrue(bakeryTransactions.stream().map(Transaction::getAmount).distinct().count() > 1);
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

        assertEquals(firstAttempt.transactions(), retry.transactions());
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
