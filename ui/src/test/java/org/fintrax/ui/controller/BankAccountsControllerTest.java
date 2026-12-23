package org.fintrax.ui.controller;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.fxml.FXMLLoader;
import org.fintrax.config.I18n;
import org.fintrax.fintx.BankingProtocol;
import org.fintrax.model.*;
import org.fintrax.service.ActivityLogger;
import org.fintrax.service.AccountService;
import org.fintrax.service.BankService;
import org.fintrax.service.CategoryService;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.RuleService;
import org.fintrax.service.SyncProgress;
import org.fintrax.service.SyncResult;
import org.fintrax.service.SyncService;
import org.fintrax.service.SettingsService;
import org.fintrax.service.TransactionService;
import org.fintrax.store.FintraxProperties;
import org.fintrax.ui.AbstractUITest;
import org.fintrax.ui.ViewLoader;
import org.fintrax.uitest.pom.AccountEditorPOM;
import org.fintrax.uitest.pom.BankAccountsViewPOM;
import org.fintrax.uitest.pom.RuleReviewDialogPOM;
import org.fintrax.uitest.pom.SyncProgressDialogPOM;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BankAccountsControllerTest extends AbstractUITest {
    private BankAccountsController controller;
    private BankAccountsViewPOM view;
    private Transaction newTransaction;
    private Transaction olderTransaction;
    private BankAccount account;
    private BankAccount failedAccount;

    @Override
    public void start(Stage stage) throws Exception {
        AccountService accountService = applicationContext.getBean(AccountService.class);
        CategoryService categoryService = applicationContext.getBean(CategoryService.class);
        RuleService ruleService = applicationContext.getBean(RuleService.class);
        account = accountService.createAccount("DE89370400440532013000", null,
                "Sync Bank", "User", AccountType.GIRO, null);
        failedAccount = accountService.createAccount("DE11111111111111111111", null,
                "Offline Bank", "User", AccountType.GIRO, null);
        Category category = categoryService.createCategory("Sync Category " + System.nanoTime(), null, null);
        ruleService.createRule("Sync Rule " + System.nanoTime(), List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME).operator(Operator.CONTAINS).value("SYNC").build()),
                List.of(RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(category.getId()).build()));
        olderTransaction = transaction("old-sync", "SYNC old");
        newTransaction = transaction("new-sync", "SYNC new");

        view = showView(stage, "bankAccounts", (root, reloader) -> new BankAccountsViewPOM(root, this));
        Parent root = initialRoot();
        controller = (BankAccountsController) root.getProperties().get(BankAccountsController.class.getName());
    }

    @Test
    void accountCardsUseDarkThemeSurfaceAndSecondaryTextColors() {
        view.applyTheme("dark");

        assertEquals(Color.web("#0d1117"), view.accountCardBackground(account.getId()));
        assertEquals(Color.web("#8b949e"), view.accountNameTextColor(account.getId()));
    }

    @Test
    void demoModeDisablesAddingBankAccounts() {
        SettingsService demoSettings = new SettingsService(persistenceService(),
                applicationContext.getBean(FintraxProperties.class)) {
            @Override
            public boolean isDemoMode() {
                return true;
            }
        };
        BankAccountsController demoController = new BankAccountsController(
                applicationContext.getBean(AccountService.class),
                applicationContext.getBean(BankService.class),
                applicationContext.getBean(SyncService.class),
                applicationContext.getBean(org.fintrax.fintx.PinStorage.class),
                applicationContext.getBean(ViewLoader.class),
                applicationContext.getBean(RuleService.class),
                applicationContext.getBean(CategoryService.class),
                applicationContext.getBean(org.fintrax.service.LabelService.class),
                demoSettings,
                applicationContext.getBean(NewTransactionState.class));
        AtomicReference<Boolean> addButtonDisabled = new AtomicReference<>();

        interact(() -> {
            FXMLLoader loader = new FXMLLoader(BankAccountsControllerTest.class
                    .getResource("/fxml/bankAccounts.fxml"));
            loader.setResources(I18n.getResourceBundle());
            loader.setControllerFactory(type -> demoController);
            try {
                Parent demoRoot = loader.load();
                addButtonDisabled.set(((Button) demoRoot.lookup("#addAccountButton")).isDisabled());
            } catch (java.io.IOException exception) {
                throw new IllegalStateException(exception);
            }
        });

        assertTrue(Boolean.TRUE.equals(addButtonDisabled.get()));
    }

    @Test
    void accountActionButtonsShowOnlyIconsAndRemainAccessible() {
        assertEquals(3, view.actionButtonCount(account.getId()));
        assertTrue(view.actionButtonsAreIconOnlyAndAccessible(account.getId()));
    }

    @Test
    void editingAccountUpdatesDetailsAndPreservesIdentityAndImportedState() {
        AccountService accountService = applicationContext.getBean(AccountService.class);
        LocalDateTime balanceDate = LocalDateTime.of(2025, 1, 2, 3, 4);
        LocalDateTime syncDate = LocalDateTime.of(2025, 2, 3, 4, 5);
        accountService.updateBalance(account.getId(), new BigDecimal("42.50"), balanceDate);
        accountService.updateLastSync(account.getId(), syncDate);
        LocalDateTime createdAt = account.getCreatedAt();
        BankService bankService = applicationContext.getBean(BankService.class);

        AccountEditorPOM editor = view.editAccount(account.getId());
        assertFalse(editor.syncExcluded());
        assertFalse(editor.isIbanEditable());
        assertFalse(editor.isCurrencyEditable());
        editor.setBankName("Updated Bank")
                .setBic("NEWBIC")
                .setAccountName("Updated account")
                .setAccountHolder("Updated holder")
                .setAccountType(AccountType.SAVINGS)
                .setComment("Updated comment")
                .setSyncExcluded(true)
                .save();

        BankAccount updated = accountService.getAccount(account.getId()).orElseThrow();
        assertEquals("Updated account", updated.getAccountName());
        assertEquals("Updated Bank", bankService.getBankForAccount(updated).orElseThrow().getName());
        assertEquals("NEWBIC", bankService.getBankForAccount(updated).orElseThrow().getBic());
        assertEquals("Updated holder", updated.getAccountHolder());
        assertEquals(AccountType.SAVINGS, updated.getAccountType());
        assertEquals("Updated comment", updated.getComment());
        assertEquals(account.getId(), updated.getId());
        assertEquals("DE89370400440532013000", updated.getIban());
        assertEquals("EUR", updated.getCurrency());
        assertEquals(new BigDecimal("42.50"), updated.getBalance());
        assertEquals(balanceDate, updated.getBalanceDate());
        assertEquals(syncDate, updated.getLastSyncAt());
        assertEquals(createdAt, updated.getCreatedAt());
        assertTrue(updated.isSyncExcluded());
        assertTrue(view.isSyncDisabled(account.getId()));
    }

    @Test
    void syncReportReviewsOnlyNewTransactions() {
        SyncLog syncLog = SyncLog.builder().bankAccountId(account.getId()).status(SyncStatus.SUCCESS)
                .newCount(1).skippedCount(1).build();
        SyncLog failedSyncLog = SyncLog.builder().bankAccountId(failedAccount.getId()).status(SyncStatus.FAILED)
                .errorMessage("bank unavailable").build();
        SyncResult successfulResult = new SyncResult(syncLog, List.of(newTransaction.getId()));
        SyncResult failedResult = new SyncResult(failedSyncLog, List.of());
        assertNotEquals(olderTransaction.getId(), newTransaction.getId());
        assertEquals(List.of(olderTransaction.getId(), newTransaction.getId()),
                applicationContext.getBean(TransactionService.class).getAllTransactions().stream()
                        .filter(transaction -> transaction.getId().equals(olderTransaction.getId())
                                || transaction.getId().equals(newTransaction.getId()))
                        .map(Transaction::getId).toList());
        assertEquals(1, applicationContext.getBean(RuleService.class)
                .previewRulesForTransactions(successfulResult.newTransactionIds(), true)
                .matchingTransactions().size());
        Platform.runLater(() -> controller.showSyncReport(List.of(successfulResult, failedResult), Map.of()));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(applicationContext.getBean(NewTransactionState.class)
                .isUnviewedNew(newTransaction.getId()));
        assertFalse(applicationContext.getBean(NewTransactionState.class)
                .isUnviewedNew(olderTransaction.getId()));

        SyncProgressDialogPOM syncReport = view.syncProgressDialog();
        syncReport.applyRules();
        WaitForAsyncUtils.waitForFxEvents();

        RuleReviewDialogPOM reviewDialog = view.ruleReviewDialog();
        assertEquals(List.of(newTransaction.getId()), reviewDialog.transactionIds());
        reviewDialog.cancel();
        WaitForAsyncUtils.waitForFxEvents();

        Transaction unchanged = applicationContext.getBean(TransactionService.class)
                .getTransaction(newTransaction.getId()).orElseThrow();
        assertNull(unchanged.getCategoryId());
        assertNull(applicationContext.getBean(TransactionService.class)
                .getTransaction(olderTransaction.getId()).orElseThrow().getCategoryId());
    }

    @Test
    void syncReportWithoutNewTransactionsDoesNotOfferRuleReview() {
        SyncLog syncLog = SyncLog.builder().bankAccountId(account.getId()).status(SyncStatus.SUCCESS)
                .newCount(0).skippedCount(1).build();
        SyncResult result = new SyncResult(syncLog, List.of());
        Platform.runLater(() -> controller.showSyncReport(List.of(result), Map.of()));
        WaitForAsyncUtils.waitForFxEvents();

        SyncProgressDialogPOM syncReport = view.syncProgressDialog();
        assertTrue(syncReport.isApplyRulesDisabled());
        syncReport.close();
    }

    @Test
    void syncAllSkipsRemainingAccountsAtBankAfterAuthenticationFailure() {
        Locale previousLocale = I18n.getCurrentLocale();
        I18n.setLocale(Locale.GERMAN);
        try {
            AccountService accountService = applicationContext.getBean(AccountService.class);
            BankService bankService = applicationContext.getBean(BankService.class);
            PersistenceService persistence = applicationContext.getBean(PersistenceService.class);
            ActivityLogger activityLogger = applicationContext.getBean(ActivityLogger.class);
            BankAccount otherBankAccount = accountService.createAccount("DE12500105170648489890", null,
                    "Other Bank", "User", AccountType.GIRO, null);
            account.setBankId(999L);
            failedAccount.setBankId(999L);
            otherBankAccount.setBankId(1000L);
            List<Long> attemptedAccountIds = new ArrayList<>();
            SyncService authenticationFailingSyncService = new SyncService(persistence,
                    applicationContext.getBean(BankingProtocol.class),
                    applicationContext.getBean(TransactionService.class), accountService, activityLogger, bankService) {
                @Override
                public synchronized SyncResult syncAccount(Long accountId, String pin,
                                                           java.util.function.Consumer<SyncProgress> progress,
                                                           java.util.function.BooleanSupplier cancellationRequested) {
                    attemptedAccountIds.add(accountId);
                    SyncLog log = SyncLog.builder().bankAccountId(accountId).status(SyncStatus.FAILED)
                            .stage(SyncStage.AUTHENTICATION)
                            .errorMessage(I18n.get("message.sync.authenticationFailed")).build();
                    return new SyncResult(log, List.of(), true);
                }
            };
            BankAccountsController batchController = new BankAccountsController(accountService, bankService,
                    authenticationFailingSyncService, applicationContext.getBean(org.fintrax.fintx.PinStorage.class),
                    applicationContext.getBean(ViewLoader.class), applicationContext.getBean(RuleService.class),
                    applicationContext.getBean(CategoryService.class), applicationContext.getBean(
                            org.fintrax.service.LabelService.class), applicationContext.getBean(
                            org.fintrax.service.SettingsService.class),
                    applicationContext.getBean(NewTransactionState.class));
            List<SyncProgressDialog.Account> progressAccounts = List.of(
                    new SyncProgressDialog.Account(account.getId(), "Sync Bank", ""),
                    new SyncProgressDialog.Account(failedAccount.getId(), "Offline Bank", ""),
                    new SyncProgressDialog.Account(otherBankAccount.getId(), "Other Bank", ""));
            AtomicBoolean completed = new AtomicBoolean();
            List<SyncResult> results = new ArrayList<>();
            Map<Long, String> failures = new LinkedHashMap<>();
            AtomicReference<SyncProgressDialog> progressDialogRef = new AtomicReference<>();

            view.onFxThread(() -> {
                SyncProgressDialog progressDialog = new SyncProgressDialog(
                        view.ownerWindow());
                progressDialogRef.set(progressDialog);
                progressDialog.show(progressAccounts);
                completed.set(batchController.syncBatchAccounts(
                        new BankAccountsController.SyncBatch(List.of(account, failedAccount, otherBankAccount),
                                Map.of("bank:999", "wrong-pin", "bank:1000", "other-pin")),
                        progressDialog, new AtomicBoolean(), results, failures));
            });

            assertTrue(completed.get());
            assertEquals(List.of(account.getId(), otherBankAccount.getId()), attemptedAccountIds);
            assertEquals(2, results.size());
            assertFalse(failures.containsKey(failedAccount.getId()));

            SyncProgressDialogPOM progressView = view.syncProgressDialog();
            String authenticationMessage = I18n.get("message.sync.authenticationFailed");
            String skippedMessage = I18n.get("message.sync.skippedAfterAuthenticationFailure");
            String skippedLabel = I18n.get("message.sync.progress.skipped");
            assertFalse(authenticationMessage.startsWith("!"));
            assertFalse(skippedMessage.startsWith("!"));
            assertFalse(skippedLabel.startsWith("!"));
            assertEquals(authenticationMessage, progressView.accountDetailText(account.getId()));
            assertEquals(I18n.get("message.sync.progress.failed"), progressView.accountResultText(account.getId()));
            assertEquals(skippedLabel, progressView.accountResultText(failedAccount.getId()));
            assertEquals(skippedMessage, progressView.accountDetailText(failedAccount.getId()));
            assertTrue(progressView.accountCardHasStyle(failedAccount.getId(), "skipped"));
            assertFalse(progressView.accountCardHasStyle(failedAccount.getId(), "failed"));
            assertEquals(I18n.get("message.sync.progress.overview.multiple", 3, 0, 2, 1),
                    progressView.overviewText());
            progressView.close();
        } finally {
            I18n.setLocale(previousLocale);
        }
    }

    @Test
    void syncProgressDialogShowsStagesAndAdvancesStatusIcons() {
        SyncProgressDialog.Account target = new SyncProgressDialog.Account(account.getId(),
                "Sync Bank · Girokonto", "•••• 3000");
        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicReference<SyncProgressDialog> progressDialogRef = new AtomicReference<>();

        view.onFxThread(() -> {
            SyncProgressDialog progressDialog = new SyncProgressDialog(view.ownerWindow());
            progressDialog.setCancelAction(() -> cancelled.set(true));
            progressDialog.show(List.of(target));
            progressDialogRef.set(progressDialog);
        });
        SyncProgressDialog progressDialog = progressDialogRef.get();
        WaitForAsyncUtils.waitForFxEvents();

        SyncProgressDialogPOM progressView = view.syncProgressDialog();
        assertTrue(progressView.isShowing());
        assertEquals(I18n.get("message.sync.progress.overview.single", 1, 0, 0, 0), progressView.overviewText());
        assertTrue(progressView.isApplyRulesDisabled());
        assertEquals(I18n.get("sync.progressStage.CONNECTION"),
                progressView.stageText(account.getId(), SyncStage.CONNECTION));
        for (SyncStage stage : List.of(SyncStage.CONNECTION, SyncStage.AUTHENTICATION,
                SyncStage.DATA_RETRIEVAL, SyncStage.DATA_IMPORT)) {
            assertEquals("fth-circle", progressView.stageIcon(account.getId(), stage));
        }

        progressDialog.updateProgress(new SyncProgress(account.getId(), SyncStage.CONNECTION, 0, 0, 0));
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(progressView.isStageSpinnerVisible(account.getId(), SyncStage.CONNECTION));
        progressDialog.updateProgress(new SyncProgress(account.getId(), SyncStage.AUTHENTICATION, 0, 0, 0));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("fth-check-circle", progressView.stageIcon(account.getId(), SyncStage.CONNECTION));
        progressDialog.updateProgress(new SyncProgress(account.getId(), SyncStage.DATA_RETRIEVAL, 12, 0, 0));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(I18n.get("message.sync.progress.downloaded", 12),
                progressView.stageResultText(account.getId(), SyncStage.DATA_RETRIEVAL));
        progressDialog.updateProgress(new SyncProgress(account.getId(), SyncStage.DATA_IMPORT, 12, 9, 3));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(I18n.get("message.sync.progress.imported", 9, 12, 3),
                progressView.stageResultText(account.getId(), SyncStage.DATA_IMPORT));

        SyncLog syncLog = SyncLog.builder().bankAccountId(account.getId()).status(SyncStatus.SUCCESS)
                .newCount(9).skippedCount(3).build();
        LocalDate minFetchedDate = LocalDate.of(2026, 3, 1);
        LocalDate maxFetchedDate = LocalDate.of(2026, 3, 20);
        progressDialog.finishAccount(new SyncResult(syncLog, List.of(), false,
                minFetchedDate, maxFetchedDate));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(I18n.get("message.sync.progress.overview.single", 1, 1, 0, 0), progressView.overviewText());
        for (SyncStage stage : List.of(SyncStage.CONNECTION, SyncStage.AUTHENTICATION,
                SyncStage.DATA_RETRIEVAL, SyncStage.DATA_IMPORT)) {
            assertEquals("fth-check-circle", progressView.stageIcon(account.getId(), stage));
        }
        String downloadedWithDateRange = I18n.get("message.sync.progress.downloadedWithDateRange",
                I18n.get("message.sync.progress.downloaded", 12),
                I18n.get("message.sync.progress.dateRange", minFetchedDate, maxFetchedDate));
        assertEquals(downloadedWithDateRange,
                progressView.stageResultText(account.getId(), SyncStage.DATA_RETRIEVAL));
        assertEquals("", progressView.stageDetailText(account.getId()));
        assertFalse(progressView.isAccountBodyVisible(account.getId()));
        progressView.close();
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(cancelled.get());
        assertFalse(progressView.isShowing());
    }

    private Transaction transaction(String checksum, String payee) {
        return applicationContext.getBean(TransactionService.class).createTransaction(Transaction.builder()
                .accountId(account.getId()).checksum(checksum).originalPayee(payee).amount(BigDecimal.TEN)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());
    }
}
