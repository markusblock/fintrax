package org.fintrax.ui;

import javafx.geometry.Pos;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.ActionType;
import org.fintrax.model.Category;
import org.fintrax.model.Label;
import org.fintrax.model.MatchField;
import org.fintrax.model.Operator;
import org.fintrax.model.Rule;
import org.fintrax.model.RuleAction;
import org.fintrax.model.RuleCondition;
import org.fintrax.model.RuleMatchMode;
import org.fintrax.model.Transaction;
import org.fintrax.service.CategoryService;
import org.fintrax.service.LabelService;
import org.fintrax.service.RuleService;
import org.fintrax.service.SettingsService;
import org.fintrax.service.TransactionService;
import org.fintrax.testkit.TestData;
import org.fintrax.testkit.TestDataStorage;
import org.fintrax.ui.controller.NewTransactionState;
import org.fintrax.uitest.pom.TransactionTablePOM;
import org.fintrax.uitest.pom.TransactionViewPOM;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.testfx.util.WaitForAsyncUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionsViewTest extends AbstractUITest {
    private TransactionViewPOM view;
    private TestData testData;
    private Category testCategory;
    private Transaction testCategoryTransaction;
    private Transaction detailSparseTransaction;
    private Transaction futureTransaction;

    @AfterEach
    void clearTestNewTransaction() {
        if (testCategoryTransaction != null) {
            applicationContext.getBean(NewTransactionState.class).markViewed(testCategoryTransaction.getId());
        }
    }

    @Override
    public void start(Stage stage) throws Exception {
        view = showView(stage, "transactions", (root, reloader) ->
                new TransactionViewPOM(root, this, reloader));
        view.search().setDatePreset("ALL_TIME");
    }

    @BeforeEach
    void setUpTestData(TestInfo testInfo) {
        testData = TestData.simple(testInfo.getTestClass().orElseThrow().getName(),
                testInfo.getTestMethod().orElseThrow().getName());
        testCategory = testData.categoryA;
        testCategoryTransaction = testData.transactionA;
        futureTransaction = testData.transactionB;
        detailSparseTransaction = testData.transactionC;

        new TestDataStorage(testData).store(persistenceService().root());
        applicationContext.getBean(NewTransactionState.class).markNew(List.of(testCategoryTransaction.getId()));
        view = view.refresh();
    }

    private String expectedAccountName() {
        return testData.accountA.getAccountName() + " (DE89****3000)";
    }

    @Test
    void transactionLabelsShowAsColoredChips() {
        Transaction transaction = view.table().items().stream()
                .filter(item -> item.getLabelIds() != null && !item.getLabelIds().isEmpty())
                .findFirst()
                .orElseThrow();
        Long labelId = transaction.getLabelIds().iterator().next();
        org.fintrax.model.Label label = applicationContext.getBean(LabelService.class)
                .getLabel(labelId).orElseThrow();
        var chips = view.table().labelCellChips(transaction, TransactionTablePOM.LABELS_COLUMN_ID);

        assertEquals(label.getName(), chips.getFirst().getName());
        String expectedColor = label.getColor() == null ? "#1976d2" : label.getColor();
        assertEquals(javafx.scene.paint.Color.web(expectedColor),
                chips.getFirst().getColor());
    }

    @Test
    void transactionTableShowsDisplayPurposeWhileDetailsShowRawPurpose() throws TimeoutException {
        String rawPurpose = "EREF+reference-123 SVWZ+Invoice 77";
        testCategoryTransaction.setPurpose(rawPurpose);
        view = view.refresh();

        assertTrue(view.table().items().contains(testCategoryTransaction));
        assertEquals("Invoice 77",
                view.table().cellText(testCategoryTransaction, TransactionTablePOM.PURPOSE_COLUMN_ID));

        showTransactionDetail(testCategoryTransaction);
        assertEquals(rawPurpose, view.details().purpose());
    }

    @Test
    void moneyColumnsShowCurrencyInHeadersAndRightAlignValues() {
        testCategoryTransaction.setBalanceAfter(testCategoryTransaction.getAmount());
        view = view.refresh();
        var table = view.table();
        assertEquals(String.format("%,.2f", testCategoryTransaction.getAmount().doubleValue()),
                table.cellText(testCategoryTransaction, TransactionTablePOM.AMOUNT_COLUMN_ID));
        assertEquals(Pos.CENTER_RIGHT,
                table.cellAlignment(testCategoryTransaction, TransactionTablePOM.AMOUNT_COLUMN_ID));
        assertEquals(String.format("%,.2f", testCategoryTransaction.getBalanceAfter().doubleValue()),
                table.cellText(testCategoryTransaction, TransactionTablePOM.BALANCE_COLUMN_ID));
        assertEquals(Pos.CENTER_RIGHT,
                table.cellAlignment(testCategoryTransaction, TransactionTablePOM.BALANCE_COLUMN_ID));
        assertTrue(I18n.get("col.amount").contains("€"));
        assertTrue(I18n.get("col.balance").contains("€"));
    }

    @Test
    void futureBookingDatesAreMutedAndDoNotShowSaldo() throws TimeoutException {
        LocalDate today = LocalDate.now();
        testCategoryTransaction.setBookingDate(today);
        testCategoryTransaction.setBalanceAfter(BigDecimal.ONE);
        futureTransaction.setBookingDate(today.plusDays(1));
        futureTransaction.setBalanceAfter(BigDecimal.TEN);
        view = view.refresh();
        var table = view.table();
        assertTrue(table.indexOf(futureTransaction) >= 0);
        var futurePayeeCell = table.cellFor(futureTransaction, TransactionTablePOM.PAYEE_COLUMN_ID);
        var futureBalanceCell = table.cellFor(futureTransaction, TransactionTablePOM.BALANCE_COLUMN_ID);
        WaitForAsyncUtils.waitForFxEvents();
        var futurePayeeTextFill = futurePayeeCell.getTextFill();
        assertNull(futureBalanceCell.getText());

        var todayPayeeCell = table.cellFor(testCategoryTransaction, TransactionTablePOM.PAYEE_COLUMN_ID);
        var todayBalanceCell = table.cellFor(testCategoryTransaction, TransactionTablePOM.BALANCE_COLUMN_ID);
        WaitForAsyncUtils.waitForFxEvents();
        assertNotEquals(futurePayeeTextFill, todayPayeeCell.getTextFill());
        assertEquals(String.format("%,.2f", testCategoryTransaction.getBalanceAfter().doubleValue()),
                todayBalanceCell.getText());

        showTransactionDetail(futureTransaction);
        assertEquals("", view.details().balance());
    }

    @Test
    void clickingNewTransactionRemovesBoldFromThatRow() throws TimeoutException {
        var table = view.table();
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(table.isPayeeBold(testCategoryTransaction));

        table.clickTransaction(testCategoryTransaction);
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(applicationContext.getBean(NewTransactionState.class)
                .isUnviewedNew(testCategoryTransaction.getId()));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(table.isPayeeBold(testCategoryTransaction));
    }

    @Test
    void unassignedCategoryAndLabelCellsHaveNoPlaceholderText() throws TimeoutException {
        detailSparseTransaction.setCategoryId(null);
        detailSparseTransaction.setLabelIds(new HashSet<>());
        view = view.refresh();
        var table = view.table();
        assertEquals("", table.categoryCellValue(detailSparseTransaction, TransactionTablePOM.CATEGORY_COLUMN_ID));
        assertNotNull(table.assignmentCellArrowText(detailSparseTransaction, TransactionTablePOM.CATEGORY_COLUMN_ID));
        assertTrue(table.labelCellChipNames(detailSparseTransaction, TransactionTablePOM.LABELS_COLUMN_ID).isEmpty());
        assertNotNull(table.assignmentCellArrowText(detailSparseTransaction, TransactionTablePOM.LABELS_COLUMN_ID));
    }

    @Test
    void labelFilterButtonMatchesCategoryHeightAndTogglesOnePicker() throws TimeoutException {
        view.search().expand();
        WaitForAsyncUtils.waitForFxEvents();
        var buttonLayout = view.search().labelFilterButtonLayout();

        assertEquals(buttonLayout.categoryHeight(), buttonLayout.labelHeight(), 0.5);
        assertTrue(buttonLayout.dropdownRightGap() < 20,
                "dropdown icon should be right-aligned within the label filter button");

        view.search().toggleLabelPicker();
        assertTrue(view.search().picker().isOpen());

        view.search().toggleLabelPicker();
        view.search().picker().waitUntilClosed();
    }

    @Test
    void transactionTableShowsHorizontalScrollbarWhenColumnsDoNotFit() throws TimeoutException {
        double originalWindowWidth = view.windowWidth();

        try {
            view.setWindowWidth(640);
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> view.table().hasVisibleHorizontalScrollbar());
            assertTrue(view.table().hasVisibleHorizontalScrollbar());
        } finally {
            view.setWindowWidth(originalWindowWidth);
        }
    }

    @Test
    void datePresetFillsCalendarPeriodBounds() {
        LocalDate today = LocalDate.now();

        view.search().setDatePreset("PREVIOUS_YEAR");

        assertEquals(LocalDate.of(today.getYear() - 1, 1, 1), view.search().fromDate());
        assertEquals(LocalDate.of(today.getYear() - 1, 12, 31), view.search().toDate());
    }

    @Test
    void additionalFiltersStartCollapsedWhileSearchAndDateFiltersRemainVisible() {
        var filters = view.search();
        assertFalse(filters.areAdditionalFiltersVisible());
        assertTrue(filters.isAdditionalFiltersToggleVisible());
        assertEquals("", filters.clearButtonText());
        assertEquals("", filters.additionalFiltersToggleText());
        assertEquals(I18n.get("button.clearFilters"), filters.clearButtonAccessibleText());
        assertEquals(I18n.get("button.showAdditionalFilters"), filters.additionalFiltersToggleAccessibleText());
        assertTrue(filters.filterActionsShareParent());
        assertEquals("fth-rotate-ccw", filters.clearButtonIcon());
        assertEquals("fth-chevron-down", filters.additionalFiltersToggleIcon());
        assertTrue(filters.isSearchVisible());
        assertTrue(filters.isDatePresetVisible());
        assertTrue(filters.areDateFieldsVisible());
        assertTrue(filters.isClearButtonVisible());
        assertFalse(filters.isCollapsedSummaryVisible());
    }

    @Test
    void collapsedSummaryListsConfiguredAdditionalFiltersAndFiltersCanBeExpanded() throws TimeoutException {
        String categoryName = testCategory.getName();

        view.search().expand();
        assertEquals("fth-chevron-up", view.search().additionalFiltersToggleIcon());
        assertTrue(view.search().isExpanded());
        view.search().selectCategory(categoryName).setMinAmount(new BigDecimal("25.00")).collapse();

        assertTrue(view.search().isCollapsedSummaryVisible());
        assertEquals(I18n.get("filter.summary.item", I18n.get("filter.category"), categoryName)
                        + " · "
                        + I18n.get("filter.summary.item", I18n.get("filter.minAmount"), "25.00"),
                view.search().collapsedSummaryText());

        view.search().expand();
        assertTrue(view.search().isExpanded());
        assertFalse(view.search().isCollapsedSummaryVisible());
    }

    @Test
    void transactionDateColumnsUseCurrentLocaleShortDateFormat() {
        Transaction transaction = testCategoryTransaction;
        String expectedDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale())
                .format(transaction.getBookingDate());
        String expectedValueDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale())
                .format(transaction.getValueDate());

        assertEquals(expectedDate, view.table().cellText(transaction, TransactionTablePOM.BOOKING_DATE_COLUMN_ID));
        assertEquals(expectedValueDate, view.table().cellText(transaction, TransactionTablePOM.VALUE_DATE_COLUMN_ID));
    }

    @Test
    void doubleClickingTransactionDataCellOpensDetailsForThatTransaction() throws TimeoutException {
        assertTrue(view.details().isHidden());
        view.table().doubleClickCell(testCategoryTransaction, TransactionTablePOM.PAYEE_COLUMN_ID);

        assertTrue(view.details().isVisible());
        assertEquals(testCategoryTransaction.getOriginalPayee(), view.details().originalPayee());
    }

    @Test
    void clickingCategoryOrLabelPickerButtonsOpensDropdowns() throws TimeoutException {
        var table = view.table();
        List<Transaction> transactions = List.of(testCategoryTransaction, testCategoryTransaction);
        int transactionIndex = 0;

        for (String columnId : List.of(TransactionTablePOM.CATEGORY_COLUMN_ID,
                TransactionTablePOM.LABELS_COLUMN_ID)) {
            Transaction transaction = transactions.get(transactionIndex++);
            assertTrue(table.assignmentPickerButtonHasScreenPosition(transaction, columnId),
                    "picker button should be attached and have screen coordinates");
            table.openAssignmentCellPicker(transaction, columnId);
            assertTrue(table.selectedTransactionIds().contains(transaction.getId()),
                    "picker button should select its transaction");
            assertTrue(table.picker().isOpen());
            assertTrue(view.details().isHidden());
        }
        table.picker().pressKeyOnSearch(KeyCode.ESCAPE).waitUntilClosed();
    }

    @Test
    void categoryAndLabelDropdownButtonsToggleTheirPickers() throws TimeoutException {
        var table = view.table();
        Transaction categoryTransaction = table.items().stream()
                .filter(transaction -> transaction.getCategoryId() != null).findFirst().orElseThrow();
        table.openAssignmentCellPicker(categoryTransaction, TransactionTablePOM.CATEGORY_COLUMN_ID);
        assertTrue(table.picker().isOpen());
        table.closeAssignmentCellPicker(categoryTransaction, TransactionTablePOM.CATEGORY_COLUMN_ID);
        assertFalse(table.picker().isOpen());

        Transaction labeledTransaction = table.items().stream()
                .filter(transaction -> transaction.getLabelIds() != null && !transaction.getLabelIds().isEmpty())
                .findFirst().orElseThrow();
        table.openAssignmentCellPicker(labeledTransaction, TransactionTablePOM.LABELS_COLUMN_ID);
        assertTrue(table.picker().isOpen());
        table.closeAssignmentCellPicker(labeledTransaction, TransactionTablePOM.LABELS_COLUMN_ID);
        assertFalse(table.picker().isOpen());
    }

    @Test
    void transactionTableShowsAccountNameColumn() {
        assertEquals(expectedAccountName(),
                view.table().cellText(testCategoryTransaction, TransactionTablePOM.ACCOUNT_COLUMN_ID));
        assertEquals(expectedAccountName(),
                view.table().cellText(detailSparseTransaction, TransactionTablePOM.ACCOUNT_COLUMN_ID));
    }

    @Test
    void applyingTypedDateRangeFiltersTransactions() {
        LocalDate matchingDate = LocalDate.of(2024, 2, 10);
        Transaction matching = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("date-filter-match-" + System.nanoTime())
                        .bookingDate(matchingDate).amount(BigDecimal.ONE).build());
        Transaction valueDateMatching = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("value-date-filter-match-" + System.nanoTime())
                        .bookingDate(matchingDate.minusDays(1)).valueDate(matchingDate).amount(BigDecimal.ONE).build());
        Transaction outsideRange = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("date-filter-outside-" + System.nanoTime())
                        .bookingDate(matchingDate.plusDays(1)).valueDate(matchingDate.plusDays(2))
                        .amount(BigDecimal.ONE).build());
        view.search().setFromDate(matchingDate).setToDate(matchingDate);

        assertTrue(view.table().transactionIds().contains(matching.getId()));
        assertFalse(view.table().transactionIds().contains(valueDateMatching.getId()));
        assertFalse(view.table().transactionIds().contains(outsideRange.getId()));
    }

    @Test
    void invalidDateBlocksFilteringAndMarksDateField() {
        List<Long> visibleIds = view.table().transactionIds();
        view.search().setFromDateText("not a date");

        assertEquals(visibleIds, view.table().transactionIds());
        assertTrue(view.search().isFromDateInvalid());
    }

    @Test
    void reversedDateRangeMarksBothDateFieldsAndBlocksFiltering() {
        view.search().setDateRange(LocalDate.of(2024, 3, 2), LocalDate.of(2024, 3, 1));

        assertTrue(view.search().isFromDateInvalid());
        assertTrue(view.search().isToDateInvalid());
    }

    @Test
    void changingFiltersImmediatelyUpdatesTransactionsAndClearResetsEveryFilter() throws TimeoutException {
        view.search().expand();
        String categoryName = testCategory.getName();
        Transaction matching = view.table().items().stream()
                .filter(transaction -> testCategoryTransaction.getId().equals(transaction.getId()))
                .findFirst().orElseThrow();

        view.search().selectCategory(categoryName);
        assertEquals(List.of(matching.getId()), view.table().transactionIds());

        view.search().search().setText("does-not-match");
        assertTrue(view.table().items().isEmpty());

        view.search().search().clearDirect();
        view.search().setMinAmount(new BigDecimal("999"))
                .setMaxAmount(BigDecimal.ZERO)
                .setDatePreset("LAST_7_DAYS");
        assertTrue(view.table().items().isEmpty());

        view.search().collapse();
        assertTrue(view.search().isCollapsedSummaryVisible());
        view.search().clearAll();

        assertTrue(view.table().transactionIds().contains(matching.getId()));
        assertEquals(I18n.get("filter.allCategories"), view.search().categoryFilterText());
        assertEquals("", view.search().search().getText());
        assertEquals("", view.search().minAmountText());
        assertEquals("", view.search().maxAmountText());
        assertEquals("ALL_TIME", view.search().datePreset());
        assertNull(view.search().fromDate());
        assertNull(view.search().toDate());
        assertEquals("", view.search().collapsedSummaryText());
        assertTrue(view.search().isCollapsed());
        assertFalse(view.search().isCollapsedSummaryVisible());
        assertFalse(view.search().hasApplyAction());
        assertTrue(view.search().hasClearAction());
    }

    @Test
    void noCategoryOptionFiltersTransactionsWithoutCategory() throws Exception {
        detailSparseTransaction.setCategoryId(null);
        view = view.refresh();
        String noCategory = I18n.get("filter.noCategory");

        view.search().expand().selectCategory(noCategory);

        assertTrue(view.table().items().stream().allMatch(transaction -> transaction.getCategoryId() == null));
        assertTrue(view.table().items().stream().anyMatch(transaction ->
                transaction.getId().equals(detailSparseTransaction.getId())));
        assertFalse(view.table().items().stream().anyMatch(transaction ->
                transaction.getId().equals(testCategoryTransaction.getId())));

        view = view.refresh();
        assertEquals(noCategory, view.search().categoryFilterText());
        assertTrue(view.table().items().stream().allMatch(transaction -> transaction.getCategoryId() == null));
    }

    @Test
    void noLabelSetPickerOptionExclusivelyFiltersTransactionsWithoutLabels() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Label assignedLabel = applicationContext.getBean(LabelService.class)
                .createLabel("No label option " + suffix, "#1976d2", null);
        Transaction assigned = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("assigned-label-" + suffix)
                        .bookingDate(LocalDate.now()).labelIds(Set.of(assignedLabel.getId())).build());
        Transaction unassigned = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("no-label-" + suffix).bookingDate(LocalDate.now()).build());

        var filters = view.search().expand();
        filters.openLabelPicker();
        assertEquals(I18n.get("filter.noLabelSet"), filters.picker().optionTexts().getFirst());
        filters.picker().setOptionChecked(assignedLabel.getName(), true).save();
        assertEquals(List.of(assigned.getId()), view.table().transactionIds());

        filters.openLabelPicker();
        filters.picker().setOptionChecked(I18n.get("filter.noLabelSet"), true).save();

        assertTrue(view.table().items().stream().allMatch(transaction ->
                transaction.getLabelIds() == null || transaction.getLabelIds().isEmpty()));
        assertTrue(view.table().items().stream().anyMatch(transaction ->
                transaction.getId().equals(unassigned.getId())));
        assertFalse(view.table().items().stream().anyMatch(transaction ->
                transaction.getId().equals(assigned.getId())));

        view = view.refresh();
        assertTrue(view.search().labelFilterAccessibleText().contains(I18n.get("filter.noLabelSet")));
        assertTrue(view.table().items().stream().allMatch(transaction ->
                transaction.getLabelIds() == null || transaction.getLabelIds().isEmpty()));
    }

    @Test
    void selectedLabelFilterUsesMultiSelectChipsFiltersTransactionsAndClears() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Label urgent = applicationContext.getBean(LabelService.class)
                .createLabel("Filter urgent " + suffix, "#1976d2", null);
        Label travel = applicationContext.getBean(LabelService.class)
                .createLabel("Filter travel " + suffix, "#cc4400", null);
        Transaction matching = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("filter-both-" + suffix)
                        .bookingDate(LocalDate.now())
                        .labelIds(Set.of(urgent.getId(), travel.getId())).build());
        Transaction partialMatch = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("filter-one-" + suffix)
                        .bookingDate(LocalDate.now())
                        .labelIds(Set.of(urgent.getId())).build());

        view.search().expand().selectLabels(Set.of(urgent.getName(), travel.getName()));

        assertEquals(List.of(matching.getId()), view.table().transactionIds());
        assertFalse(view.table().transactionIds().contains(partialMatch.getId()));
        assertEquals(Set.of(urgent.getName(), travel.getName()), Set.copyOf(view.search().selectedLabelNames()));

        view = view.refresh();
        assertEquals(Set.of(urgent.getName(), travel.getName()), Set.copyOf(view.search().selectedLabelNames()));
        assertEquals(List.of(matching.getId()), view.table().transactionIds());

        view.search().collapse();
        assertTrue(view.search().isCollapsedSummaryVisible());
        assertTrue(view.search().collapsedSummaryText().contains(urgent.getName()));
        assertTrue(view.search().collapsedSummaryText().contains(travel.getName()));

        view.search().clearAll();
        assertTrue(view.table().transactionIds().contains(partialMatch.getId()));
        assertTrue(view.search().selectedLabelNames().isEmpty());
    }

    @Test
    void searchFieldMatchesCategoryLabelAmountAndDisplayedDate() {
        Label label = applicationContext.getBean(LabelService.class)
                .getLabel(testCategoryTransaction.getLabelIds().iterator().next()).orElseThrow();
        String displayedDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale())
                .format(testCategoryTransaction.getBookingDate());
        String displayedAmount = String.format(I18n.getCurrentLocale(), "%,.2f EUR",
                testCategoryTransaction.getAmount().doubleValue());

        for (String searchText : List.of(testCategory.getName(), label.getName(), displayedAmount, displayedDate)) {
            view.search().search().setText(searchText);
            assertTrue(view.table().transactionIds().contains(testCategoryTransaction.getId()),
                    "search should match: " + searchText);
        }
    }

    @Test
    void transactionWorkspaceHeadlineTracksFilteredCountAndAmountTotal() {
        String displayedAmount = String.format(I18n.getCurrentLocale(), "%,.2f EUR",
                testCategoryTransaction.getAmount());

        view.search().search().setText(testCategory.getName());
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(List.of(testCategoryTransaction.getId()),
                view.table().transactionIds());
        assertEquals(I18n.get("transactionWorkspace.count.one", 1), view.table().countText());
        assertEquals(displayedAmount, view.table().totalText());

        view.search().search().setText("no transaction matches this");

        assertTrue(view.table().items().isEmpty());
        assertEquals(I18n.get("transactionWorkspace.count.many", 0), view.table().countText());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", BigDecimal.ZERO),
                view.table().totalText());
    }

    @Test
    void categoryActionOpensSearchablePicker() throws TimeoutException {
        var table = view.table();
        int rowIndex = indexOfTransactionWithCategory(table);
        Transaction selected = table.itemAt(rowIndex);
        table.rightClickRow(rowIndex).fireRowContextMenuAction(rowIndex, I18n.get("contextMenu.setCategory"));
        var picker = table.picker();
        picker.waitUntilOpen();

        assertTrue(picker.isClearButtonVisible());
        Category selectedCategory = applicationContext.getBean(CategoryService.class)
                .getCategory(selected.getCategoryId()).orElseThrow();
        assertEquals(selectedCategory.getName(), picker.selectedOptionText());
        picker.pressKeyOnSearch(KeyCode.ENTER).waitUntilClosed();
    }

    @Test
    void labelsActionOpensSearchablePickerWithCurrentLabels() throws TimeoutException {
        var table = view.table();
        int selectedIndex = indexOfTransactionWithLabels(table);
        Transaction selected = table.itemAt(selectedIndex);
        org.fintrax.model.Label label = applicationContext.getBean(LabelService.class)
                .getLabel(selected.getLabelIds().iterator().next()).orElseThrow();
        table.rightClickRow(selectedIndex).fireRowContextMenuAction(
                selectedIndex, I18n.get("contextMenu.setLabels"));
        var picker = table.picker();
        picker.waitUntilOpen();

        assertEquals(I18n.get("picker.select"), picker.saveButtonText());
        assertEquals(I18n.get("picker.labels.deselectAll"), picker.deselectAllButtonText());
        assertFalse(picker.isDeselectAllDisabled());
        picker.deselectAll();
        assertTrue(picker.isDeselectAllDisabled());
        picker.setSearchText(label.getName()).waitForOptions().setOptionChecked(label.getName(), true);
        assertFalse(picker.isDeselectAllDisabled());
        assertTrue(picker.isOptionChecked(label.getName()));
        assertTrue(picker.optionTexts().contains(label.getName()));
        picker.pressKeyOnSearch(KeyCode.ESCAPE).waitUntilClosed();
    }

    @Test
    void selectedLabelFilterCanDeselectItsLastLabel() throws TimeoutException {
        String suffix = String.valueOf(System.nanoTime());
        Label onlyLabel = applicationContext.getBean(LabelService.class)
                .createLabel("Filter only label " + suffix, "#1976d2", null);
        Transaction labeled = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("labeled-" + suffix).bookingDate(LocalDate.now())
                        .labelIds(Set.of(onlyLabel.getId())).build());
        Transaction unlabeled = applicationContext.getBean(TransactionService.class).createTransaction(
                Transaction.builder().originalPayee("unlabeled-" + suffix).bookingDate(LocalDate.now()).build());

        view.search().expand().selectLabels(Set.of(onlyLabel.getName()));
        assertEquals(List.of(labeled.getId()), view.table().transactionIds());

        view.search().openLabelPicker().picker().setOptionChecked(onlyLabel.getName(), false).save();

        assertTrue(view.table().transactionIds().contains(unlabeled.getId()));
        assertTrue(view.search().selectedLabelNames().isEmpty());
    }

    @Test
    void transactionTableAllowsMultipleSelection() {
        assertEquals(SelectionMode.MULTIPLE, view.table().selectionMode());
    }

    @Test
    void columnMenuReflectsVisibilityAndPersistsChanges() throws Exception {
        double originalWindowWidth = view.windowWidth();
        view.setWindowWidth(Math.max(originalWindowWidth, 1600));
        WaitForAsyncUtils.waitForFxEvents();
        var table = view.table();

        assertTrue(table.isColumnMenuOnLastColumn());
        assertEquals(List.of("col.bookingDate", "col.valueDate", "col.payee", "col.account", "col.purpose",
                        "col.amount", "col.balance", "col.category", "col.labels").stream()
                        .map(I18n::get).toList(),
                table.columnVisibilityMenuItems());
        assertTrue(table.areAllColumnVisibilityItemsSelected());
        assertTrue(table.isResetColumnsActionLast());

        try {
            table.setColumnMenuItemSelected("purpose", false);
            assertFalse(table.isColumnVisible("purpose"));
            assertFalse(table.isColumnMenuItemSelected("purpose"));
            assertTrue(applicationContext.getBean(SettingsService.class)
                    .getSettingValue("transaction.columns").contains("purpose=false"));

            table.moveColumn("bookingDate", 1);
            assertEquals("valueDate,date,payee,account,purpose,amount,balance,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("transaction.columns.order"));

            table.setSortOrder(List.of(
                    new TransactionTablePOM.Sort("bookingDate", TableColumn.SortType.DESCENDING),
                    new TransactionTablePOM.Sort("amount", TableColumn.SortType.ASCENDING)));
            assertEquals("date=DESCENDING,amount=ASCENDING",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("transaction.columns.sort"));

            view = view.refresh();
            table = view.table();
            assertTrue(table.rowCount() > 1);
            assertTrue(table.areRowsInSortOrder());
            assertEquals(List.of("col.valueDate", "col.bookingDate", "col.payee", "col.account", "col.purpose",
                            "col.amount", "col.balance", "col.category", "col.labels").stream()
                            .map(I18n::get).toList(),
                    table.dataColumnHeadings());
            assertFalse(table.isColumnVisible("purpose"));
            assertEquals(List.of("col.bookingDate", "col.amount").stream().map(I18n::get).toList(),
                    table.sortOrderHeadings());
            assertEquals(List.of(TableColumn.SortType.DESCENDING, TableColumn.SortType.ASCENDING),
                    table.sortOrderTypes());
            assertTrue(table.areSortIndicatorsVisibleAndCentered());

            assertFalse(table.sortOrderHeadings().isEmpty());
            table.resetColumns();
            assertTrue(table.areAllDataColumnsVisible());
            assertTrue(table.sortOrderHeadings().isEmpty());
            assertEquals("", applicationContext.getBean(SettingsService.class)
                    .getSettingValue("transaction.columns.sort"));
            assertEquals("date=true,valueDate=true,payee=true,account=true,purpose=true,amount=true,balance=true,category=true,labels=true",
                    applicationContext.getBean(SettingsService.class).getSettingValue("transaction.columns"));
            assertEquals("date,valueDate,payee,account,purpose,amount,balance,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("transaction.columns.order"));
        } finally {
            view.table().resetColumns();
            view.setWindowWidth(originalWindowWidth);
        }
    }

    @Test
    void bulkCategoryEditKeepsAllSelectedTransactionsSelected() throws TimeoutException {
        var table = view.table();
        table.clearSelection().selectRows(0, 1);
        List<Long> selectedIds = table.selectedTransactionIds();

        table.rightClickRow(0);
        assertEquals(List.of(0, 1), table.selectedRowIndices().stream().sorted().toList());
        table.fireRowContextMenuAction(0, I18n.get("contextMenu.setCategory"));
        var picker = table.picker();
        picker.waitUntilOpen().waitForOptions().pressKeyOnSearch(KeyCode.ENTER).waitUntilClosed();

        assertEquals(selectedIds, table.selectedTransactionIds());
    }

    @Test
    void contextMenuPickerClosesWhenClickingOutside() throws TimeoutException {
        var picker = view.table().openAssignmentPickerFromContextMenu(0, I18n.get("contextMenu.setCategory"));
        assertTrue(picker.isOpen());
        view.search().pressSearchFieldOutsidePicker();
        picker.waitUntilClosed();
    }

    @Test
    void assignmentDropdownButtonsToggleCategoryAndLabelPickers() throws TimeoutException {
        var table = view.table();
        Transaction categoryTransaction = table.items().stream()
                .filter(transaction -> transaction.getCategoryId() != null).findFirst().orElseThrow();
        table.openAssignmentCellPicker(categoryTransaction, TransactionTablePOM.CATEGORY_COLUMN_ID);
        assertTrue(table.picker().isOpen());
        table.closeAssignmentCellPicker(categoryTransaction, TransactionTablePOM.CATEGORY_COLUMN_ID);
        assertFalse(table.picker().isOpen());

        Transaction labeledTransaction = table.items().stream()
                .filter(transaction -> transaction.getLabelIds() != null && !transaction.getLabelIds().isEmpty())
                .findFirst().orElseThrow();
        table.openAssignmentCellPicker(labeledTransaction, TransactionTablePOM.LABELS_COLUMN_ID);
        assertTrue(table.picker().isOpen());
        table.closeAssignmentCellPicker(labeledTransaction, TransactionTablePOM.LABELS_COLUMN_ID);
        assertFalse(table.picker().isOpen());
    }

    @Test
    void bulkLabelEditKeepsAllSelectedTransactionsSelected() throws TimeoutException {
        var table = view.table();
        table.clearSelection().selectRows(0, 1);
        List<Long> selectedIds = table.selectedTransactionIds();

        table.rightClickRow(0);
        assertEquals(List.of(0, 1), table.selectedRowIndices().stream().sorted().toList());
        table.fireRowContextMenuAction(0, I18n.get("contextMenu.setLabels"));
        table.picker().waitUntilOpen().save().waitUntilClosed();

        assertEquals(selectedIds, table.selectedTransactionIds());
    }

    @Test
    void rightClickingSelectedRowKeepsMultipleSelection() {
        var table = view.table();
        table.clearSelection().selectRows(0, 1).rightClickRow(0);

        assertEquals(List.of(0, 1), table.selectedRowIndices().stream().sorted().toList());
        table.dismissContextMenu();
    }

    @Test
    void rightClickingUnselectedRowSelectsOnlyThatRow() {
        var table = view.table();
        table.clearSelection().selectRows(0, 1).rightClickRow(2);

        assertEquals(List.of(2), table.selectedRowIndices().stream().sorted().toList());
        table.dismissContextMenu();
    }

    @Test
    void transactionRowContextMenuContainsCategoryAndLabelActions() {
        var table = view.table();
        assertNotNull(table.rowContextMenu(0));
        assertEquals(List.of(
                        I18n.get("contextMenu.setCategory"),
                        I18n.get("contextMenu.setLabels"),
                        I18n.get("contextMenu.createRule")),
                table.rowContextMenuItems(0));
    }

    @Test
    void creatingRuleFromTransactionPrefillsEditableConditionsAndActions() throws TimeoutException {
        var table = view.table();
        int rowIndex = table.indexOf(testCategoryTransaction);
        assertTrue(rowIndex >= 0);
        Category replacementParent = applicationContext.getBean(CategoryService.class)
                .createCategory("Rule dialog parent " + System.nanoTime(), null, null);
        Category replacementCategory = applicationContext.getBean(CategoryService.class)
                .createCategory("Rule dialog category " + System.nanoTime(), replacementParent.getId(), null);
        String replacementCategoryPath = replacementParent.getName() + " → " + replacementCategory.getName();

        var editor = view.createRuleFrom(testCategoryTransaction);
        assertEquals(2, editor.conditionCount());
        String purposeField = I18n.get("ruleEditor.field.purpose");
        assertEquals(testCategoryTransaction.displayPurpose(), editor.conditionValue(purposeField));
        editor.setCondition(purposeField, I18n.get("ruleEditor.operator.is"), "Edited transaction purpose");

        String assignCategory = I18n.get("ruleEditor.action.assignCategory");
        assertEquals(testCategory.getName(), editor.actionTargetText(assignCategory));
        editor.chooseActionTarget(assignCategory, replacementCategory.getName());
        assertEquals(replacementCategoryPath, editor.actionTargetText(assignCategory));

        assertEquals(I18n.get("ruleEditor.matchMode.all"), editor.matchMode());
        editor.setMatchMode(I18n.get("ruleEditor.matchMode.any")).save();
        String payee = testCategoryTransaction.getPayeeDisplay() == null
                ? testCategoryTransaction.getOriginalPayee()
                : testCategoryTransaction.getPayeeDisplay();
        String expectedRuleName = I18n.get("dialog.createRule.defaultNameForPayee", payee);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> applicationContext.getBean(RuleService.class)
                .getAllRules().stream().anyMatch(rule -> rule.getName().equals(expectedRuleName)));

        Rule created = applicationContext.getBean(RuleService.class).getAllRules().stream()
                .filter(rule -> rule.getName().equals(expectedRuleName))
                .findFirst().orElseThrow();
        assertEquals(RuleMatchMode.ANY, created.getMatchMode());
        assertEquals(List.of(MatchField.PAYEE_NAME, MatchField.PURPOSE),
                created.getConditions().stream().map(RuleCondition::getMatchField).toList());
        assertEquals(List.of(payee, "Edited transaction purpose"),
                created.getConditions().stream().map(RuleCondition::getValue).toList());
        assertEquals(List.of(Operator.CONTAINS, Operator.EQUALS),
                created.getConditions().stream().map(RuleCondition::getOperator).toList());
        assertEquals(1, created.getActions().stream()
                .filter(action -> action.getActionType() == ActionType.ASSIGN_CATEGORY
                        && replacementCategory.getId().equals(action.getCategoryId())).count());
        assertTrue(created.getActions().stream().anyMatch(action -> action.getActionType() == ActionType.ADD_LABEL
                && testCategoryTransaction.getLabelIds().contains(action.getLabelId())));
    }

    @Test
    void creatingRuleWithoutTransactionActionsRequiresChoosingAnAction() throws TimeoutException {
        detailSparseTransaction.setCategoryId(null);
        detailSparseTransaction.setLabelIds(new HashSet<>());
        view = view.refresh();
        var table = view.table();
        int rowIndex = table.indexOf(detailSparseTransaction);
        assertTrue(rowIndex >= 0);

        var editor = view.createRuleFrom(detailSparseTransaction);
        assertTrue(editor.isSaveDisabled());
        assertEquals(1, editor.actionCount());

        String categoryName = "Created category action " + System.nanoTime();
        String labelName = "Created label action " + System.nanoTime();
        String assignCategory = I18n.get("ruleEditor.action.assignCategory");
        editor.setActionType(0, assignCategory);
        editor.toggleActionTargetPicker(0);
        var picker = view.table().picker().waitUntilOpen();
        editor.toggleActionTargetPicker(0);
        picker.waitUntilClosed();
        editor.createActionTarget(assignCategory, categoryName);
        editor.chooseActionTarget(assignCategory, categoryName);

        editor.addAction();
        String assignLabel = I18n.get("ruleEditor.action.assignLabel");
        editor.setActionType(1, assignLabel);
        editor.toggleActionTargetPicker(1);
        picker.waitUntilOpen();
        editor.toggleActionTargetPicker(1);
        picker.waitUntilClosed();
        editor.createActionTarget(assignLabel, labelName);
        editor.chooseActionTarget(assignLabel, labelName);
        assertFalse(editor.isSaveDisabled());

        String ruleName = editor.name();
        editor.save();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> applicationContext.getBean(RuleService.class)
                .getAllRules().stream().anyMatch(rule -> rule.getName().equals(ruleName)));

        Rule created = applicationContext.getBean(RuleService.class).getAllRules().stream()
                .filter(rule -> rule.getName().equals(ruleName)).findFirst().orElseThrow();
        Category createdCategory = applicationContext.getBean(CategoryService.class).getAllCategories().stream()
                .filter(category -> category.getName().equals(categoryName)).findFirst().orElseThrow();
        org.fintrax.model.Label createdLabel = applicationContext.getBean(LabelService.class).getAllLabels().stream()
                .filter(label -> label.getName().equals(labelName)).findFirst().orElseThrow();
        assertEquals(createdCategory.getId(), created.getActions().stream()
                .filter(action -> action.getActionType() == ActionType.ASSIGN_CATEGORY)
                .map(RuleAction::getCategoryId).findFirst().orElseThrow());
        assertEquals(createdLabel.getId(), created.getActions().stream()
                .filter(action -> action.getActionType() == ActionType.ADD_LABEL)
                .map(RuleAction::getLabelId).findFirst().orElseThrow());
        assertEquals("#1976d2", createdLabel.getColor());
    }

    @Test
    void creatingUnmatchedCategoryAssignsItToSelectedTransaction() throws TimeoutException {
        var table = view.table();
        Transaction selected = table.itemAt(0);
        String name = "Picker category " + System.nanoTime();

        var picker = table.openAssignmentPickerFromContextMenu(0, I18n.get("contextMenu.setCategory"));
        picker.setSearchText(name).waitForCreateAction().create();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                applicationContext.getBean(CategoryService.class).getAllCategories().stream()
                        .anyMatch(category -> category.getName().equals(name)));

        Category created = applicationContext.getBean(CategoryService.class).getAllCategories().stream()
                .filter(category -> category.getName().equals(name)).findFirst().orElseThrow();
        assertEquals(created.getId(), applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getCategoryId());
    }

    @Test
    void creatingUnmatchedLabelAddsItToSelectedTransaction() throws TimeoutException {
        var table = view.table();
        Transaction selected = table.itemAt(0);
        String name = "Picker label " + System.nanoTime();

        var picker = table.openAssignmentPickerFromContextMenu(0, I18n.get("contextMenu.setLabels"));
        picker.setSearchText(name).waitForCreateAction().create().save();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                applicationContext.getBean(LabelService.class).getAllLabels().stream()
                        .anyMatch(label -> label.getName().equals(name)));

        org.fintrax.model.Label created = applicationContext.getBean(LabelService.class).getAllLabels().stream()
                .filter(label -> label.getName().equals(name)).findFirst().orElseThrow();
        assertTrue(applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getLabelIds().contains(created.getId()));
    }

    @Test
    void spaceTogglingSelectedLabelRemovesLabelFromTransaction() throws TimeoutException {
        var table = view.table();
        Transaction selected = table.itemAt(0);
        Set<Long> originalIds = Set.copyOf(selected.getLabelIds());
        assertFalse(originalIds.isEmpty());

        var picker = table.openAssignmentPickerFromContextMenu(0, I18n.get("contextMenu.setLabels"));
        Long removedId = originalIds.iterator().next();
        org.fintrax.model.Label removedLabel = applicationContext.getBean(LabelService.class)
                .getLabel(removedId).orElseThrow();
        picker.setSearchText(removedLabel.getName()).waitForOptionCount(1)
                .toggleOptionWithSpace(removedLabel.getName());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !picker.isOptionChecked(removedLabel.getName()));
        picker.pressKeyOnList(KeyCode.ENTER).waitUntilClosed();

        Set<Long> updatedIds = applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getLabelIds();
        assertFalse(updatedIds.contains(removedLabel.getId()));
        assertEquals(originalIds.size() - 1, updatedIds.size());
    }

    @Test
    void categoryPickerCanClearAssignment() throws TimeoutException {
        var table = view.table();
        int selectedIndex = indexOfTransactionWithCategory(table);
        Transaction selected = table.itemAt(selectedIndex);
        var picker = table.openAssignmentPickerFromContextMenu(selectedIndex, I18n.get("contextMenu.setCategory"));
        Category currentCategory = applicationContext.getBean(CategoryService.class)
                .getCategory(selected.getCategoryId()).orElseThrow();
        assertTrue(picker.isSelectedOption(currentCategory));
        picker.clear();

        assertNull(applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getCategoryId());
    }

    @Test
    void typingExactCategoryAndPressingEnterAppliesIt() throws TimeoutException {
        var table = view.table();
        int rowIndex = indexOfTransactionWithCategory(table);
        Transaction selected = table.itemAt(rowIndex);
        Category target = applicationContext.getBean(CategoryService.class)
                .createCategory("Fast edit " + System.nanoTime(), null, null);

        var picker = table.openAssignmentPickerFromContextMenu(rowIndex, I18n.get("contextMenu.setCategory"));
        picker.setSearchText(target.getName());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> picker.isSelectedOption(target));
        picker.pressKeyOnSearch(KeyCode.ENTER).waitUntilClosed();

        assertEquals(target.getId(), applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getCategoryId());
    }

    @Test
    void detailPanelShowsTransactionProperties() {
        testCategoryTransaction.setBooked(false);
        showTransactionDetail(testCategoryTransaction);
        assertFalse(view.details().isAdditionalInformationExpanded());
        view.details().setAdditionalInformationExpanded(true);
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale());
        assertEquals(expectedAccountName(), view.details().account());
        assertEquals(testCategoryTransaction.getBookingDate().format(dateFormatter), view.details().bookingDate());
        assertEquals(testCategoryTransaction.getValueDate().format(dateFormatter), view.details().valueDate());
        assertEquals(testCategoryTransaction.getOriginalPayee(), view.details().originalPayee());
        assertEquals(testCategoryTransaction.getPurpose(), view.details().purpose());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", testCategoryTransaction.getAmount()),
                view.details().amount());
        assertEquals("", view.details().balance());
        assertEquals(testCategory.getName(), view.details().category());
        org.fintrax.model.Label testLabel = applicationContext.getBean(LabelService.class)
                .getLabel(testCategoryTransaction.getLabelIds().iterator().next()).orElseThrow();
        assertEquals(List.of(testLabel.getName()), view.details().labelNames());
        assertEquals("", view.details().note());
        assertEquals("", view.details().transactionType());
        assertEquals(I18n.get("detail.status.pending"), view.details().bookingStatus());
        assertEquals(I18n.get("detail.bookingStatus"), view.details().propertyLabelText("bookingStatus"));
        assertTrue(view.details().isPending());
        assertTrue(view.details().propertyLabelWraps("originalPayee"));
        assertEquals("", view.details().endToEndId());
        assertEquals("", view.details().mandateId());
        assertEquals("", view.details().creditorId());
        assertEquals("", view.details().customerReference());
        assertEquals("", view.details().primanota());
        assertEquals("", view.details().gvCode());
        assertEquals("", view.details().payee());
    }

    @Test
    void detailPanelDoesNotExposeEditablePropertiesOrSaveAction() {
        showTransactionDetail(testCategoryTransaction);

        assertTrue(view.details().hasNoEditableFieldsOrSaveAction());
    }

    @Test
    void openingDetailsResizesPanelToShowAllProperties() throws TimeoutException {
        showTransactionDetail(testCategoryTransaction);
        try {
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> view.details().viewportFitsContent());
        } catch (TimeoutException timeout) {
            System.err.println("Transaction details sizing metrics: "
                    + view.details().sizingMetrics());
            throw new AssertionError("Details panel height=" + view.details().panelHeight(), timeout);
        }
        assertTrue(view.details().viewportFitsContent());
    }

    @Test
    void detailPanelKeepsUnavailablePropertiesWithEmptyValues() {
        detailSparseTransaction.setAccountId(null);
        detailSparseTransaction.setValueDate(null);
        detailSparseTransaction.setPurpose(null);
        detailSparseTransaction.setBalanceAfter(null);
        detailSparseTransaction.setTransactionType(null);
        detailSparseTransaction.setCategoryId(null);
        detailSparseTransaction.setLabelIds(new HashSet<>());
        detailSparseTransaction.setNote(null);
        detailSparseTransaction.setPayeeDisplay(null);
        view = view.refresh();
        showTransactionDetail(detailSparseTransaction);
        view.details().setAdditionalInformationExpanded(true);

        for (String property : List.of("account", "valueDate", "purpose", "balance", "transactionType",
                "category", "labels", "note", "payee", "endToEndId", "mandateId", "creditorId",
                "customerReference", "primanota", "gvCode")) {
            assertTrue(view.details().propertyIsVisible(property));
            assertTrue(view.details().propertyIsEmpty(property));
        }
        assertTrue(view.details().propertyIsVisible("bookingDate"));
        assertTrue(view.details().propertyIsVisible("originalPayee"));
        assertEquals(2, view.details().propertyLabelColumn("originalPayee"));
        assertEquals(3, view.details().propertyValueColumn("originalPayee"));
    }

    private void showTransactionDetail(Transaction transaction) {
        int row = view.table().indexOf(transaction);
        if (row < 0) throw new AssertionError("Expected transaction to be visible in the table");
        view.table().clearSelection().selectRow(row);
        view.details().toggle();
    }

    private int indexOfTransactionWithCategory(TransactionTablePOM table) {
        for (int index = 0; index < table.rowCount(); index++) {
            if (table.itemAt(index).getCategoryId() != null) return index;
        }
        throw new AssertionError("Expected transaction with category");
    }

    private int indexOfTransactionWithLabels(TransactionTablePOM table) {
        for (int index = 0; index < table.rowCount(); index++) {
            Set<Long> labelIds = table.itemAt(index).getLabelIds();
            if (labelIds != null && !labelIds.isEmpty()) return index;
        }
        throw new AssertionError("Expected transaction with labels");
    }

}
