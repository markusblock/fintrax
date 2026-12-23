package org.fintrax.service;

import org.fintrax.fintx.BankingException;

import org.fintrax.fintx.BankingProtocol;

import org.fintrax.fintx.BankingSyncData;

import org.fintrax.model.*;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import java.time.Duration;
import java.time.LocalDate;

import java.time.LocalDateTime;
import java.time.Clock;

import java.util.ArrayList;

import java.util.List;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class SyncServiceTest {
    private InMemoryPersistence persistence;
    private AccountService accountService;

    private TransactionService transactionService;

    private RuleEngine ruleEngine;

    private FakeBankingProtocol bankingProtocol;

    private SyncService syncService;

    @BeforeEach
    void setUp() {
        persistence = new InMemoryPersistence();
        ActivityLogger activityLogger = new ActivityLogger(persistence);

        accountService = new AccountService(persistence, activityLogger);

        transactionService = new TransactionService(persistence, activityLogger);

        ruleEngine = new RuleEngine(persistence, activityLogger);

        bankingProtocol = new FakeBankingProtocol();

        syncService = new SyncService(persistence, bankingProtocol, transactionService, accountService,
                activityLogger);
    }

    @Test
    void syncReturnsNewTransactionIdsWithoutApplyingRules() {
        BankAccount account = createAccount();
        Category category = Category.builder().id(1L).name("Food").build();

        persistence.root().getCategories().add(category);

        persistence.root().getRules().add(Rule.builder().id(1L).name("Shop")
                .enabled(true).priority(1)
                .conditions(List.of(RuleCondition.builder().matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS).value("SHOP").build()))
                .actions(List.of(RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(category.getId()).build())).build());

        transactionService.createTransaction(transaction(account.getId(), "old-checksum", "SHOP old"));

        bankingProtocol.transactions = List.of(transaction(account.getId(), "new-checksum", "SHOP"));

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(SyncStatus.SUCCESS, result.syncLog().getStatus());

        assertEquals(1, result.syncLog().getNewCount());

        assertEquals(1, result.newTransactionIds().size());
        Transaction imported = transactionService.getTransaction(result.newTransactionIds().get(0)).orElseThrow();

        assertNull(imported.getCategoryId());
        RuleApplicationPreview scopedPreview = ruleEngine.previewRulesForTransactions(
                result.newTransactionIds(), true);

        assertEquals(List.of(imported.getId()), scopedPreview.matchingTransactions()
                .stream().map(TransactionRulePreview::transactionId).toList());
    }

    @Test
    void demoSyncNeedsNoPinOrBankProtocolAndLeavesRuleReviewForTheUser() {
        DemoProfileService demoProfile = new DemoProfileService(persistence, true,
                Clock.systemDefaultZone());
        demoProfile.initializeIfNeeded();
        BankAccount demoAccount = persistence.root().getAccounts().getFirst();
        SyncService demoSyncService = new SyncService(persistence, bankingProtocol, transactionService,
                accountService, new ActivityLogger(persistence), null, demoProfile);
        List<SyncProgress> demoProgress = new ArrayList<>();
        List<Long> stageChangeNanos = new ArrayList<>();

        SyncResult result = demoSyncService.syncAccount(demoAccount.getId(), null, progress -> {
            if (demoProgress.isEmpty() || demoProgress.getLast().stage() != progress.stage()) {
                stageChangeNanos.add(System.nanoTime());
            }
            demoProgress.add(progress);
        });

        assertEquals(SyncStatus.SUCCESS, result.syncLog().getStatus());
        assertEquals(List.of(SyncStage.CONNECTION, SyncStage.AUTHENTICATION, SyncStage.DATA_RETRIEVAL,
                        SyncStage.DATA_IMPORT, SyncStage.COMPLETE),
                demoProgress.stream().map(SyncProgress::stage).distinct().toList());
        for (int index = 1; index < stageChangeNanos.size(); index++) {
            assertTrue(stageChangeNanos.get(index) - stageChangeNanos.get(index - 1)
                    >= Duration.ofMillis(900).toNanos());
        }
        assertTrue(result.syncLog().getNewCount() >= 1 && result.syncLog().getNewCount() <= 20);
        assertEquals(0, bankingProtocol.fetchCount);
        assertFalse(ruleEngine.previewRulesForTransactions(result.newTransactionIds(), true)
                .matchingTransactions().isEmpty());
        for (Long transactionId : result.newTransactionIds()) {
            Transaction imported = transactionService.getTransaction(transactionId).orElseThrow();
            assertNull(imported.getCategoryId());
            assertTrue(imported.getLabelIds().isEmpty());
            assertEquals(result.syncLog().getStartedAt(), imported.getCreatedAt());
            assertEquals(result.syncLog().getStartedAt(), imported.getUpdatedAt());
            assertFalse(imported.getBookingDate().isAfter(LocalDate.now()));
        }

        BankAccount savingsAccount = persistence.root().getAccounts().get(1);
        SyncResult savingsResult = demoSyncService.syncAccount(savingsAccount.getId(), null);

        assertEquals(SyncStatus.SUCCESS, savingsResult.syncLog().getStatus());
        assertTrue(savingsResult.syncLog().getNewCount() >= 1);
        assertEquals(0, bankingProtocol.fetchCount);
    }

    @Test
    void syncDoesNotIncludeSkippedTransactionsInReviewScope() {
        BankAccount account = createAccount();

        transactionService.createTransaction(transaction(account.getId(), "same-checksum", "Existing"));

        bankingProtocol.transactions = List.of(transaction(account.getId(), "same-checksum", "Existing"));

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(0, result.syncLog().getNewCount());

        assertEquals(1, result.syncLog().getSkippedCount());

        assertTrue(result.newTransactionIds().isEmpty());
    }

    @Test
    void syncDoesNotImportTheSameFetchedTransactionTwice() {
        BankAccount account = createAccount();

        bankingProtocol.transactions = List.of(
                transaction(account.getId(), "same-checksum", "Same transaction"),
                transaction(account.getId(), "same-checksum", "Same transaction"));

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(1, transactionService.getTransactionsByAccount(account.getId()).size());

        assertEquals(1, result.syncLog().getNewCount());

        assertEquals(1, result.syncLog().getSkippedCount());

        assertEquals(1, result.newTransactionIds().size());
    }

    @Test
    void syncUpgradesMatchingPendingTransactionWithoutDuplicatingIt() {
        BankAccount account = createAccount();
        Transaction pending = transaction(account.getId(), "same-checksum", "Pending payee");

        pending.setBooked(false);

        transactionService.createTransaction(pending);
        Transaction booked = transaction(account.getId(), "same-checksum", "Booked payee");

        bankingProtocol.transactions = List.of(booked);

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        List<Transaction> stored = transactionService.getTransactionsByAccount(account.getId());

        assertEquals(1, stored.size());

        assertEquals(pending.getId(), stored.getFirst().getId());

        assertTrue(stored.getFirst().isBooked());

        assertEquals("Booked payee", stored.getFirst().getOriginalPayee());

        assertEquals(0, result.syncLog().getNewCount());

        assertEquals(1, result.syncLog().getSkippedCount());
    }

    @Test
    void syncDeletesStalePendingTransactionsOnlyAfterCompleteResponse() {
        BankAccount account = createAccount();
        Transaction pending = transaction(account.getId(), "stale-pending", "Pending");

        pending.setBooked(false);

        transactionService.createTransaction(pending);
        Transaction booked = transactionService.createTransaction(
                transaction(account.getId(), "old-booked", "Booked"));

        bankingProtocol.transactions = List.of(transaction(account.getId(), "incoming", "Incoming"));

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        List<Transaction> stored = transactionService.getTransactionsByAccount(account.getId());

        assertEquals(SyncStatus.SUCCESS, result.syncLog().getStatus());

        assertTrue(stored.stream().noneMatch(transaction -> pending.getId().equals(transaction.getId())));

        assertTrue(stored.stream().anyMatch(transaction -> booked.getId().equals(transaction.getId())));

        assertTrue(stored.stream().anyMatch(transaction -> "incoming".equals(transaction.getChecksum())));
    }

    @Test
    void failedSyncRetainsPendingTransactions() {
        BankAccount account = createAccount();
        Transaction pending = transaction(account.getId(), "pending", "Pending");

        pending.setBooked(false);

        transactionService.createTransaction(pending);

        bankingProtocol.failure = new BankingException("bank unavailable");

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(SyncStatus.FAILED, result.syncLog().getStatus());

        assertEquals(1, transactionService.getTransactionsByAccount(account.getId()).size());

        assertFalse(transactionService.getTransactionsByAccount(account.getId()).getFirst().isBooked());
    }

    @Test
    void syncUpdatesAccountBalanceFromBankReportedSnapshot() {
        BankAccount account = createAccount();
        Transaction transactionWithDifferentBalance = transaction(account.getId(), "txn", "Purchase");

        transactionWithDifferentBalance.setBalanceAfter(new BigDecimal("56.78"));

        bankingProtocol.transactions = List.of(transactionWithDifferentBalance);

        bankingProtocol.accountBalance = new BigDecimal("123.45");

        bankingProtocol.balanceDate = LocalDateTime.of(2026, 1, 2, 10, 30);

        syncService.syncAccount(account.getId(), "1234");

        assertEquals(new BigDecimal("123.45"), account.getBalance());

        assertEquals(LocalDateTime.of(2026, 1, 2, 10, 30), account.getBalanceDate());
    }

    @Test
    void syncKeepsAccountBalanceWhenBankReturnsNoAccountBalance() {
        BankAccount account = createAccount();
        LocalDateTime balanceDate = LocalDateTime.of(2026, 1, 1, 10, 30);

        accountService.updateBalance(account.getId(), new BigDecimal("42.00"), balanceDate);
        Transaction transactionWithBalance = transaction(account.getId(), "txn", "Purchase");

        transactionWithBalance.setBalanceAfter(new BigDecimal("99.00"));

        bankingProtocol.transactions = List.of(transactionWithBalance);

        syncService.syncAccount(account.getId(), "1234");

        assertEquals(new BigDecimal("42.00"), account.getBalance());

        assertEquals(balanceDate, account.getBalanceDate());
    }

    @Test
    void syncExcludedAccountIsNotContactedOrChanged() {
        BankAccount account = createAccount();
        Transaction existing = transactionService.createTransaction(transaction(account.getId(), "existing", "Local"));

        accountService.updateBalance(account.getId(), new BigDecimal("42.00"),
                LocalDateTime.of(2026, 1, 1, 10, 30));

        accountService.updateLastSync(account.getId(), LocalDateTime.of(2026, 1, 2, 10, 30));

        accountService.setSyncExcluded(account.getId(), true);

        bankingProtocol.accountBalance = new BigDecimal("999.00");

        bankingProtocol.transactions = List.of(transaction(account.getId(), "bank", "Bank"));
        Long accountId = account.getId();

        assertThrows(IllegalStateException.class, () -> syncService.syncAccount(accountId, "1234"));

        assertEquals(0, bankingProtocol.fetchCount);

        assertTrue(persistence.root().getSyncLogs().isEmpty());

        assertEquals(List.of(existing.getId()), transactionService.getTransactionsByAccount(account.getId()).stream()
                .map(Transaction::getId).toList());

        assertEquals(new BigDecimal("42.00"), account.getBalance());

        assertEquals(LocalDateTime.of(2026, 1, 2, 10, 30), account.getLastSyncAt());
    }

    @Test
    void syncReportsProgressStagesInOrder() {
        BankAccount account = createAccount();
        List<SyncProgress> progress = new ArrayList<>();

        syncService.syncAccount(account.getId(), "1234", progress::add);

        assertEquals(List.of(SyncStage.CONNECTION, SyncStage.AUTHENTICATION, SyncStage.DATA_RETRIEVAL,
                SyncStage.DATA_RETRIEVAL, SyncStage.DATA_IMPORT, SyncStage.COMPLETE),
                progress.stream().map(SyncProgress::stage).toList());
    }

    @Test
    void syncProgressReportsDownloadedAndImportedCounts() {
        BankAccount account = createAccount();

        transactionService.createTransaction(transaction(account.getId(), "existing", "Existing"));

        bankingProtocol.transactions = List.of(
                transaction(account.getId(), "existing", "Existing"),
                transaction(account.getId(), "new", "New"));
        List<SyncProgress> progress = new ArrayList<>();

        syncService.syncAccount(account.getId(), "1234", progress::add);

        SyncProgress downloaded = progress.stream()
                .filter(event -> event.stage() == SyncStage.DATA_RETRIEVAL && event.transactionsDownloaded() > 0)
                .findFirst().orElseThrow();
        SyncProgress imported = progress.stream()
                .filter(event -> event.stage() == SyncStage.DATA_IMPORT && event.transactionsImported() > 0)
                .reduce((first, last) -> last).orElseThrow();

        assertEquals(2, downloaded.transactionsDownloaded());

        assertEquals(2, imported.transactionsDownloaded());

        assertEquals(1, imported.transactionsImported());

        assertEquals(1, imported.transactionsAlreadyKnown());
    }

    @Test
    void cancellationDuringImportStopsBeforeNextTransactionAndRecordsPartialSync() {
        BankAccount account = createAccount();

        bankingProtocol.transactions = List.of(
                transaction(account.getId(), "first", "First"),
                transaction(account.getId(), "second", "Second"));
        AtomicBoolean cancellationRequested = new AtomicBoolean();

        SyncResult result = syncService.syncAccount(account.getId(), "1234", progress -> {
            if (progress.stage() == SyncStage.DATA_IMPORT && progress.transactionsImported() == 1) {
                cancellationRequested.set(true);
            }
        }, cancellationRequested::get);

        assertEquals(SyncStatus.PARTIAL, result.syncLog().getStatus());

        assertEquals(SyncStage.DATA_IMPORT, result.syncLog().getStage());

        assertEquals(1, result.syncLog().getNewCount());

        assertEquals(1, transactionService.getTransactionsByAccount(account.getId()).size());

        assertEquals(1, result.newTransactionIds().size());
    }

    @Test
    void failedSyncReturnsSafeFailureDetailsAndNoReviewableTransactions() {
        BankAccount account = createAccount();

        bankingProtocol.failure = new BankingException("bank unavailable");

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(SyncStatus.FAILED, result.syncLog().getStatus());

        assertTrue(result.syncLog().getErrorMessage().contains("UNKNOWN"));

        assertTrue(result.syncLog().getErrorMessage().contains("BankResponse"));

        assertFalse(result.syncLog().getErrorMessage().contains("bank unavailable"));

        assertTrue(result.newTransactionIds().isEmpty());
    }

    @Test
    void invalidCredentialsAreReportedAsAuthenticationFailure() {
        BankAccount account = createAccount();

        bankingProtocol.failure = new BankingException(BankingException.FailureReason.AUTHENTICATION_FAILED,
                SyncStage.AUTHENTICATION, "Bank rejected the supplied password / PIN.");

        SyncResult result = syncService.syncAccount(account.getId(), "wrong-pin");

        assertTrue(result.authenticationFailed());

        assertEquals(SyncStage.AUTHENTICATION, result.syncLog().getStage());

        assertEquals(org.fintrax.config.I18n.get("message.sync.authenticationFailed"),
                result.syncLog().getErrorMessage());
    }

    @Test
    void differentEndToEndIdPreventsFingerprintFalsePositiveOnRecurringTransactions() {
        BankAccount account = createAccount();
        Transaction existing = Transaction.builder().accountId(account.getId())
                .checksum(null)
                .originalPayee("Standing Order").purpose("")
                .amount(BigDecimal.valueOf(50))
                .bookingDate(LocalDate.of(2026, 1, 15)).valueDate(LocalDate.of(2026, 1, 15))
                .endToEndId("E2E-001")
                .build();
        transactionService.createTransaction(existing);
        Transaction received = Transaction.builder().accountId(account.getId())
                .checksum(null)
                .originalPayee("Standing Order").purpose("")
                .amount(BigDecimal.valueOf(50))
                .bookingDate(LocalDate.of(2026, 2, 15)).valueDate(LocalDate.of(2026, 2, 15))
                .endToEndId("E2E-002")
                .build();
        bankingProtocol.transactions = List.of(received);

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(1, result.syncLog().getNewCount());
        assertEquals(2, transactionService.getTransactionsByAccount(account.getId()).size());
    }

    @Test
    void normalizedChecksumStripsFinTsPrefixForMatching() {
        BankAccount account = createAccount();
        transactionService.createTransaction(
                Transaction.builder().id(99L).accountId(account.getId())
                        .checksum("fints:1647417865")
                        .originalPayee("Merchant").purpose("Purchase")
                        .amount(BigDecimal.TEN)
                        .bookingDate(LocalDate.of(2026, 1, 1)).valueDate(LocalDate.of(2026, 1, 1))
                        .build());
        Transaction received = Transaction.builder().accountId(account.getId())
                .checksum("1647417865")
                .originalPayee("Merchant").purpose("Purchase")
                .amount(BigDecimal.TEN)
                .bookingDate(LocalDate.of(2026, 1, 1)).valueDate(LocalDate.of(2026, 1, 1))
                .build();
        bankingProtocol.transactions = List.of(received);

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(0, result.syncLog().getNewCount());
        assertEquals(1, result.syncLog().getSkippedCount());
    }

    @Test
    void nonRefChecksumDoesNotMatchDifferentTransactionOrOverwriteExisting() {
        BankAccount account = createAccount();
        LocalDate existingBookingDate = LocalDate.of(2025, 4, 10);
        Transaction existing = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Sample Store").purpose("Card transaction")
                .amount(new BigDecimal("45.67")).bookingDate(existingBookingDate)
                .valueDate(existingBookingDate.minusDays(1)).transactionType("CARD")
                .categoryId(1L).build());
        LocalDate downloadedBookingDate = LocalDate.of(2025, 4, 11);
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Sample Charity").purpose("Recurring contribution")
                .amount(new BigDecimal("-9.87")).bookingDate(downloadedBookingDate)
                .valueDate(downloadedBookingDate).transactionType("DIRECT_DEBIT").build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        List<Transaction> stored = transactionService.getTransactionsByAccount(account.getId());
        Transaction unchangedExisting = stored.stream()
                .filter(transaction -> existing.getId().equals(transaction.getId())).findFirst().orElseThrow();
        assertEquals(1, result.syncLog().getNewCount());
        assertEquals(0, result.syncLog().getSkippedCount());
        assertEquals(2, stored.size());
        assertEquals("Sample Store", unchangedExisting.getOriginalPayee());
        assertEquals(new BigDecimal("45.67"), unchangedExisting.getAmount());
        assertEquals(existingBookingDate, unchangedExisting.getBookingDate());
        assertEquals("CARD", unchangedExisting.getTransactionType());
    }

    @Test
    void syncMatchesHibiscusTransactionWhenBankOmitsOptionalReferencesAndDisplayPayee() {
        BankAccount account = createAccount();
        LocalDate bookingDate = LocalDate.of(2025, 4, 11);
        Transaction existing = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Sample Charity").payeeDisplay("Sample Charity")
                .purpose("Scheduled contribution").amount(new BigDecimal("-12.34"))
                .bookingDate(bookingDate).valueDate(bookingDate)
                .endToEndId("E2E-A").mandateId("MANDATE-A").creditorId("CREDITOR-A")
                .build());
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Sample Charity").payeeDisplay(null)
                .purpose("Scheduled contribution").amount(new BigDecimal("-12.34"))
                .bookingDate(bookingDate).valueDate(bookingDate)
                .build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        List<Transaction> stored = transactionService.getTransactionsByAccount(account.getId());
        Transaction retained = stored.stream()
                .filter(transaction -> existing.getId().equals(transaction.getId())).findFirst().orElseThrow();
        assertEquals(0, result.syncLog().getNewCount());
        assertEquals(1, result.syncLog().getSkippedCount());
        assertEquals(1, stored.size());
        assertEquals("Sample Charity", retained.getPayeeDisplay());
        assertEquals("E2E-A", retained.getEndToEndId());
        assertEquals("MANDATE-A", retained.getMandateId());
        assertEquals("CREDITOR-A", retained.getCreditorId());
    }

    @Test
    void purposeSpacingAroundFinTsMarkersDoesNotPreventFallbackMatch() {
        BankAccount account = createAccount();
        LocalDate bookingDate = LocalDate.of(2025, 4, 11);
        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Sample Plan").payeeDisplay("Sample Plan")
                .purpose("EREF+PLAN-42 scheduledSVWZ+monthly contribution")
                .amount(new BigDecimal("-15.00")).bookingDate(bookingDate).valueDate(bookingDate)
                .build());
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Sample Plan").payeeDisplay(null)
                .purpose("EREF+PLAN-42 scheduled SVWZ+ monthly contribution")
                .amount(new BigDecimal("-15.00")).bookingDate(bookingDate).valueDate(bookingDate)
                .build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(0, result.syncLog().getNewCount());
        assertEquals(1, result.syncLog().getSkippedCount());
        assertEquals(1, transactionService.getTransactionsByAccount(account.getId()).size());
    }

    @Test
    void purposeWhitespaceAnywhereDoesNotPreventFallbackMatch() {
        BankAccount account = createAccount();
        LocalDate bookingDate = LocalDate.of(2025, 4, 11);
        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Sample Plan").purpose("REFERENCE AB 12 PAYMENT")
                .amount(new BigDecimal("-15.00")).bookingDate(bookingDate).valueDate(bookingDate)
                .build());
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Sample Plan").purpose("REFER ENCE AB12 PAYMENT")
                .amount(new BigDecimal("-15.00")).bookingDate(bookingDate).valueDate(bookingDate)
                .build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(0, result.syncLog().getNewCount());
        assertEquals(1, result.syncLog().getSkippedCount());
        assertEquals(1, transactionService.getTransactionsByAccount(account.getId()).size());
    }

    @Test
    void differentProvidedMandateIdsPreventFallbackMatch() {
        BankAccount account = createAccount();
        LocalDate bookingDate = LocalDate.of(2025, 4, 11);
        Transaction existing = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Sample Utility").purpose("Monthly payment")
                .amount(new BigDecimal("-8.50")).bookingDate(bookingDate).valueDate(bookingDate)
                .mandateId("MANDATE-A").build());
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Sample Utility").purpose("Monthly payment")
                .amount(new BigDecimal("-8.50")).bookingDate(bookingDate).valueDate(bookingDate)
                .mandateId("MANDATE-B").build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(1, result.syncLog().getNewCount());
        assertEquals(0, result.syncLog().getSkippedCount());
        assertEquals("MANDATE-A", transactionService.getTransaction(existing.getId()).orElseThrow().getMandateId());
    }

    @Test
    void differentProvidedCreditorIdsPreventFallbackMatch() {
        BankAccount account = createAccount();
        LocalDate bookingDate = LocalDate.of(2025, 4, 11);
        Transaction existing = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Sample Utility").purpose("Monthly payment")
                .amount(new BigDecimal("-8.50")).bookingDate(bookingDate).valueDate(bookingDate)
                .creditorId("CREDITOR-A").build());
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Sample Utility").purpose("Monthly payment")
                .amount(new BigDecimal("-8.50")).bookingDate(bookingDate).valueDate(bookingDate)
                .creditorId("CREDITOR-B").build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(1, result.syncLog().getNewCount());
        assertEquals(0, result.syncLog().getSkippedCount());
        assertEquals("CREDITOR-A", transactionService.getTransaction(existing.getId()).orElseThrow()
                .getCreditorId());
    }

    @Test
    void ambiguousFallbackCandidatesAreNotUpdatedArbitrarily() {
        BankAccount account = createAccount();
        LocalDate bookingDate = LocalDate.of(2025, 4, 11);
        Transaction first = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Shop").purpose("Purchase").amount(BigDecimal.TEN)
                .bookingDate(bookingDate).valueDate(bookingDate).endToEndId("E2E-1").build());
        Transaction second = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("NONREF")
                .originalPayee("Shop").purpose("Purchase").amount(BigDecimal.TEN)
                .bookingDate(bookingDate).valueDate(bookingDate).endToEndId("E2E-2").build());
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("fints:NONREF")
                .originalPayee("Shop").purpose("Purchase").amount(BigDecimal.TEN)
                .bookingDate(bookingDate).valueDate(bookingDate).build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(1, result.syncLog().getNewCount());
        assertEquals(0, result.syncLog().getSkippedCount());
        assertEquals(3, transactionService.getTransactionsByAccount(account.getId()).size());
        assertEquals("E2E-1", transactionService.getTransaction(first.getId()).orElseThrow().getEndToEndId());
        assertEquals("E2E-2", transactionService.getTransaction(second.getId()).orElseThrow().getEndToEndId());
    }

    @Test
    void validMatchingChecksumStillDeduplicatesWhenBankFieldsChange() {
        BankAccount account = createAccount();
        LocalDate existingBookingDate = LocalDate.of(2025, 4, 10);
        Transaction existing = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum("fints:1647417865")
                .originalPayee("Old payee").purpose("Old purpose")
                .amount(BigDecimal.TEN).bookingDate(existingBookingDate)
                .valueDate(existingBookingDate).build());
        LocalDate updatedBookingDate = LocalDate.of(2025, 4, 11);
        bankingProtocol.transactions = List.of(Transaction.builder()
                .accountId(account.getId()).checksum("1647417865")
                .originalPayee("Updated payee").purpose("Updated purpose")
                .amount(new BigDecimal("20.00")).bookingDate(updatedBookingDate)
                .valueDate(updatedBookingDate).build());

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        List<Transaction> stored = transactionService.getTransactionsByAccount(account.getId());
        Transaction updatedExisting = stored.stream()
                .filter(transaction -> existing.getId().equals(transaction.getId())).findFirst().orElseThrow();
        assertEquals(0, result.syncLog().getNewCount());
        assertEquals(1, result.syncLog().getSkippedCount());
        assertEquals(1, stored.size());
        assertEquals("Updated payee", updatedExisting.getOriginalPayee());
        assertEquals(new BigDecimal("20.00"), updatedExisting.getAmount());
        assertEquals(updatedBookingDate, updatedExisting.getBookingDate());
    }

    @Test
    void checksumMismatchStillFallsBackToFieldMatching() {
        BankAccount account = createAccount();
        String existingCheck = "different-checksum";
        transactionService.createTransaction(
                Transaction.builder().id(99L).accountId(account.getId())
                        .checksum(existingCheck)
                        .originalPayee("Shop").purpose("Groceries")
                        .amount(BigDecimal.TEN)
                        .bookingDate(LocalDate.of(2026, 1, 1)).valueDate(LocalDate.of(2026, 1, 1))
                        .build());
        Transaction received = Transaction.builder().accountId(account.getId())
                .checksum("other-checksum")
                .originalPayee("Shop").purpose("Groceries")
                .amount(BigDecimal.TEN)
                .bookingDate(LocalDate.of(2026, 1, 1)).valueDate(LocalDate.of(2026, 1, 1))
                .endToEndId(null)
                .build();
        bankingProtocol.transactions = List.of(received);

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(0, result.syncLog().getNewCount());
    }

    @Test
    void syncResultCarriesFetchedBookingDateRange() {
        BankAccount account = createAccount();
        bankingProtocol.transactions = List.of(
                transaction(account.getId(), "first", "First"),
                transaction(account.getId(), "last", "Last"));
        // Set explicit booking dates — default is today for both.
        java.lang.reflect.Field dateField;
        try {
            dateField = Transaction.class.getDeclaredField("bookingDate");
            dateField.setAccessible(true);
            dateField.set(bankingProtocol.transactions.get(0), LocalDate.of(2026, 3, 1));
            dateField.set(bankingProtocol.transactions.get(1), LocalDate.of(2026, 3, 20));
        } catch (Exception e) {
            throw new AssertionError(e);
        }

        SyncResult result = syncService.syncAccount(account.getId(), "1234");

        assertEquals(LocalDate.of(2026, 3, 1), result.minFetchedBookingDate());
        assertEquals(LocalDate.of(2026, 3, 20), result.maxFetchedBookingDate());
    }

    @Test
    void syncActivityLogIncludesFetchedCountsAndBookingDateCoverage() {
        BankAccount account = createAccount();
        LocalDate firstDate = LocalDate.of(2025, 4, 10);
        LocalDate secondDate = LocalDate.of(2025, 4, 12);
        transactionService.createTransaction(Transaction.builder().accountId(account.getId())
                .checksum("known").originalPayee("Existing")
                .amount(BigDecimal.TEN).bookingDate(secondDate).valueDate(secondDate).build());
        bankingProtocol.transactions = List.of(
                Transaction.builder().accountId(account.getId()).checksum("new")
                        .originalPayee("New").amount(BigDecimal.TEN)
                        .bookingDate(firstDate).valueDate(firstDate).build(),
                Transaction.builder().accountId(account.getId()).checksum("known")
                        .originalPayee("Existing").amount(BigDecimal.TEN)
                        .bookingDate(secondDate).valueDate(secondDate).build());

        syncService.syncAccount(account.getId(), "1234");

        ActivityLog syncActivity = persistence.root().getActivityLogs().stream()
                .filter(activity -> activity.getAction() == ActivityAction.SYNC)
                .reduce((first, second) -> second).orElseThrow();
        assertTrue(syncActivity.getDescription().startsWith(
                "Bank sync completed.\n[FINTRAX_SYNC_DETAILS]\n"));
        assertTrue(syncActivity.getDescription().contains("Transactions fetched: 2"));
        assertTrue(syncActivity.getDescription().contains("Newly imported: 1"));
        assertTrue(syncActivity.getDescription().contains("Already known: 1"));
        assertTrue(syncActivity.getDescription().contains("Fetched date range: 2025-04-10 to 2025-04-12"));
        assertFalse(syncActivity.getDescription().contains("2025-04-10=1"));
        assertFalse(syncActivity.getDescription().contains("2025-04-12=1"));
    }

    private BankAccount createAccount() {
        return accountService.createAccount("DE89370400440532013000", null, "Bank", "User",
                AccountType.GIRO, null);
    }

    private Transaction transaction(Long accountId, String checksum, String payee) {
        return Transaction.builder().accountId(accountId).checksum(checksum).originalPayee(payee)
                .amount(BigDecimal.TEN).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build();
    }

    private static final class FakeBankingProtocol implements BankingProtocol {
        private List<Transaction> transactions = List.of();

        private BigDecimal accountBalance;

        private LocalDateTime balanceDate;

        private BankingException failure;

        private int fetchCount;

        @Override
        public List<Transaction> fetchTransactions(BankAccount account, String pin) throws BankingException {
            if (failure != null) throw failure;

            return transactions;
        }

        @Override
        public BankingSyncData fetchSyncData(BankAccount account, String pin) throws BankingException {
            fetchCount++;

            return new BankingSyncData(fetchTransactions(account, pin), accountBalance, balanceDate);
        }

        @Override
        public boolean validatePin(BankAccount account, String pin) {
            return true;
        }

        @Override
        public String getProtocolName() {
            return "test";
        }
    }
}
