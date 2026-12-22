package org.fintrax.ui;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.*;
import org.fintrax.service.AccountService;
import org.fintrax.service.CategoryService;
import org.fintrax.service.LabelService;
import org.fintrax.service.RuleService;
import org.fintrax.service.SettingsService;
import org.fintrax.service.TransactionService;
import org.fintrax.ui.controller.RuleEditorController;
import org.fintrax.uitest.pom.RulesViewPOM;
import org.fintrax.uitest.pom.RuleEditorDialogPOM;
import org.fintrax.uitest.pom.TransactionTablePOM;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

class RulesControllerTest extends AbstractUITest {
    private RulesViewPOM view;
    private Transaction transaction;
    private Category currentCategory;
    private Category proposedCategory;
    private Long proposedLabelId;
    private String proposedLabelName;
    private String ruleName;
    private String disabledRuleName;
    private String mergeSourceOneName;
    private String mergeSourceTwoName;
    private String mergeAmountSourceName;
    private String transactionPurpose;

    @Override
    public void start(Stage stage) throws Exception {
        AccountService accountService = applicationContext.getBean(AccountService.class);
        CategoryService categoryService = applicationContext.getBean(CategoryService.class);
        LabelService labelService = applicationContext.getBean(LabelService.class);
        RuleService ruleService = applicationContext.getBean(RuleService.class);
        TransactionService transactionService = applicationContext.getBean(TransactionService.class);

        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Review Bank", "User", AccountType.GIRO, null);
        String suffix = Long.toString(System.nanoTime());
        transactionPurpose = "EREF+review-reference MREF+review-mandate CRED+review-creditor SVWZ+Review purpose "
                + suffix;
        currentCategory = categoryService.createCategory("Review Current " + suffix, null, null);
        proposedCategory = categoryService.createCategory("Review Proposed " + suffix, null, null);
        var proposedLabel = labelService.createLabel("Review label " + suffix, null, null);
        proposedLabelId = proposedLabel.getId();
        proposedLabelName = proposedLabel.getName();
        ruleName = "Review rule " + suffix;
        ruleService.createRule(ruleName, List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME).operator(Operator.CONTAINS).value("REVIEW-" + suffix).build()),
                List.of(RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                                .categoryId(proposedCategory.getId()).build(),
                        RuleAction.builder().actionType(ActionType.ADD_LABEL)
                                .labelId(proposedLabelId).build()));
        disabledRuleName = "Disabled review rule " + suffix;
        Rule disabledRule = ruleService.createRule(disabledRuleName, List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME).operator(Operator.CONTAINS).value("REVIEW-" + suffix).build(),
                        RuleCondition.builder().matchField(MatchField.PAYEE_NAME)
                                .operator(Operator.CONTAINS).value("purchase").build()),
                List.of(RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(proposedCategory.getId()).build()));
        ruleService.toggleRule(disabledRule.getId());
        mergeSourceOneName = "Merge source one " + suffix;
        mergeSourceTwoName = "Merge source two " + suffix;
        ruleService.createRule(mergeSourceOneName, List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME).operator(Operator.CONTAINS).value("MERGE-ONE").build()),
                List.of(RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(proposedLabelId).build()));
        ruleService.createRule(mergeSourceTwoName, List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME).operator(Operator.CONTAINS).value("MERGE-TWO").build()),
                List.of(RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(proposedLabelId).build()));
        mergeAmountSourceName = "Merge amount source " + suffix;
        ruleService.createRule(mergeAmountSourceName, List.of(RuleCondition.builder()
                        .matchField(MatchField.AMOUNT).operator(Operator.AMOUNT_RANGE)
                        .amountMin(new BigDecimal("1234.56")).amountMax(new BigDecimal("1234.57")).build()),
                List.of(RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(proposedLabelId).build()));
        transaction = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("REVIEW-" + suffix + " purchase").amount(BigDecimal.TEN)
                .bookingDate(LocalDate.of(2025, 2, 1)).valueDate(LocalDate.of(2025, 2, 4))
                .purpose(transactionPurpose).categoryId(currentCategory.getId()).note("Current note").build());
        view = new RulesViewPOM(showView(stage, "rules"), this);
    }

    @Test
    void applyingRulesShowsReviewAndCancelLeavesTransactionsUnchanged() {
        var review = view.openReviewDialog();
        assertTrue(review.isResizable());

        assertTrue(review.onlyFillMissing());
        assertTrue(review.isColumnMenuOnLastColumn());
        assertEquals(14, review.columnMenuItemCount());
        assertEquals(I18n.get("button.columns.reset"), review.columnMenuItems().getLast());
        assertFalse(review.columnMenuItems().contains("Note (current -> proposed)"));
        assertEquals(currentCategory.getId(), review.proposedCategoryId(transaction.getId()));
        assertTrue(review.proposedLabelIds(transaction.getId()).contains(proposedLabelId));
        assertEquals(formatDate(transaction.getBookingDate()),
                review.cellValue(transaction.getId(), I18n.get("col.bookingDate")));
        assertEquals(formatDate(transaction.getValueDate()),
                review.cellValue(transaction.getId(), I18n.get("col.valueDate")));
        assertEquals(String.format("%,.2f", transaction.getAmount().doubleValue()),
                review.cellValue(transaction.getId(), I18n.get("rules.review.amount")));
        assertEquals(Pos.CENTER_RIGHT,
                review.cellAlignment(transaction.getId(), I18n.get("rules.review.amount")));
        assertEquals(transaction.displayPurpose(),
                review.cellValue(transaction.getId(), I18n.get("col.purpose")));
        assertEquals(currentCategory.getName(),
                review.cellValue(transaction.getId(), I18n.get("rules.review.currentCategory")));
        assertEquals(currentCategory.getName(),
                review.cellValue(transaction.getId(), I18n.get("rules.review.categoryAfter")));
        assertEquals("—", review.cellValue(transaction.getId(), I18n.get("rules.review.currentLabel")));
        assertEquals(proposedLabelName,
                review.cellValue(transaction.getId(), I18n.get("rules.review.labelAfter")));
        assertEquals(1, review.cellValue(transaction.getId(), I18n.get("rules.review.matchingRuleCount")));

        var originalReviewColumnOrder = review.captureColumnOrder();
        String currentCategoryHeading = I18n.get("rules.review.currentCategory");
        try {
            review.setColumnMenuItemSelected(currentCategoryHeading, false);
            assertFalse(review.isColumnVisible(currentCategoryHeading));
            assertTrue(applicationContext.getBean(SettingsService.class)
                    .getSettingValue("rules.review.columns").contains("currentCategory=false"));
            review.moveColumn(I18n.get("col.bookingDate"), 2);
            assertEquals("valueDate,date,payee,purpose,amount,account,currentCategory,categoryAfter,currentLabel,labelAfter,matchingRuleCount,matchedRules",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("rules.review.columns.order"));
        } finally {
            review.setColumnMenuItemSelected(currentCategoryHeading, true);
            review.restoreColumnOrder(originalReviewColumnOrder);
        }

        review.setOnlyFillMissing(false);
        assertFalse(review.onlyFillMissing());
        assertEquals(proposedCategory.getId(), review.proposedCategoryId(transaction.getId()));
        assertEquals(proposedCategory.getName(),
                review.cellValue(transaction.getId(), I18n.get("rules.review.categoryAfter")));

        review.cancel();

        Transaction unchanged = applicationContext.getBean(TransactionService.class)
                .getTransaction(transaction.getId()).orElseThrow();
        assertNotEquals(proposedCategory.getId(), unchanged.getCategoryId());
        assertEquals("Current note", unchanged.getNote());
    }

    @Test
    void ruleTransactionTableShowsDisplayPurpose() {
        view.selectRule(view.rules().idForName(ruleName));
        view.scrollToTransaction(transaction);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(transaction.displayPurpose(),
                view.transactions().cellText(transaction, TransactionTablePOM.PURPOSE_COLUMN_ID));
    }

    @Test
    void resizingReviewKeepsApplyAndCancelButtonsVisible() {
        var review = view.openReviewDialog();
        assertTrue(review.usesScrollableContent());
        double initialHeight = review.height();

        review.setHeight(420);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(review.height() < initialHeight);
        assertTrue(review.areActionButtonsVisibleWithinDialog());
        review.cancel();
    }

    @Test
    void confirmingReviewAppliesProposedChanges() {
        view.selectRule(view.rules().idForName(ruleName));
        var review = view.openReviewDialog();
        review.setOnlyFillMissing(false);
        assertFalse(review.onlyFillMissing());
        assertTrue(review.isTransactionSelected(transaction.getId()));
        assertEquals(proposedCategory.getId(), review.proposedCategoryId(transaction.getId()));
        review.apply();
        WaitForAsyncUtils.waitForFxEvents();

        Transaction updated = applicationContext.getBean(TransactionService.class)
                .getTransaction(transaction.getId()).orElseThrow();
        assertEquals(proposedCategory.getId(), updated.getCategoryId());
        assertTrue(updated.getLabelIds().contains(proposedLabelId));
        assertEquals("Current note", updated.getNote());

        view.scrollToTransaction(transaction);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(proposedCategory.getName(), view.transactions()
                .categoryCellValue(transaction, TransactionTablePOM.CATEGORY_COLUMN_ID));
    }

    @Test
    void applyingReviewSkipsDeselectedTransactions() {
        var review = view.openReviewDialog();
        assertTrue(review.isSelectionColumnHeadingBlank());
        assertEquals(36, review.selectionColumnWidth());
        review.setTransactionSelected(transaction.getId(), false);

        Transaction includedTransaction = applicationContext.getBean(TransactionService.class)
                .createTransaction(Transaction.builder()
                        .accountId(transaction.getAccountId())
                        .originalPayee(transaction.getOriginalPayee())
                        .amount(BigDecimal.ONE)
                        .bookingDate(LocalDate.now())
                        .valueDate(LocalDate.now())
                        .categoryId(currentCategory.getId())
                        .note("Skipped note")
                        .build());
        review.setOnlyFillMissing(false);
        assertFalse(review.isTransactionSelected(transaction.getId()));

        assertTrue(review.isSelectAllIndeterminate());
        assertEquals(I18n.get("button.selectAll"), review.selectAllTooltip());
        review.toggleSelectAll();
        assertTrue(review.isTransactionSelected(transaction.getId()));
        assertTrue(review.isTransactionSelected(includedTransaction.getId()));
        assertTrue(review.isSelectAllSelected());
        assertFalse(review.isSelectAllIndeterminate());
        assertEquals(I18n.get("button.deselectAll"), review.selectAllTooltip());

        review.toggleSelectAll();
        assertFalse(review.isTransactionSelected(transaction.getId()));
        assertFalse(review.isTransactionSelected(includedTransaction.getId()));
        assertFalse(review.isSelectAllSelected());
        assertFalse(review.isSelectAllIndeterminate());
        assertTrue(review.isApplyDisabled());

        review.toggleSelectAll();
        assertTrue(review.isTransactionSelected(includedTransaction.getId()));
        assertFalse(review.isApplyDisabled());
        review.setTransactionSelected(transaction.getId(), false).apply();
        WaitForAsyncUtils.waitForFxEvents();

        TransactionService transactionService = applicationContext.getBean(TransactionService.class);
        assertEquals(currentCategory.getId(), transactionService.getTransaction(transaction.getId())
                .orElseThrow().getCategoryId());
        Transaction included = transactionService.getTransaction(includedTransaction.getId()).orElseThrow();
        assertEquals(proposedCategory.getId(), included.getCategoryId());
        assertTrue(included.getLabelIds().contains(proposedLabelId));
    }

    @Test
    void reviewContextMenuActsOnSelectedRowsOrClickedRow() {
        Transaction secondTransaction = applicationContext.getBean(TransactionService.class)
                .createTransaction(Transaction.builder()
                        .accountId(transaction.getAccountId())
                        .originalPayee(transaction.getOriginalPayee())
                        .amount(BigDecimal.ONE)
                        .bookingDate(LocalDate.now())
                        .valueDate(LocalDate.now())
                        .categoryId(currentCategory.getId())
                        .note("Second review note")
                        .build());

        var review = view.openReviewDialog();
        assertEquals(SelectionMode.MULTIPLE, review.selectionMode());
        assertEquals(List.of(I18n.get("rules.review.selection.toggleSelection"),
                        I18n.get("rules.review.selection.select"),
                        I18n.get("rules.review.selection.deselect")), review.selectionActions(transaction.getId()));

        review.selectRows(transaction.getId(), secondTransaction.getId())
                .fireSelectionAction(transaction.getId(), I18n.get("rules.review.selection.toggleSelection"));
        assertFalse(review.isTransactionSelected(transaction.getId()));
        assertFalse(review.isTransactionSelected(secondTransaction.getId()));

        review.fireSelectionAction(transaction.getId(), I18n.get("rules.review.selection.select"));
        assertTrue(review.isTransactionSelected(transaction.getId()));
        assertTrue(review.isTransactionSelected(secondTransaction.getId()));

        review.setTransactionSelected(transaction.getId(), false)
                .setTransactionSelected(secondTransaction.getId(), false)
                .selectRow(transaction.getId())
                .fireSelectionAction(secondTransaction.getId(), I18n.get("rules.review.selection.select"));
        assertFalse(review.isTransactionSelected(transaction.getId()));
        assertTrue(review.isTransactionSelected(secondTransaction.getId()));
    }

    @Test
    void rulesToolbarShowsActionsWithoutToggleButton() {
        assertEquals(List.of(I18n.get("button.addRule"), I18n.get("button.moveUp"),
                        I18n.get("button.moveDown"), I18n.get("button.applyAll")),
                view.toolbarActionTexts());
    }

    @Test
    void rulesTableDefaultsToPrioritySortAndCanSortAndSearchByName() {
        var rules = view.rules();
        int totalRuleCount = rules.count();

        assertTrue(rules.isSortedByPriorityAscending());
        assertTrue(rules.allColumnsSortable());
        assertFalse(rules.isClearSearchVisible());

        rules.sortByNameAscending();
        assertTrue(rules.isSortedByNameAscending());

        view.ruleSearch().setText(disabledRuleName.toUpperCase(Locale.ROOT));
        assertTrue(rules.isClearSearchVisible());
        assertEquals(List.of(disabledRuleName), rules.names());

        view.ruleSearch().clear();
        assertEquals("", view.ruleSearch().getText());
        assertEquals(totalRuleCount, rules.count());
        assertFalse(rules.isClearSearchVisible());
    }

    @Test
    void rulesTableShowsPriorityNameDisabledStyleAndPerRuleCommands() {
        var rules = view.rules();
        assertEquals(List.of(I18n.get("rules.column.number"), I18n.get("label.ruleName")),
                rules.columnHeadings());
        assertEquals(56, rules.firstColumnMinWidth());
        assertEquals(56, rules.firstColumnPreferredWidth());
        assertEquals(56, rules.firstColumnMaxWidth());
        assertTrue(rules.isRuleEnabled(ruleName));
        assertFalse(rules.isRuleEnabled(disabledRuleName));

        assertEquals(List.of(I18n.get("button.addRule"), I18n.get("button.edit"), I18n.get("rules.mergeSelected"),
                        I18n.get("rules.applySelected"), I18n.get("button.moveUp"),
                        I18n.get("button.moveDown"), I18n.get("rules.disable"), I18n.get("button.delete")),
                rules.contextMenuActions(ruleName));
        assertEquals(List.of(I18n.get("button.addRule"), I18n.get("button.edit"), I18n.get("rules.mergeSelected"),
                        I18n.get("rules.applySelected"), I18n.get("button.moveUp"),
                        I18n.get("button.moveDown"), I18n.get("rules.enable"), I18n.get("button.delete")),
                rules.contextMenuActions(disabledRuleName));
        assertTrue(rules.isContextMenuActionDisabled(disabledRuleName, I18n.get("rules.applySelected")));

        RuleService ruleService = applicationContext.getBean(RuleService.class);
        Rule enabledRule = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(ruleName)).findFirst().orElseThrow();
        Rule disabledRule = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(disabledRuleName)).findFirst().orElseThrow();
        int enabledPriority = enabledRule.getPriority();
        int disabledPriority = disabledRule.getPriority();
        rules.fireContextMenuAction(ruleName, I18n.get("button.moveDown"));
        assertEquals(disabledPriority, ruleService.getRule(enabledRule.getId()).orElseThrow().getPriority());
        assertEquals(enabledPriority, ruleService.getRule(disabledRule.getId()).orElseThrow().getPriority());

        rules.fireContextMenuAction(disabledRuleName, I18n.get("rules.enable"));
        assertTrue(ruleService.getRule(disabledRule.getId()).orElseThrow().isEnabled());
        assertTrue(rules.isRuleEnabled(disabledRuleName));
    }

    @Test
    void selectingRuleShowsSummaryAndFilteredMatchingTransactions() {
        Long selectedRuleId = view.rules().idForName(ruleName);
        Transaction nonConflictingTransaction = applicationContext.getBean(TransactionService.class)
                .createTransaction(Transaction.builder().accountId(transaction.getAccountId())
                        .originalPayee(transaction.getOriginalPayee().replace("purchase", "groceries"))
                        .amount(BigDecimal.ONE).bookingDate(LocalDate.of(2025, 2, 2))
                        .valueDate(LocalDate.of(2025, 2, 2)).build());

        view.selectRule(selectedRuleId);

        assertTrue(view.ruleConditionsSummary().contains("REVIEW-"));
        assertTrue(view.ruleActionsSummary().contains(proposedCategory.getName()));
        assertEquals("ALL_TIME", view.filters().datePreset());
        assertEquals(I18n.get("rules.matchCount", 2), view.ruleMatchSummary());
        Rule conflictingRule = applicationContext.getBean(RuleService.class).getAllRules().stream()
                .filter(rule -> rule.getName().equals(disabledRuleName)).findFirst().orElseThrow();
        String conflictName = I18n.get("rules.ruleReference", conflictingRule.getName(), conflictingRule.getPriority());
        assertEquals(I18n.get("rules.conflictCount", 1, conflictName),
                view.ruleConflictSummary());
        var transactions = view.transactions();
        assertEquals(List.of(transaction.getId(), nonConflictingTransaction.getId()), transactions.transactionIds());
        String matchingCountHeading = I18n.get("rules.matchingRuleCountColumn");
        String matchingRulesHeading = I18n.get("rules.matchingRulesColumn");
        assertEquals(48, transactions.columnPreferredWidthByHeading(matchingCountHeading));
        assertTrue(transactions.isColumnResizableByHeading(matchingCountHeading));
        assertTrue(transactions.columnMaximumWidthByHeading(matchingCountHeading) > 48);
        assertTrue(transactions.isColumnSortableByHeading(matchingCountHeading));
        assertEquals(2, transactions.cellValueByHeading(transaction, matchingCountHeading));
        assertEquals(1, transactions.cellValueByHeading(nonConflictingTransaction, matchingCountHeading));
        assertTrue(transactions.cellValueByHeading(transaction, matchingRulesHeading).toString().contains(conflictName));
        assertTrue(transactions.cellValueByHeading(nonConflictingTransaction, matchingRulesHeading).toString()
                .contains(ruleName));
        transactions.sortByHeading(matchingCountHeading, TableColumn.SortType.DESCENDING);
        assertEquals(List.of(transaction.getId(), nonConflictingTransaction.getId()), transactions.transactionIds());
        assertEquals(formatDate(transaction.getBookingDate()),
                transactions.cellText(transaction, TransactionTablePOM.BOOKING_DATE_COLUMN_ID));
        assertEquals(formatDate(transaction.getValueDate()),
                transactions.cellText(transaction, TransactionTablePOM.VALUE_DATE_COLUMN_ID));

        view.filters().search().setText("not a matching payee");
        assertTrue(transactions.transactionIds().isEmpty());
        view.filters().search().setText("REVIEW-");
        assertEquals(List.of(transaction.getId(), nonConflictingTransaction.getId()), transactions.transactionIds());
    }

    @Test
    void doubleClickingInteractiveRuleCategoryDoesNotOpenDetails() {
        view.selectRule(view.rules().idForName(ruleName));
        var transactions = view.transactions();
        view.scrollToTransaction(transaction);
        WaitForAsyncUtils.waitForFxEvents();
        int transactionCount = transactions.rowCount();
        BigDecimal totalAmount = transactions.items().stream()
                .map(Transaction::getAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String countKey = transactionCount == 1
                ? "transactionWorkspace.count.one" : "transactionWorkspace.count.many";
        assertEquals(I18n.get(countKey, transactionCount),
                transactions.countText());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", totalAmount),
                transactions.totalText());

        assertFalse(view.isDetailPanelVisible());
        transactions.doubleClickCell(transaction, TransactionTablePOM.CATEGORY_COLUMN_ID);
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(view.isDetailPanelVisible());
    }

    @Test
    void doubleClickingInteractiveRuleLabelsDoesNotOpenDetails() {
        view.selectRule(view.rules().idForName(ruleName));
        var transactions = view.transactions();
        view.scrollToTransaction(transaction);
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(view.isDetailPanelVisible());
        transactions.doubleClickCell(transaction, TransactionTablePOM.LABELS_COLUMN_ID);
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(view.isDetailPanelVisible());
    }

    @Test
    void editingRuleFromContextMenuUpdatesRuleAndSelectedSummary() {
        Rule selectedRule = applicationContext.getBean(RuleService.class)
                .getRule(view.rules().idForName(ruleName)).orElseThrow();
        String editedCondition = "EDITED-" + System.nanoTime();
        applicationContext.getBean(TransactionService.class).createTransaction(Transaction.builder()
                .accountId(transaction.getAccountId()).originalPayee(editedCondition).amount(BigDecimal.ONE)
                .bookingDate(LocalDate.of(2025, 2, 3)).valueDate(LocalDate.of(2025, 2, 3)).build());

        view.selectRule(selectedRule.getId());
        var editor = view.openEditRuleDialogFromContextMenu(selectedRule.getId());
        assertTrue(editor.isResizable());
        String editedName = ruleName + " updated";
        editor.setName(editedName)
                .setConditionValue(0, editedCondition)
                .setMatchMode(I18n.get("ruleEditor.matchMode.any"));
        assertFalse(editor.isSaveDisabled());
        editor.save();
        WaitForAsyncUtils.waitForFxEvents();

        Rule updatedRule = applicationContext.getBean(RuleService.class)
                .getRule(selectedRule.getId()).orElseThrow();
        assertEquals(editedName, updatedRule.getName());
        assertEquals(org.fintrax.model.RuleMatchMode.ANY, updatedRule.getMatchMode());
        assertTrue(view.ruleNameSummary().contains(editedName));
        assertTrue(view.ruleConditionsSummary()
                .startsWith(I18n.get("rules.summary.conditionsAny", "")));
        assertEquals(I18n.get("rules.matchCount", 1), view.ruleMatchSummary());
        assertEquals("", view.ruleConflictSummary());
        assertFalse(view.isRuleConflictSummaryVisible());
    }

    @Test
    void doubleClickingRuleOpensEditDialog() {
        Rule rule = applicationContext.getBean(RuleService.class).getAllRules().stream()
                .filter(candidate -> candidate.getName().equals(ruleName)).findFirst().orElseThrow();
        var editor = view.openEditRuleDialog(rule.getId());

        assertTrue(editor.isResizable());
        assertEquals(ruleName, editor.name());
        editor.cancel();
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void focusingRegexValueFieldShowsExamplesInSettingsLanguage() throws TimeoutException {
        SettingsService settingsService = applicationContext.getBean(SettingsService.class);
        String originalLanguage = settingsService.getLanguage();
        try {
            view.onFxThread(() -> {
                settingsService.saveLanguage("de");
                I18n.setLocale(settingsService.getLocale());
            });

            Rule selectedRule = applicationContext.getBean(RuleService.class)
                    .getRule(view.rules().idForName(ruleName)).orElseThrow();
            Stage editorWindow = (Stage) view.findNode("#rootPane").getScene().getWindow();
            Parent[] editorRoot = new Parent[1];
            view.onFxThread(() -> {
                try {
                    editorRoot[0] = applicationContext.getBean(ViewLoader.class).load("ruleEditor");
                } catch (IOException exception) {
                    throw new IllegalStateException("Could not load the rule editor", exception);
                }
            });
            RuleEditorController editor = (RuleEditorController) editorRoot[0].getProperties()
                    .get(RuleEditorController.class.getName());
            view.onFxThread(() -> {
                editor.setRule(selectedRule.getName(), selectedRule.getMatchMode(),
                        selectedRule.getConditions(), selectedRule.getActions());
                editorWindow.setScene(createTestScene(editorRoot[0]));
                editorWindow.toFront();
                editorWindow.requestFocus();
            });

            var editorPOM = new RuleEditorDialogPOM(editorRoot[0], this);
            editorPOM.setConditionOperator(0, I18n.get("ruleEditor.operator.matchesRegex"));
            assertFalse(editorPOM.isRegexHelpVisible());
            editorPOM.setConditionValue(0, "Miete Condition").focusConditionValue(0);
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                    editorPOM::isRegexHelpVisible);
            WaitForAsyncUtils.waitForFxEvents();
            assertEquals("Miete Condition", editorPOM.conditionValue(0));
            assertTrue(editorPOM.isRegexHelpVisible());
            assertEquals(6, editorPOM.regexExampleCount());
            List<String> patterns = editorPOM.regexExamplePatterns();
            assertEquals(List.of(".*Miete.*", "Miete.+", "Miete(n)?", "Miete|Nebenkosten", "^Rechnung-\\d+$",
                            "^Miete$"),
                    patterns);
            List<String> exampleTexts = editorPOM.regexExampleTexts();
            assertTrue(exampleTexts.contains("Monatliche Mietzahlung"));
            assertTrue(exampleTexts.contains("Mieten"));
            assertTrue(editorPOM.regexExampleExplanations().stream()
                    .anyMatch(text -> text.contains("beliebige Zeichen, beliebig oft")));
            assertTrue(editorPOM.regexExampleExplanations().stream()
                    .anyMatch(text -> text.startsWith("Passt nicht auf:")));

            editorPOM.setConditionOperator(0, I18n.get("ruleEditor.operator.contains"));
            WaitForAsyncUtils.waitForFxEvents();
            assertFalse(editorPOM.isRegexHelpVisible());
        } finally {
            view.onFxThread(() -> {
                settingsService.saveLanguage(originalLanguage);
                I18n.setLocale(settingsService.getLocale());
            });
        }
    }

    @Test
    void creatingMergedRuleRejectsCaseInsensitiveDuplicateNameInEditor() {
        var editor = openMergeRuleEditor(mergeSourceOneName, mergeSourceTwoName);

        editor.setName(ruleName.toUpperCase(Locale.ROOT));
        assertTrue(editor.isSaveDisabled());
        assertTrue(editor.isNameErrorVisible());
        editor.cancel();
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void creatingMergedRuleExplainsMultipleCategoryActionConflict() {
        var editor = openMergeRuleEditor(ruleName, disabledRuleName);

        assertTrue(editor.isSaveDisabled());
        assertTrue(editor.areActionErrorsVisible());
        editor.cancel();
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void creatingMergedRuleMovesPriorityBeforeSelectedRulesInTable() {
        var rules = view.rules();
        RuleService ruleService = applicationContext.getBean(RuleService.class);
        Rule sourceOne = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(mergeSourceOneName)).findFirst().orElseThrow();
        Rule sourceTwo = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(mergeSourceTwoName)).findFirst().orElseThrow();
        int expectedPriority = sourceOne.getPriority();
        rules.sortByNameAscending();
        view.ruleSearch().setText("Merge source");
        var editor = openMergeRuleEditor(mergeSourceOneName, mergeSourceTwoName);

        String mergedName = "ZZZ merged " + System.nanoTime();
        editor.setName(mergedName).save();
        WaitForAsyncUtils.waitForFxEvents();

        Rule mergedRule = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(mergedName)).findFirst().orElseThrow();
        assertEquals(expectedPriority, mergedRule.getPriority());
        assertTrue(rules.isSortedByPriorityAscending());
        assertTrue(rules.names().indexOf(mergedName) < rules.names().indexOf(mergeSourceOneName));
        assertTrue(rules.names().indexOf(mergedName) < rules.names().indexOf(mergeSourceTwoName));
        assertEquals("", view.ruleSearch().getText());
        assertEquals(mergedRule.getId(), rules.selectedRuleId());
    }

    @Test
    void creatingMergedRulePreservesAmountRangeBounds() {
        var editor = openMergeRuleEditor(mergeSourceOneName, mergeAmountSourceName);

        String mergedName = "Merged amount rule " + System.nanoTime();
        editor.setName(mergedName);
        assertFalse(editor.isSaveDisabled());
        editor.save();
        WaitForAsyncUtils.waitForFxEvents();

        Rule mergedRule = applicationContext.getBean(RuleService.class).getAllRules().stream()
                .filter(rule -> rule.getName().equals(mergedName)).findFirst().orElseThrow();
        RuleCondition amountRange = mergedRule.getConditions().stream()
                .filter(condition -> condition.getOperator() == Operator.AMOUNT_RANGE)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("1234.56"), amountRange.getAmountMin());
        assertEquals(new BigDecimal("1234.57"), amountRange.getAmountMax());
    }

    @Test
    void mergingOneSelectedRuleIntoAnExistingRuleIsAvailable() {
        RuleService ruleService = applicationContext.getBean(RuleService.class);
        Rule sourceRule = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(mergeSourceOneName)).findFirst().orElseThrow();
        Rule targetRule = ruleService.getAllRules().stream()
                .filter(rule -> rule.getName().equals(mergeSourceTwoName)).findFirst().orElseThrow();
        var merge = view.rules().openMergeDialog(mergeSourceOneName);
        assertTrue(merge.isNewRuleDisabled());
        assertTrue(merge.isExistingRuleSelected());
        assertTrue(merge.isDeleteSourcesSelected());
        merge.chooseTargetRule(targetRule.getName());
        var editor = merge.continueToEditor();
        assertFalse(editor.isSaveDisabled());
        editor.save();
        WaitForAsyncUtils.waitForFxEvents();

        Rule mergedTarget = ruleService.getRule(targetRule.getId()).orElseThrow();
        assertEquals(2, mergedTarget.getConditions().size());
        assertEquals(2, mergedTarget.getActions().size());
        assertTrue(ruleService.getRule(sourceRule.getId()).isEmpty());
    }

    private RuleEditorDialogPOM openMergeRuleEditor(String... sourceNames) {
        return view.rules().openMergeDialog(sourceNames)
                .setDeleteSourcesSelected(false)
                .continueToEditor();
    }

    private String formatDate(LocalDate date) {
        return date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale()));
    }
}
