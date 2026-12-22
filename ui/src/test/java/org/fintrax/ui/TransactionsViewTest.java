package org.fintrax.ui;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.event.Event;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TitledPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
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
import org.kordamp.ikonli.javafx.FontIcon;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.testfx.util.WaitForAsyncUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
        view = showView(stage, "transactions", TransactionViewPOM::new);
        useAllTimeDatePreset(initialRoot());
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
        TableCell<?, ?> payeeCell = table.cellFor(testCategoryTransaction, TransactionTablePOM.PAYEE_COLUMN_ID);
        TableRow<Transaction> row = table.rowFor(table.indexOf(testCategoryTransaction));
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(payeeCell.getFont().getStyle().contains("Bold"));

        interact(() -> Event.fireEvent(row, new MouseEvent(MouseEvent.MOUSE_CLICKED,
                1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(row, 1, 1))));
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(applicationContext.getBean(NewTransactionState.class)
                .isUnviewedNew(testCategoryTransaction.getId()));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(payeeCell.getFont().getStyle().contains("Bold"));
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
        interact(lookup("#toggleAdditionalFiltersButton").<Button>query()::fire);
        Button labelFilter = lookup("#labelFilterButton").query();
        Button categoryFilter = lookup("#categoryFilter").query();
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(categoryFilter.getHeight(), labelFilter.getHeight(), 0.5);
        Node dropdownIcon = ((HBox) labelFilter.getGraphic()).getChildren().getLast();
        Bounds buttonBounds = labelFilter.localToScene(labelFilter.getBoundsInLocal());
        Bounds iconBounds = dropdownIcon.localToScene(dropdownIcon.getBoundsInLocal());
        assertTrue(buttonBounds.getMaxX() - iconBounds.getMaxX() < 20,
                "dropdown icon should be right-aligned within the label filter button");

        interact(labelFilter::fire);
        waitForPicker();
        assertEquals(1, lookup("#searchableDropdownPicker").queryAll().size());

        interact(labelFilter::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#searchableDropdownPicker").tryQuery().isEmpty());
    }

    @Test
    void transactionTableShowsHorizontalScrollbarWhenColumnsDoNotFit() throws TimeoutException {
        TableView<?> table = lookup("#transactionTable").query();
        double originalWindowWidth = table.getScene().getWindow().getWidth();

        try {
            interact(() -> table.getScene().getWindow().setWidth(640));

            ScrollBar horizontalScrollBar = table.lookupAll(".scroll-bar").stream()
                    .filter(ScrollBar.class::isInstance)
                    .map(ScrollBar.class::cast)
                    .filter(scrollBar -> scrollBar.getOrientation() == Orientation.HORIZONTAL)
                    .findFirst()
                    .orElseThrow();
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, horizontalScrollBar::isVisible);
            assertTrue(horizontalScrollBar.isVisible());
        } finally {
            interact(() -> table.getScene().getWindow().setWidth(originalWindowWidth));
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
        assertFalse(lookup("#additionalFilters").query().isVisible());
        Button resetButton = lookup("#clearFiltersButton").query();
        Button toggleButton = lookup("#toggleAdditionalFiltersButton").query();
        assertTrue(toggleButton.isVisible());
        assertEquals("", resetButton.getText());
        assertEquals("", toggleButton.getText());
        assertEquals(I18n.get("button.clearFilters"), resetButton.getAccessibleText());
        assertEquals(I18n.get("button.showAdditionalFilters"), toggleButton.getAccessibleText());
        assertSame(resetButton.getParent(), toggleButton.getParent());
        assertEquals("fth-rotate-ccw", ((FontIcon) resetButton.getGraphic()).getIconLiteral());
        assertEquals("fth-chevron-down", ((FontIcon) toggleButton.getGraphic()).getIconLiteral());
        assertTrue(lookup("#searchField").query().isVisible());
        assertTrue(lookup("#datePresetFilter").query().isVisible());
        assertTrue(lookup("#fromDateFilter").query().isVisible());
        assertTrue(lookup("#toDateFilter").query().isVisible());
        assertTrue(lookup("#clearFiltersButton").query().isVisible());
        assertFalse(lookup("#collapsedFilterSummary").query().isVisible());
    }

    @Test
    void collapsedSummaryListsConfiguredAdditionalFiltersAndFiltersCanBeExpanded() throws TimeoutException {
        Button toggleFiltersButton = lookup("#toggleAdditionalFiltersButton").query();
        String categoryName = testCategory.getName();

        view.search().expand();
        assertEquals("fth-chevron-up", ((FontIcon) toggleFiltersButton.getGraphic()).getIconLiteral());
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
            TableCell<?, ?> cell = table.cellFor(transaction, columnId);
            Node pickerButton = cell.lookup(".assignment-picker-button");
            assertNotNull(pickerButton.getScene(), "picker button should be attached to the transaction table");
            assertNotNull(pickerButton.localToScreen(pickerButton.getBoundsInLocal()),
                    "picker button should have screen coordinates");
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

        assertTrue(lookup("#pickerClear").<Button>query().isVisible());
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

        Button selectButton = lookup("#pickerSave").query();
        Button deselectAllButton = lookup("#pickerDeselectAll").query();
        assertEquals(I18n.get("picker.select"), selectButton.getText());
        assertEquals(I18n.get("picker.labels.deselectAll"), deselectAllButton.getText());
        assertFalse(deselectAllButton.isDisabled());
        interact(deselectAllButton::fire);
        assertTrue(deselectAllButton.isDisabled());
        picker.setSearchText(label.getName()).waitForOptions().setOptionChecked(label.getName(), true);
        assertFalse(deselectAllButton.isDisabled());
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        Stage stage = (Stage) table.getScene().getWindow();
        double originalWindowWidth = stage.getWidth();
        interact(() -> stage.setWidth(Math.max(originalWindowWidth, 1600)));
        WaitForAsyncUtils.waitForFxEvents();
        MenuButton columnMenu = lookup("#columnMenuButton").query();

        assertSame(columnMenu, table.getColumns().getLast().getGraphic());
        List<CheckMenuItem> columnItems = columnMenu.getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast)
                .toList();
        assertEquals(List.of("col.bookingDate", "col.valueDate", "col.payee", "col.account", "col.purpose",
                        "col.amount", "col.balance", "col.category", "col.labels").stream()
                        .map(I18n::get).toList(),
                columnItems.stream().map(MenuItem::getText).toList());
        assertTrue(columnItems.stream().allMatch(CheckMenuItem::isSelected));
        assertEquals(I18n.get("button.columns.reset"), columnMenu.getItems().getLast().getText());

        var initialColumnOrder = List.copyOf(table.getColumns());
        Parent originalRoot = table.getScene().getRoot();
        CheckMenuItem purposeItem = columnItems.stream()
                .filter(item -> I18n.get("col.purpose").equals(item.getText()))
                .findFirst().orElseThrow();
        try {
            interact(() -> purposeItem.setSelected(false));

            assertFalse(table.getColumns().stream()
                    .filter(column -> I18n.get("col.purpose").equals(column.getText()))
                    .findFirst().orElseThrow().isVisible());
            assertFalse(purposeItem.isSelected());
            assertTrue(applicationContext.getBean(SettingsService.class)
                    .getSettingValue("transaction.columns").contains("purpose=false"));

            interact(() -> {
                var bookingDateColumn = table.getColumns().remove(0);
                table.getColumns().add(1, bookingDateColumn);
            });
            assertEquals("valueDate,date,payee,account,purpose,amount,balance,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("transaction.columns.order"));

            TableColumn<Transaction, ?> dateColumn = table.getColumns().stream()
                    .filter(column -> I18n.get("col.bookingDate").equals(column.getText()))
                    .findFirst().orElseThrow();
            TableColumn<Transaction, ?> amountColumn = table.getColumns().stream()
                    .filter(column -> I18n.get("col.amount").equals(column.getText()))
                    .findFirst().orElseThrow();
            interact(() -> {
                dateColumn.setSortType(TableColumn.SortType.DESCENDING);
                amountColumn.setSortType(TableColumn.SortType.ASCENDING);
                table.getSortOrder().setAll(dateColumn, amountColumn);
            });
            assertEquals("date=DESCENDING,amount=ASCENDING",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("transaction.columns.sort"));

            view = view.refresh();
            TableView<Transaction> restoredTable = lookup("#transactionTable").query();
            assertTrue(restoredTable.getItems().size() > 1);
            List<Transaction> displayedRows = List.copyOf(restoredTable.getItems());
            List<Transaction> sortedRows = new ArrayList<>(displayedRows);
            sortedRows.sort(restoredTable.getComparator());
            assertEquals(sortedRows, displayedRows);
            assertEquals(List.of("col.valueDate", "col.bookingDate", "col.payee", "col.account", "col.purpose",
                            "col.amount", "col.balance", "col.category", "col.labels").stream()
                            .map(I18n::get).toList(),
                    restoredTable.getColumns().stream().limit(9).map(TableColumn::getText).toList());
            assertFalse(restoredTable.getColumns().stream()
                    .filter(column -> I18n.get("col.purpose").equals(column.getText()))
                    .findFirst().orElseThrow().isVisible());
            assertEquals(List.of("col.bookingDate", "col.amount").stream().map(I18n::get).toList(),
                    restoredTable.getSortOrder().stream().map(TableColumn::getText).toList());
            assertEquals(List.of(TableColumn.SortType.DESCENDING, TableColumn.SortType.ASCENDING),
                    restoredTable.getSortOrder().stream().map(TableColumn::getSortType).toList());
            interact(() -> {
                FintraxUI.configureScene(restoredTable.getScene());
                restoredTable.applyCss();
            });
            for (TableColumn<Transaction, ?> sortedColumn : restoredTable.getSortOrder()) {
                Node header = tableColumnHeader(restoredTable, sortedColumn.getText());
                Node sortArrow = header.lookup(".arrow");
                assertNotNull(sortArrow);
                assertTrue(sortArrow.isVisible());
                assertSortDotsCentered(header, sortArrow);
            }

            MenuButton restoredMenu = lookup("#columnMenuButton").query();
            assertFalse(restoredTable.getSortOrder().isEmpty());
            interact(restoredMenu.getItems().getLast()::fire);
            assertTrue(restoredTable.getColumns().stream().limit(9)
                    .allMatch(TableColumn::isVisible));
            assertTrue(restoredTable.getSortOrder().isEmpty());
            assertEquals("", applicationContext.getBean(SettingsService.class)
                    .getSettingValue("transaction.columns.sort"));
            assertEquals("date=true,valueDate=true,payee=true,account=true,purpose=true,amount=true,balance=true,category=true,labels=true",
                    applicationContext.getBean(SettingsService.class).getSettingValue("transaction.columns"));
            assertEquals("date,valueDate,payee,account,purpose,amount,balance,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("transaction.columns.order"));
        } finally {
            interact(() -> {
                purposeItem.setSelected(true);
                table.getColumns().setAll(initialColumnOrder);
                stage.getScene().setRoot(originalRoot);
                stage.setWidth(originalWindowWidth);
            });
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        openPickerFromContextMenu(table, 0, 0);

        assertTrue(lookup("#pickerSearch").tryQuery().isPresent());
        TextField outsideTarget = lookup("#searchField").query();
        interact(() -> Event.fireEvent(outsideTarget, new MouseEvent(MouseEvent.MOUSE_PRESSED,
                1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false,
                true, false, false, true, false, true,
                new PickResult(outsideTarget, 1, 1))));
        waitForPickerToClose();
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
        press(KeyCode.ESCAPE);
    }

    @Test
    void rightClickingUnselectedRowSelectsOnlyThatRow() {
        var table = view.table();
        table.clearSelection().selectRows(0, 1).rightClickRow(2);

        assertEquals(List.of(2), table.selectedRowIndices().stream().sorted().toList());
        press(KeyCode.ESCAPE);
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        int rowIndex = table.getItems().indexOf(testCategoryTransaction);
        assertTrue(rowIndex >= 0);
        Category replacementParent = applicationContext.getBean(CategoryService.class)
                .createCategory("Rule dialog parent " + System.nanoTime(), null, null);
        Category replacementCategory = applicationContext.getBean(CategoryService.class)
                .createCategory("Rule dialog category " + System.nanoTime(), replacementParent.getId(), null);
        String replacementCategoryPath = replacementParent.getName() + " → " + replacementCategory.getName();

        scrollToRow(table, rowIndex);
        Platform.runLater(() -> rowFor(table, rowIndex).getContextMenu().getItems().get(2).fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#createRuleSave").tryQuery().isPresent());

        List<GridPane> conditions = rows(".rule-condition-row");
        assertEquals(2, conditions.size());
        GridPane purposeCondition = conditions.stream()
                .filter(row -> comboBoxAt(row, 0).getValue().equals(I18n.get("ruleEditor.field.purpose")))
                .findFirst().orElseThrow();
        assertEquals(testCategoryTransaction.displayPurpose(),
                ((TextField) purposeCondition.getChildren().get(2)).getText());

        interact(() -> {
            comboBoxAt(purposeCondition, 1).setValue(I18n.get("ruleEditor.operator.is"));
            ((TextField) purposeCondition.getChildren().get(2)).setText("Edited transaction purpose");
        });

        GridPane categoryAction = rows(".rule-action-row").stream()
                .filter(row -> comboBoxAt(row, 0).getValue().equals(I18n.get("ruleEditor.action.assignCategory")))
                .findFirst().orElseThrow();
        Button categoryChoice = (Button) categoryAction.getChildren().get(1);
        assertEquals(testCategory.getName(), categoryChoice.getText());
        choosePickerOption(categoryChoice, replacementCategory.getName());
        assertEquals(replacementCategoryPath, categoryChoice.getText());

        ComboBox<String> matchMode = lookup("#conditionMatchModeCombo").query();
        assertEquals(I18n.get("ruleEditor.matchMode.all"), matchMode.getValue());
        interact(() -> matchMode.setValue(I18n.get("ruleEditor.matchMode.any")));

        interact(lookup("#createRuleSave").<Button>query()::fire);
        String payee = testCategoryTransaction.getPayeeDisplay() == null
                ? testCategoryTransaction.getOriginalPayee()
                : testCategoryTransaction.getPayeeDisplay();
        String expectedRuleName = "Rule for " + payee;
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        int rowIndex = table.getItems().indexOf(detailSparseTransaction);
        assertTrue(rowIndex >= 0);

        scrollToRow(table, rowIndex);
        Platform.runLater(() -> rowFor(table, rowIndex).getContextMenu().getItems().get(2).fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#createRuleSave").tryQuery().isPresent());
        assertTrue(lookup("#createRuleSave").<Button>query().isDisabled());
        assertEquals(1, rows(".rule-action-row").size());

        String categoryName = "Created category action " + System.nanoTime();
        String labelName = "Created label action " + System.nanoTime();
        GridPane categoryAction = rows(".rule-action-row").get(0);
        interact(() -> comboBoxAt(categoryAction, 0)
                .setValue(I18n.get("ruleEditor.action.assignCategory")));
        Button categoryTarget = (Button) categoryAction.getChildren().get(1);
        assertPickerButtonToggles(categoryTarget);
        createPickerOption(categoryTarget, categoryName);
        reopenAndChoosePickerOption(categoryTarget, categoryName);

        interact(lookup("#addRuleActionButton").<Button>query()::fire);
        GridPane labelAction = rows(".rule-action-row").get(1);
        interact(() -> comboBoxAt(labelAction, 0)
                .setValue(I18n.get("ruleEditor.action.assignLabel")));
        Button labelTarget = (Button) labelAction.getChildren().get(1);
        assertPickerButtonToggles(labelTarget);
        createPickerOption(labelTarget, labelName);
        reopenAndChoosePickerOption(labelTarget, labelName);
        assertFalse(lookup("#createRuleSave").<Button>query().isDisabled());

        String ruleName = lookup("#ruleNameField").<TextField>query().getText();
        interact(lookup("#createRuleSave").<Button>query()::fire);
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        Transaction selected = table.getItems().get(0);
        String name = "Picker category " + System.nanoTime();

        openPickerFromContextMenu(table, 0, 0);
        interact(() -> lookup("#pickerSearch").<javafx.scene.control.TextField>query().setText(name));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerCreateButton").tryQuery().isPresent()
                        && lookup("#pickerCreateButton").<Button>query().isVisible());
        assertTrue(lookup("#pickerCreateButton").<Button>query().isVisible());
        interact(lookup("#pickerCreateButton").<Button>query()::fire);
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        Transaction selected = table.getItems().get(0);
        String name = "Picker label " + System.nanoTime();

        openPickerFromContextMenu(table, 0, 1);
        interact(() -> lookup("#pickerSearch").<javafx.scene.control.TextField>query().setText(name));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerCreateButton").tryQuery().isPresent()
                        && lookup("#pickerCreateButton").<Button>query().isVisible());
        interact(lookup("#pickerCreateButton").<Button>query()::fire);
        interact(lookup("#pickerSave").<Button>query()::fire);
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
        TableView<Transaction> table = lookup("#transactionTable").query();
        Transaction selected = table.getItems().get(0);
        Set<Long> originalIds = Set.copyOf(selected.getLabelIds());
        assertFalse(originalIds.isEmpty());

        openPickerFromContextMenu(table, 0, 1);
        Long removedId = originalIds.iterator().next();
        org.fintrax.model.Label removedLabel = applicationContext.getBean(LabelService.class)
                .getLabel(removedId).orElseThrow();
        interact(() -> lookup("#pickerSearch").<TextField>query().setText(removedLabel.getName()));
        javafx.scene.control.ListView<org.fintrax.model.Label> options = lookup("#pickerList").query();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> options.getItems().size() == 1);
        interact(() -> {
            options.getSelectionModel().select(removedLabel);
            options.requestFocus();
            Event.fireEvent(options, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE,
                    false, false, false, false));
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> options.lookupAll(".list-cell").stream()
                .filter(javafx.scene.control.ListCell.class::isInstance)
                .map(node -> (javafx.scene.control.ListCell<org.fintrax.model.Label>) node)
                .filter(cell -> !cell.isEmpty() && removedId.equals(cell.getItem().getId()))
                .anyMatch(cell -> cell.getGraphic() instanceof HBox graphic
                        && !((javafx.scene.control.CheckBox) graphic.getChildren().getFirst()).isSelected()));
        interact(() -> Event.fireEvent(options, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                false, false, false, false)));

        Set<Long> updatedIds = applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getLabelIds();
        assertFalse(updatedIds.contains(removedLabel.getId()));
        assertEquals(originalIds.size() - 1, updatedIds.size());
    }

    @Test
    void categoryPickerCanClearAssignment() throws TimeoutException {
        TableView<Transaction> table = lookup("#transactionTable").query();
        int selectedIndex = indexOfTransactionWithCategory(table);
        Transaction selected = table.getItems().get(selectedIndex);
        openPickerFromContextMenu(table, selectedIndex, 0);
        javafx.scene.control.ListView<Category> categoryList = lookup("#pickerList").query();
        Category currentCategory = applicationContext.getBean(CategoryService.class)
                .getCategory(selected.getCategoryId()).orElseThrow();
        assertEquals(currentCategory.getId(), categoryList.getSelectionModel().getSelectedItem().getId());
        interact(lookup("#pickerClear").<Button>query()::fire);

        assertNull(applicationContext.getBean(TransactionService.class)
                .getTransaction(selected.getId()).orElseThrow().getCategoryId());
    }

    @Test
    void typingExactCategoryAndPressingEnterAppliesIt() throws TimeoutException {
        TableView<Transaction> table = lookup("#transactionTable").query();
        int rowIndex = indexOfTransactionWithCategory(table);
        Transaction selected = table.getItems().get(rowIndex);
        Category target = applicationContext.getBean(CategoryService.class)
                .createCategory("Fast edit " + System.nanoTime(), null, null);

        openPickerFromContextMenu(table, rowIndex, 0);
        interact(() -> lookup("#pickerSearch").<javafx.scene.control.TextField>query().setText(target.getName()));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerList").<javafx.scene.control.ListView<Category>>query()
                        .getSelectionModel().getSelectedItem() != null
                        && target.getId().equals(lookup("#pickerList")
                        .<javafx.scene.control.ListView<Category>>query()
                        .getSelectionModel().getSelectedItem().getId()));
        fireEnterOnPicker();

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
        assertEquals(I18n.get("detail.bookingStatus"), detailText("#bookingStatusKey"));
        assertTrue(view.details().isPending());
        assertTrue(lookup("#originalPayeeKey").<javafx.scene.control.Label>query().isWrapText());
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

        assertFalse(lookup("#payeeField").tryQuery().isPresent());
        assertFalse(lookup("#noteArea").tryQuery().isPresent());
        assertFalse(lookup("#detailCategoryButton").tryQuery().isPresent());
        assertFalse(lookup("#detailLabelsButton").tryQuery().isPresent());
        assertFalse(lookup("#detailSaveButton").tryQuery().isPresent());
    }

    @Test
    void openingDetailsResizesPanelToShowAllProperties() throws TimeoutException {
        showTransactionDetail(testCategoryTransaction);
        javafx.scene.control.ScrollPane detailScrollPane = lookup("#detailScrollPane").query();
        GridPane detailForm = lookup("#detailForm").query();

        try {
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
                double width = detailScrollPane.getViewportBounds().getWidth();
                return width > 0 && detailScrollPane.getViewportBounds().getHeight() + 1
                        >= detailForm.prefHeight(width);
            });
        } catch (TimeoutException timeout) {
            double width = detailScrollPane.getViewportBounds().getWidth();
            throw new AssertionError("Details viewport=" + detailScrollPane.getViewportBounds().getHeight()
                    + ", content=" + detailForm.prefHeight(width) + ", panel=" + detailPanelHeight(), timeout);
        }
        double width = detailScrollPane.getViewportBounds().getWidth();
        assertTrue(detailScrollPane.getViewportBounds().getHeight() + 1 >= detailForm.prefHeight(width));
    }

    private double detailPanelHeight() {
        return lookup("#detailPanel").query().getBoundsInParent().getHeight();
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
        interact(() -> lookup("#additionalInformationPane").<TitledPane>query().setExpanded(true));

        assertPropertyEmpty("#accountKey", "#accountValue");
        assertPropertyEmpty("#valueDateKey", "#valueDateValue");
        assertPropertyEmpty("#purposeKey", "#purposeValue");
        assertPropertyEmpty("#balanceKey", "#balanceValue");
        assertPropertyEmpty("#transactionTypeKey", "#transactionTypeValue");
        assertPropertyEmpty("#categoryKey", "#categoryValue");
        assertPropertyEmpty("#labelsKey", "#labelsValue");
        assertPropertyEmpty("#noteKey", "#noteValue");
        assertPropertyEmpty("#payeeKey", "#payeeValue");
        assertPropertyEmpty("#endToEndIdKey", "#endToEndIdValue");
        assertPropertyEmpty("#mandateIdKey", "#mandateIdValue");
        assertPropertyEmpty("#creditorIdKey", "#creditorIdValue");
        assertPropertyEmpty("#customerReferenceKey", "#customerReferenceValue");
        assertPropertyEmpty("#primanotaKey", "#primanotaValue");
        assertPropertyEmpty("#gvCodeKey", "#gvCodeValue");
        assertTrue(detailPropertyIsVisible("#bookingDateKey", "#bookingDateValue"));
        assertTrue(detailPropertyIsVisible("#originalPayeeKey", "#originalPayeeValue"));
        assertEquals(2, GridPane.getColumnIndex(lookup("#originalPayeeKey").query()));
        assertEquals(3, GridPane.getColumnIndex(lookup("#originalPayeeValue").query()));
        assertTrue(lookup("#labelsValue").<FlowPane>query().getChildren().isEmpty());
    }

    private String detailText(String selector) {
        return lookup(selector).<Labeled>query().getText();
    }

    private void assertPropertyEmpty(String keySelector, String valueSelector) {
        assertTrue(detailPropertyIsVisible(keySelector, valueSelector));
        Node value = lookup(valueSelector).query();
        if (value instanceof Labeled labeled) assertEquals("", labeled.getText());
        if (value instanceof FlowPane labels) assertTrue(labels.getChildren().isEmpty());
    }

    private boolean detailPropertyIsVisible(String keySelector, String valueSelector) {
        Node key = lookup(keySelector).query();
        Node value = lookup(valueSelector).query();
        return key.isVisible() && key.isManaged() && value.isVisible() && value.isManaged();
    }

    private void showTransactionDetail(Transaction transaction) {
        int row = view.table().indexOf(transaction);
        if (row < 0) throw new AssertionError("Expected transaction to be visible in the table");
        view.table().clearSelection().selectRow(row);
        interact(lookup("#detailToggleButton").<Button>query()::fire);
    }

    private void waitForPicker() throws TimeoutException {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#searchableDropdownPicker").tryQuery().isPresent());
    }

    private void waitForPickerToClose() throws TimeoutException {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerSearch").tryQuery().isEmpty());
    }

    private void scrollToRow(TableView<Transaction> table, int rowIndex) throws TimeoutException {
        interact(() -> table.scrollTo(rowIndex));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            try {
                return rowFor(table, rowIndex).getItem() != null;
            } catch (java.util.NoSuchElementException ignored) {
                return false;
            }
        });
    }

    private List<GridPane> rows(String selector) {
        return lookup(selector).queryAll().stream()
                .filter(GridPane.class::isInstance)
                .map(GridPane.class::cast)
                .toList();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<String> comboBoxAt(GridPane row, int index) {
        return (ComboBox<String>) row.getChildren().get(index);
    }

    private void choosePickerOption(Button control, String value) throws TimeoutException {
        interact(control::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerSearch").tryQuery().isPresent());
        TextField searchField = lookup("#pickerSearch").query();
        assertEquals("", searchField.getText());
        interact(() -> searchField.setText(value));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerList").<ListView<?>>query().getItems().size() == 1);
        fireEnterOnPicker();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> control.getText().contains(value));
    }

    private void createPickerOption(Button control, String value) throws TimeoutException {
        interact(control::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerSearch").tryQuery().isPresent());
        TextField searchField = lookup("#pickerSearch").query();
        assertEquals("", searchField.getText());
        interact(() -> searchField.setText(value));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> lookup("#pickerCreateButton").tryQuery()
                .map(Button.class::cast).filter(Button::isVisible).isPresent());
        interact(lookup("#pickerCreateButton").<Button>query()::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> value.equals(control.getText()));
    }

    private void reopenAndChoosePickerOption(Button control, String value) throws TimeoutException {
        interact(control::fire);
        waitForPicker();
        TextField searchField = lookup("#pickerSearch").query();
        ListView<?> options = lookup("#pickerList").query();
        interact(() -> searchField.setText(value));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> options.getItems().size() == 1);
        fireEnterOnPicker();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> control.getText().equals(value));
    }

    private void assertPickerButtonToggles(Button control) throws TimeoutException {
        interact(control::fire);
        waitForPicker();
        interact(control::fire);
        waitForPickerToClose();
    }

    private void openPickerFromContextMenu(TableView<Transaction> table, int rowIndex, int actionIndex)
            throws TimeoutException {
        interact(() -> table.getSelectionModel().clearAndSelect(rowIndex));
        Platform.runLater(() -> rowFor(table, rowIndex).getContextMenu().getItems().get(actionIndex).fire());
        waitForPicker();
    }

    private void fireEnterOnPicker() {
        interact(() -> {
            KeyEvent enter = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false);
            Event.fireEvent(lookup("#pickerSearch").<TextField>query(), enter);
        });
    }

    private int indexOfTransactionWithCategory(TableView<Transaction> table) {
        for (int index = 0; index < table.getItems().size(); index++) {
            if (table.getItems().get(index).getCategoryId() != null) return index;
        }
        throw new AssertionError("Expected transaction with category");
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

    private Node tableColumnHeader(TableView<?> table, String title) {
        return table.lookupAll(".column-header").stream()
                .filter(header -> header.lookup(".label") instanceof Labeled label
                        && title.equals(label.getText()))
                .findFirst()
                .orElseThrow();
    }

    private void assertSortDotsCentered(Node header, Node sortArrow) {
        Node sortDots = header.lookup(".sort-order-dots-container");
        assertNotNull(sortDots);
        Bounds arrowBounds = sortArrow.localToScene(sortArrow.getBoundsInLocal());
        Bounds dotsBounds = sortDots.localToScene(sortDots.getBoundsInLocal());
        double arrowCenterX = arrowBounds.getMinX() + arrowBounds.getWidth() / 2;
        double dotsCenterX = dotsBounds.getMinX() + dotsBounds.getWidth() / 2;
        assertEquals(arrowCenterX, dotsCenterX, 0.5,
                "sort-order dots should be centered over the sort arrow");
    }

    private Node cellForRow(TableView<Transaction> table, int rowIndex) {
        return table.lookupAll(".table-cell").stream()
                .filter(node -> node instanceof TableCell<?, ?>)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> !cell.isEmpty() && cell.getIndex() == rowIndex)
                .findFirst()
                .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private TableRow<Transaction> rowFor(TableView<Transaction> table, int rowIndex) {
        return table.lookupAll(".table-row-cell").stream()
                .filter(node -> node instanceof TableRow<?> row && row.getIndex() == rowIndex)
                .map(node -> (TableRow<Transaction>) node)
                .findFirst()
                .orElseThrow();
    }
}
