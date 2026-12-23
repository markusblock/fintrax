package org.fintrax.service;

import lombok.extern.slf4j.Slf4j;
import org.fintrax.config.I18n;
import org.fintrax.fintx.BankingException;
import org.fintrax.fintx.BankingProtocol;
import org.fintrax.fintx.BankingSyncData;
import org.fintrax.model.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SyncService {
    private static final long DEMO_SYNC_STAGE_DELAY_MILLIS = 1_000;
    private static final long DEMO_SYNC_CANCELLATION_POLL_MILLIS = 100;
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final String ACTIVITY_DETAILS_MARKER = "\n[FINTRAX_SYNC_DETAILS]\n";
    private static final String DIAGNOSTIC_DETAILS_MARKER = "\n[FINTRAX_SYNC_DIAGNOSTICS]\n";
    private final PersistenceService persistence;
    private final BankingProtocol bankingProtocol;
    private final TransactionService transactionService;
    private final AccountService accountService;
    private final ActivityLogger activityLogger;
    private final BankService bankService;
    private final DemoProfileService demoProfileService;
    private final AtomicInteger activeSyncs = new AtomicInteger();
    private long nextId = 1;

    @Autowired
    public SyncService(PersistenceService persistence, BankingProtocol bankingProtocol,
                       TransactionService transactionService, AccountService accountService,
                       ActivityLogger activityLogger, BankService bankService,
                       DemoProfileService demoProfileService) {
        this.persistence = persistence;
        this.bankingProtocol = bankingProtocol;
        this.transactionService = transactionService;
        this.accountService = accountService;
        this.activityLogger = activityLogger;
        this.bankService = bankService;
        this.demoProfileService = demoProfileService;
        initializeNextId();
    }

    public SyncService(PersistenceService persistence, BankingProtocol bankingProtocol,
                       TransactionService transactionService, AccountService accountService,
                       ActivityLogger activityLogger, BankService bankService) {
        this(persistence, bankingProtocol, transactionService, accountService, activityLogger,
                bankService, null);
    }

    public SyncService(PersistenceService persistence, BankingProtocol bankingProtocol,
                       TransactionService transactionService, AccountService accountService,
                       ActivityLogger activityLogger) {
        this(persistence, bankingProtocol, transactionService, accountService, activityLogger,
                (BankService) null, null);
    }

    private void initializeNextId() {
        nextId = persistence.root().getSyncLogs().stream()
                .mapToLong(SyncLog::getId)
                .max()
                .orElse(0) + 1;
    }

    public synchronized SyncResult syncAccount(Long accountId, String pin) {
        return syncAccount(accountId, pin, null);
    }

    public synchronized SyncResult syncAccount(Long accountId, String pin, Consumer<SyncProgress> progress) {
        return syncAccount(accountId, pin, progress, () -> false);
    }

    public synchronized SyncResult syncAccount(Long accountId, String pin, Consumer<SyncProgress> progress,
                                               BooleanSupplier cancellationRequested) {
        activeSyncs.incrementAndGet();
        try {
            return syncAccountInternal(accountId, pin, progress, cancellationRequested);
        } finally {
            activeSyncs.decrementAndGet();
        }
    }

    public boolean isSyncing() {
        return activeSyncs.get() > 0;
    }

    private SyncResult syncAccountInternal(Long accountId, String pin, Consumer<SyncProgress> progress,
                                           BooleanSupplier cancellationRequested) {
        BankAccount account = persistence.findAccount(accountId);
        if (account == null) {
            throw new IllegalArgumentException("Account not found: " + accountId);
        }
        if (account.isSyncExcluded()) {
            throw new IllegalStateException("Bank sync is disabled for account: " + accountId);
        }
        boolean demoMode = demoProfileService != null && demoProfileService.isDemoMode();
        if (!demoMode && (pin == null || pin.isBlank())) {
            throw new IllegalArgumentException("A PIN is required for each bank sync.");
        }

        SyncLog syncLog = SyncLog.builder()
                .id(nextId++)
                .bankAccountId(accountId)
                .startedAt(LocalDateTime.now(ZoneId.systemDefault()))
                .status(SyncStatus.PARTIAL)
                .stage(SyncStage.CONNECTION)
                .build();
        persistence.root().getSyncLogs().add(syncLog);
        persistence.save(persistence.root().getSyncLogs());
        reportProgress(progress, accountId, SyncStage.CONNECTION, 0, 0, 0);

        AtomicReference<SyncDiagnostics> diagnostics = new AtomicReference<>(SyncDiagnostics.empty());

        ImportCounts importCounts = new ImportCounts();
        AtomicReference<SyncStage> currentStage = new AtomicReference<>(SyncStage.CONNECTION);
        int downloadedCount = 0;
        boolean authenticationFailed = false;
        DemoProfileService.FeedBatch demoBatch = null;
        try {
            throwIfCancelled(cancellationRequested);
            if (demoMode) {
                waitForDemoSyncStage(cancellationRequested);
            }
            BankingSyncData syncData;
            if (demoMode) {
                currentStage.set(SyncStage.AUTHENTICATION);
                syncLog.setStage(currentStage.get());
                reportProgress(progress, accountId, currentStage.get(), 0, 0, 0);
                waitForDemoSyncStage(cancellationRequested);
                demoBatch = demoProfileService.nextBatch(account, syncLog.getStartedAt());
                currentStage.set(SyncStage.DATA_RETRIEVAL);
                syncLog.setStage(currentStage.get());
                reportProgress(progress, accountId, currentStage.get(), 0, 0, 0);
                syncData = new BankingSyncData(demoBatch.transactions(), null, null);
            } else {
                syncData = fetchBankSyncData(account, pin, currentStage, progress, cancellationRequested);
            }
            currentStage.set(SyncStage.DATA_RETRIEVAL);
            syncLog.setStage(currentStage.get());
            if (syncData == null || syncData.transactions() == null) {
                throw new BankingException(BankingException.FailureReason.INCOMPLETE_RESPONSE, currentStage.get(),
                        "Bank returned no complete transaction response.");
            }
            throwIfCancelled(cancellationRequested);
            List<Transaction> fetchedTransactions = syncData.transactions();
            downloadedCount = fetchedTransactions.size();
            reportProgress(progress, accountId, SyncStage.DATA_RETRIEVAL, downloadedCount, 0, 0);
            if (demoMode) {
                waitForDemoSyncStage(cancellationRequested);
            }
            validateFetchedTransactions(accountId, fetchedTransactions, currentStage, cancellationRequested);

            SyncDiagnostics fetchedDiagnostics = SyncDiagnostics.from(fetchedTransactions);
            diagnostics.set(fetchedDiagnostics);
            log.info("Sync account {}: {} transactions fetched ({} with checksum, {} without), "
                    + "date range {} to {}; fetched by booking date: {}",
                    accountId, downloadedCount, fetchedDiagnostics.withChecksumCount(),
                    downloadedCount - fetchedDiagnostics.withChecksumCount(),
                    fetchedDiagnostics.dateRangeStart(), fetchedDiagnostics.dateRangeEnd(),
                    fetchedDiagnostics.bookingDateCountsSummary());
            currentStage.set(SyncStage.DATA_IMPORT);
            syncLog.setStage(currentStage.get());
            importFetchedTransactions(accountId, syncData, importCounts, syncLog, currentStage,
                    progress, cancellationRequested);
            if (demoMode) {
                waitForDemoSyncStage(cancellationRequested);
            }
            recordSuccessfulSync(accountId, syncLog, downloadedCount, importCounts, progress,
                    fetchedDiagnostics);
            if (demoBatch != null) {
                demoProfileService.completeBatch(accountId, demoBatch.nextCursor());
            }
        } catch (Exception e) {
            if (isCancellationRequested(cancellationRequested)) {
                SyncDiagnostics fetchedDiagnostics = diagnostics.get();
                syncLog.setCompletedAt(LocalDateTime.now(ZoneId.systemDefault()));
                syncLog.setStatus(SyncStatus.PARTIAL);
                syncLog.setStage(currentStage.get());
                syncLog.setNewCount(importCounts.newCount());
                syncLog.setSkippedCount(importCounts.knownCount());
                syncLog.setMinFetchedDate(fetchedDiagnostics.minBookingDate());
                syncLog.setMaxFetchedDate(fetchedDiagnostics.maxBookingDate());
                syncLog.setErrorMessage(I18n.get("message.sync.cancelled"));
                persistence.save(syncLog);
                String summary = activitySyncSummary("cancelled", downloadedCount, importCounts,
                        fetchedDiagnostics);
                activityLogger.log(ActivityAction.SYNC, EntityType.ACCOUNT, accountId, summary);
                log.info("Bank sync cancelled for account {}: {} fetched, {} new, {} already known; "
                                + "booking dates {} to {}; import outcomes by date: {}",
                        accountId, downloadedCount, importCounts.newCount(), importCounts.knownCount(),
                        fetchedDiagnostics.dateRangeStart(), fetchedDiagnostics.dateRangeEnd(),
                        importCounts.bookingDateOutcomeSummary(fetchedDiagnostics));
            } else {
                authenticationFailed = isAuthenticationFailure(e);
                recordFailedSync(accountId, syncLog, e, failureStage(e, currentStage.get()),
                        downloadedCount, importCounts, diagnostics.get());
            }
        }

        return new SyncResult(syncLog, importCounts.newTransactionIds(), authenticationFailed,
                diagnostics.get().minBookingDate(), diagnostics.get().maxBookingDate());
    }

    private BankingSyncData fetchBankSyncData(BankAccount account, String pin,
                                               AtomicReference<SyncStage> currentStage,
                                               Consumer<SyncProgress> progress,
                                               BooleanSupplier cancellationRequested) throws BankingException {
        Bank bank = bankService == null ? null : bankService.getBankForAccount(account).orElse(null);
        if (bankService != null && bank == null) {
            throw new BankingException(BankingException.FailureReason.MISSING_BANK_PROFILE,
                    SyncStage.CONNECTION, "No bank profile is linked to this account.");
        }
        if (bank != null && (bank.getFintsUserId() == null || bank.getFintsUserId().isBlank())) {
            throw new BankingException(BankingException.FailureReason.MISSING_USER_ID,
                    SyncStage.AUTHENTICATION, "FinTS user ID is missing from the bank profile.");
        }

        currentStage.set(SyncStage.AUTHENTICATION);
        reportProgress(progress, account.getId(), currentStage.get(), 0, 0, 0);
        Consumer<SyncStage> bankingProgress = stage -> {
            currentStage.set(stage);
            reportProgress(progress, account.getId(), stage, 0, 0, 0);
        };
        throwIfCancelled(cancellationRequested);
        return bankService == null
                ? bankingProtocol.fetchSyncData(account, pin, bankingProgress)
                : bankingProtocol.fetchSyncData(account, bank, pin, bankingProgress);
    }

    private void validateFetchedTransactions(Long accountId, List<Transaction> fetchedTransactions,
                                              AtomicReference<SyncStage> currentStage,
                                              BooleanSupplier cancellationRequested) throws BankingException {
        for (Transaction fetched : fetchedTransactions) {
            throwIfCancelled(cancellationRequested);
            if (fetched == null || (fetched.getAccountId() != null && !accountId.equals(fetched.getAccountId()))) {
                throw new BankingException(BankingException.FailureReason.ACCOUNT_MISMATCH,
                        currentStage.get(), "Bank returned transaction data for an unexpected account.");
            }
            fetched.setAccountId(accountId);
        }
    }

    private void importFetchedTransactions(Long accountId, BankingSyncData syncData,
                                           ImportCounts importCounts, SyncLog syncLog,
                                           AtomicReference<SyncStage> currentStage,
                                           Consumer<SyncProgress> progress,
                                           BooleanSupplier cancellationRequested) {
        boolean demoSync = demoProfileService != null && demoProfileService.isDemoMode();
        List<Transaction> fetchedTransactions = syncData.transactions();
        int downloadedCount = fetchedTransactions.size();
        currentStage.set(SyncStage.DATA_IMPORT);
        syncLog.setStage(currentStage.get());
        reportProgress(progress, accountId, currentStage.get(), downloadedCount, 0, 0);
        List<Transaction> localTransactions = new ArrayList<>(transactionService.getTransactionsByAccount(accountId));
        Set<Transaction> matchedTransactions = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Transaction fetched : fetchedTransactions) {
            throwIfCancelled(cancellationRequested);
            List<TransactionMatch> matchingCandidates = new ArrayList<>();
            for (Transaction candidate : localTransactions) {
                if (matchedTransactions.contains(candidate) && !sameChecksum(candidate, fetched)) {
                    continue;
                }
                TransactionMatch match = matchCandidate(candidate, fetched);
                if (match != null) {
                    matchingCandidates.add(match);
                }
            }

            List<TransactionMatch> checksumMatches = matchingCandidates.stream()
                    .filter(TransactionMatch::checksumMatch)
                    .toList();
            List<TransactionMatch> preferredCandidates = checksumMatches.isEmpty()
                    ? matchingCandidates : checksumMatches;
            Transaction existing = preferredCandidates.size() == 1
                    ? preferredCandidates.getFirst().transaction() : null;
            boolean ambiguousMatch = preferredCandidates.size() > 1;

            if (ambiguousMatch) {
                log.warn("Multiple possible bank transaction matches for account {} on {} ({} candidates); "
                                + "importing as new",
                        accountId, fetched.getBookingDate(), preferredCandidates.size());
            }

            if (existing == null) {
                LocalDateTime createdAt = fetched.getCreatedAt();
                LocalDateTime updatedAt = fetched.getUpdatedAt();
                Transaction created = transactionService.createTransaction(fetched);
                if (demoSync) {
                    created.setCreatedAt(createdAt);
                    created.setUpdatedAt(updatedAt);
                    persistence.save(created);
                }
                localTransactions.add(created);
                matchedTransactions.add(created);
                importCounts.addNew(created.getId(), fetched.getBookingDate());
            } else {
                transactionService.updateFromBank(existing, fetched);
                if (demoSync) {
                    existing.setUpdatedAt(fetched.getUpdatedAt());
                    persistence.save(existing);
                }
                matchedTransactions.add(existing);
                importCounts.markKnown(fetched.getBookingDate());
            }
            reportProgress(progress, accountId, SyncStage.DATA_IMPORT, downloadedCount,
                    importCounts.newCount(), importCounts.knownCount());
        }

        List<Long> stalePendingIds = localTransactions.stream()
                .filter(transaction -> !transaction.isBooked())
                .filter(transaction -> !matchedTransactions.contains(transaction))
                .map(Transaction::getId)
                .filter(Objects::nonNull)
                .toList();
        throwIfCancelled(cancellationRequested);
        transactionService.deleteTransactions(stalePendingIds);
        if (syncData.accountBalance() != null) {
            accountService.updateBalance(accountId, syncData.accountBalance(), syncData.balanceDate());
        }
    }

    private void recordSuccessfulSync(Long accountId, SyncLog syncLog, int downloadedCount,
                                      ImportCounts importCounts, Consumer<SyncProgress> progress,
                                      SyncDiagnostics diagnostics) {
        LocalDateTime completedAt = LocalDateTime.now(ZoneId.systemDefault());
        syncLog.setCompletedAt(completedAt);
        syncLog.setStatus(SyncStatus.SUCCESS);
        syncLog.setStage(SyncStage.COMPLETE);
        syncLog.setNewCount(importCounts.newCount());
        syncLog.setSkippedCount(importCounts.knownCount());
        syncLog.setMinFetchedDate(diagnostics.minBookingDate());
        syncLog.setMaxFetchedDate(diagnostics.maxBookingDate());
        accountService.updateLastSync(accountId, completedAt);
        persistence.save(syncLog);
        reportProgress(progress, accountId, SyncStage.COMPLETE, downloadedCount,
                importCounts.newCount(), importCounts.knownCount());
        activityLogger.log(ActivityAction.SYNC, EntityType.ACCOUNT, accountId,
                activitySyncSummary("completed", downloadedCount, importCounts, diagnostics));
        log.info("Sync account {} completed: {} new transactions imported, {} already known",
                accountId, importCounts.newCount(), importCounts.knownCount());
        log.info("Sync account {} import outcomes by booking date: {}", accountId,
                importCounts.bookingDateOutcomeSummary(diagnostics));
    }

    private void recordFailedSync(Long accountId, SyncLog syncLog, Exception exception, SyncStage stage,
                                  int downloadedCount, ImportCounts importCounts,
                                  SyncDiagnostics diagnostics) {
        syncLog.setCompletedAt(LocalDateTime.now(ZoneId.systemDefault()));
        syncLog.setStatus(SyncStatus.FAILED);
        syncLog.setStage(stage);
        syncLog.setErrorMessage(safeFailureMessage(exception));
        syncLog.setMinFetchedDate(diagnostics.minBookingDate());
        syncLog.setMaxFetchedDate(diagnostics.maxBookingDate());
        persistence.save(syncLog);
        activityLogger.log(ActivityAction.SYNC, EntityType.ACCOUNT, accountId,
                activitySyncSummary("failed", downloadedCount, importCounts, diagnostics)
                        + "\n\n" + detailedFailureMessage(stage, exception));
        log.error("Bank sync failed for account {} [{}], {} fetched, {} new, {} already known; "
                        + "booking dates {} to {}; fetched by booking date: {}; import outcomes by date: {}\n{}",
                accountId, failureReason(exception), downloadedCount, importCounts.newCount(),
                importCounts.knownCount(), diagnostics.dateRangeStart(), diagnostics.dateRangeEnd(),
                diagnostics.bookingDateCountsSummary(), importCounts.bookingDateOutcomeSummary(diagnostics),
                redactedStackTrace(exception));
    }

    private String activitySyncSummary(String status, int downloadedCount, ImportCounts importCounts,
                                       SyncDiagnostics diagnostics) {
        String headline = I18n.get("activity.sync.headline", I18n.get("activity.sync.status." + status));
        String details = I18n.get("activity.sync.details",
                downloadedCount, importCounts.newCount(), importCounts.knownCount(),
                diagnostics.dateRangeStart(), diagnostics.dateRangeEnd());
        return headline + ACTIVITY_DETAILS_MARKER + details;
    }

    private void reportProgress(Consumer<SyncProgress> progress, Long accountId, SyncStage stage,
                                int downloadedCount, int importedCount, int alreadyKnownCount) {
        if (progress != null) {
            progress.accept(new SyncProgress(accountId, stage, downloadedCount, importedCount, alreadyKnownCount));
        }
    }

    private void throwIfCancelled(BooleanSupplier cancellationRequested) {
        if (isCancellationRequested(cancellationRequested)) {
            throw new CancellationException("Bank sync cancelled");
        }
    }

    private void waitForDemoSyncStage(BooleanSupplier cancellationRequested) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(DEMO_SYNC_STAGE_DELAY_MILLIS);
        while (true) {
            throwIfCancelled(cancellationRequested);
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0) {
                return;
            }
            long pollNanos = TimeUnit.MILLISECONDS.toNanos(DEMO_SYNC_CANCELLATION_POLL_MILLIS);
            try {
                TimeUnit.NANOSECONDS.sleep(Math.min(remainingNanos, pollNanos));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new CancellationException("Bank sync cancelled");
            }
        }
    }

    private boolean isCancellationRequested(BooleanSupplier cancellationRequested) {
        return (cancellationRequested != null && cancellationRequested.getAsBoolean())
                || Thread.currentThread().isInterrupted();
    }

    private TransactionMatch matchCandidate(Transaction stored, Transaction received) {
        String storedChecksum = normalizeChecksum(stored.getChecksum());
        String receivedChecksum = normalizeChecksum(received.getChecksum());
        if (storedChecksum != null && receivedChecksum != null) {
            if (storedChecksum.equals(receivedChecksum)) {
                return new TransactionMatch(stored, true);
            }
            return matchesByFields(stored, received)
                    ? new TransactionMatch(stored, false)
                    : null;
        }

        return matchesByFields(stored, received)
                ? new TransactionMatch(stored, false)
                : null;
    }

    private boolean matchesByFields(Transaction stored, Transaction received) {
        return java.util.Objects.equals(stored.getBookingDate(), received.getBookingDate())
                && stored.getAmount() != null
                && received.getAmount() != null
                && stored.getAmount().compareTo(received.getAmount()) == 0
                && normalizeText(stored.getOriginalPayee()).equals(normalizeText(received.getOriginalPayee()))
                && normalizePurpose(stored.getPurpose()).equals(normalizePurpose(received.getPurpose()))
                && referencesCompatible(stored.getEndToEndId(), received.getEndToEndId())
                && referencesCompatible(stored.getMandateId(), received.getMandateId())
                && referencesCompatible(stored.getCreditorId(), received.getCreditorId());
    }

    private String normalizePurpose(String value) {
        return WHITESPACE_PATTERN.matcher(normalizeText(value)).replaceAll("");
    }

    private boolean referencesCompatible(String stored, String received) {
        String normalizedStored = normalizeText(stored);
        String normalizedReceived = normalizeText(received);
        return normalizedStored.isEmpty() || normalizedReceived.isEmpty()
                || normalizedStored.equals(normalizedReceived);
    }

    private boolean sameChecksum(Transaction first, Transaction second) {
        String firstChecksum = normalizeChecksum(first.getChecksum());
        return firstChecksum != null && firstChecksum.equals(normalizeChecksum(second.getChecksum()));
    }

    private String normalizeChecksum(String checksum) {
        if (checksum == null || checksum.isBlank()) {
            return null;
        }
        String result = checksum.trim();
        // Hibiscus stores plain BigIntegers; FinTS source prefixes with "fints:"
        if (result.regionMatches(true, 0, "fints:", 0, 6)) {
            result = result.substring(6).trim();
        }
        return "NONREF".equalsIgnoreCase(result) ? null : result;
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private String safeFailureMessage(Exception exception) {
        if (isAuthenticationFailure(exception)) {
            return I18n.get("message.sync.authenticationFailed");
        }
        if (exception instanceof BankingException bankingException) {
            if (bankingException.getFailureReason() == BankingException.FailureReason.MISSING_BANK_PROFILE) {
                return I18n.get("message.sync.bankProfileMissing");
            }
            if (bankingException.getFailureReason() == BankingException.FailureReason.MISSING_USER_ID) {
                return I18n.get("message.sync.userIdMissing");
            }
        }
        BankingException.FailureReason reason = failureReason(exception);
        String causeType = rootCauseType(exception);
        if (reason == BankingException.FailureReason.TAN_REQUIRED) {
            return I18n.get("message.sync.tanRequiredDiagnostic", causeType);
        }
        return I18n.get("message.sync.failedDiagnostic", reason.name(), causeType);
    }

    private boolean isAuthenticationFailure(Exception exception) {
        return exception instanceof BankingException bankingException
                && bankingException.getFailureReason() == BankingException.FailureReason.AUTHENTICATION_FAILED;
    }

    private SyncStage failureStage(Exception exception, SyncStage currentStage) {
        if (exception instanceof BankingException bankingException) {
            if (bankingException.getSyncStage() != null) {
                return bankingException.getSyncStage();
            }
            return switch (bankingException.getFailureReason()) {
                case TAN_REQUIRED, AUTHENTICATION_FAILED -> SyncStage.AUTHENTICATION;
                case BANK_REJECTED, INCOMPLETE_RESPONSE, MAPPING_FAILED, ACCOUNT_MISMATCH -> SyncStage.DATA_RETRIEVAL;
                default -> currentStage;
            };
        }
        return currentStage;
    }

    private String detailedFailureMessage(SyncStage stage, Exception exception) {
        String stageLabel = I18n.get("sync.failureStage." + stage.name());
        String reason = failureReason(exception).name();
        String causeType = rootCauseType(exception);
        String diagnostics = DIAGNOSTIC_DETAILS_MARKER + I18n.get("activity.sync.stackTraceHeader")
                + "\n" + redactedStackTrace(exception);
        return I18n.get("activity.sync.failureDetails", stageLabel, reason, causeType,
                diagnostics);
    }

    private BankingException.FailureReason failureReason(Throwable error) {
        return error instanceof BankingException bankingException
                ? bankingException.getFailureReason() : BankingException.FailureReason.UNKNOWN;
    }

    private Throwable rootCause(Throwable error) {
        Throwable cause = error;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        while (cause.getCause() != null && seen.add(cause) && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    private String rootCauseType(Throwable error) {
        if (error instanceof BankingException && error.getCause() == null) {
            return "BankResponse";
        }
        return rootCause(error).getClass().getSimpleName();
    }

    private String redactedStackTrace(Throwable error) {
        StringBuilder stackTrace = new StringBuilder();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable cause = error;
        while (cause != null && seen.add(cause)) {
            if (!stackTrace.isEmpty()) {
                stackTrace.append("\nCaused by: ");
            }
            stackTrace.append(cause.getClass().getName());
            for (StackTraceElement frame : cause.getStackTrace()) {
                stackTrace.append("\n\tat ").append(frame);
            }
            cause = cause.getCause();
        }
        return stackTrace.toString();
    }

    private static final class ImportCounts {
        private final List<Long> newTransactionIds = new ArrayList<>();
        private final Map<LocalDate, Integer> processedByDate = new TreeMap<>();
        private final Map<LocalDate, Integer> newByDate = new TreeMap<>();
        private final Map<LocalDate, Integer> knownByDate = new TreeMap<>();
        private int newCount;
        private int knownCount;
        private int undatedProcessedCount;
        private int undatedNewCount;
        private int undatedKnownCount;

        private void addNew(Long transactionId, LocalDate bookingDate) {
            newTransactionIds.add(transactionId);
            newCount++;
            if (bookingDate == null) {
                undatedProcessedCount++;
                undatedNewCount++;
            } else {
                processedByDate.merge(bookingDate, 1, Integer::sum);
                newByDate.merge(bookingDate, 1, Integer::sum);
            }
        }

        private void markKnown(LocalDate bookingDate) {
            knownCount++;
            if (bookingDate == null) {
                undatedProcessedCount++;
                undatedKnownCount++;
            } else {
                processedByDate.merge(bookingDate, 1, Integer::sum);
                knownByDate.merge(bookingDate, 1, Integer::sum);
            }
        }

        private int newCount() {
            return newCount;
        }

        private int knownCount() {
            return knownCount;
        }

        private List<Long> newTransactionIds() {
            return List.copyOf(newTransactionIds);
        }

        private String bookingDateOutcomeSummary(SyncDiagnostics diagnostics) {
            String dated = diagnostics.bookingDateCounts().entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue() + " fetched/"
                            + processedByDate.getOrDefault(entry.getKey(), 0) + " processed ("
                            + newByDate.getOrDefault(entry.getKey(), 0) + " new, "
                            + knownByDate.getOrDefault(entry.getKey(), 0) + " already known)")
                    .collect(java.util.stream.Collectors.joining(", "));
            String undated = diagnostics.undatedCount() == 0 ? ""
                    : I18n.get("activity.sync.undated") + "=" + diagnostics.undatedCount()
                            + " fetched/" + undatedProcessedCount + " processed (" + undatedNewCount
                            + " new, " + undatedKnownCount + " already known)";
            if (dated.isEmpty()) {
                return undated.isEmpty() ? I18n.get("activity.sync.noFetchedDates") : undated;
            }
            return undated.isEmpty() ? dated : dated + ", " + undated;
        }
    }

    private record TransactionMatch(Transaction transaction, boolean checksumMatch) {
    }

    private record SyncDiagnostics(int withChecksumCount, int undatedCount, LocalDate minBookingDate,
                                   LocalDate maxBookingDate, Map<LocalDate, Long> bookingDateCounts) {
        private SyncDiagnostics {
            bookingDateCounts = Collections.unmodifiableMap(new TreeMap<>(bookingDateCounts));
        }

        private static SyncDiagnostics empty() {
            return new SyncDiagnostics(0, 0, null, null, Map.of());
        }

        private static SyncDiagnostics from(List<Transaction> transactions) {
            int withChecksum = 0;
            int undated = 0;
            TreeMap<LocalDate, Long> countsByDate = new TreeMap<>();
            for (Transaction transaction : transactions) {
                if (transaction.getChecksum() != null && !transaction.getChecksum().isBlank()) {
                    withChecksum++;
                }
                if (transaction.getBookingDate() != null) {
                    countsByDate.merge(transaction.getBookingDate(), 1L, Long::sum);
                } else {
                    undated++;
                }
            }
            return countsByDate.isEmpty()
                    ? new SyncDiagnostics(withChecksum, undated, null, null, Map.of())
                    : new SyncDiagnostics(withChecksum, undated, countsByDate.firstKey(),
                            countsByDate.lastKey(), countsByDate);
        }

        private String dateRangeStart() {
            return minBookingDate == null ? I18n.get("activity.sync.dateRangeUnavailable")
                    : minBookingDate.toString();
        }

        private String dateRangeEnd() {
            return maxBookingDate == null ? I18n.get("activity.sync.dateRangeUnavailable")
                    : maxBookingDate.toString();
        }

        private String bookingDateCountsSummary() {
            String dated = bookingDateCounts.entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue())
                    .collect(java.util.stream.Collectors.joining(", "));
            String undated = undatedCount == 0 ? ""
                    : I18n.get("activity.sync.undated") + "=" + undatedCount;
            if (dated.isEmpty()) {
                return undated.isEmpty() ? I18n.get("activity.sync.noFetchedDates") : undated;
            }
            return undated.isEmpty() ? dated : dated + ", " + undated;
        }
    }

    public List<SyncLog> getSyncLogs(Long accountId) {
        return persistence.root().getSyncLogs().stream()
                .filter(log -> log.getBankAccountId().equals(accountId))
                .toList();
    }
}
