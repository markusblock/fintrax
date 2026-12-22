package org.fintrax.ui;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TreeItem;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.BankAccount;
import org.fintrax.model.Category;
import org.fintrax.model.EntityType;
import org.fintrax.model.Label;
import org.fintrax.model.Transaction;
import org.fintrax.service.LabelService;
import org.fintrax.service.SettingsService;
import org.fintrax.testkit.TestData;
import org.fintrax.testkit.TestDataStorage;
import org.fintrax.ui.control.LabelChipFactory;
import org.fintrax.uitest.pom.CategoryTreePOM;
import org.fintrax.uitest.pom.ClassificationsViewPOM;
import org.fintrax.uitest.pom.TransactionTablePOM;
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
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassificationsViewTest extends AbstractUITest {

    private ClassificationsViewPOM view;
    private TestData testData;
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> labelIds = new ArrayList<>();
    private final List<Long> transactionIds = new ArrayList<>();

    @AfterEach
    void cleanUpTestData() {
        transactionService().deleteTransactions(transactionIds);
        for (Long labelId : labelIds) {
            labelService().getLabel(labelId).ifPresent(label -> labelService().deleteLabel(labelId));
        }
        for (Long categoryId : categoryIds) {
            categoryService().getCategory(categoryId)
                    .ifPresent(category -> categoryService().deleteCategory(category.getId(), null, false));
        }
        persistenceService().root().getActivityLogs().removeIf(activityLog ->
                (activityLog.getEntityType() == EntityType.CATEGORY && categoryIds.contains(activityLog.getEntityId()))
                        || (activityLog.getEntityType() == EntityType.LABEL && labelIds.contains(activityLog.getEntityId())));
        persistenceService().save(persistenceService().root().getActivityLogs());
        transactionIds.clear();
        labelIds.clear();
        categoryIds.clear();
    }

    @Override
    public void start(Stage stage) throws Exception {
        view = showView(stage, "classifications", (root, reloader) ->
                new ClassificationsViewPOM(root, this, reloader));
        view.filters().setDatePreset("ALL_TIME");
    }

    @BeforeEach
    void setUpTestData(TestInfo testInfo) {
        testData = TestData.simple(testInfo.getTestClass().orElseThrow().getName(),
                testInfo.getTestMethod().orElseThrow().getName());
        new TestDataStorage(testData).store(persistenceService().root());
        categoryIds.addAll(List.of(testData.categoryA.getId(), testData.categoryB.getId(), testData.categoryC.getId()));
        labelIds.addAll(List.of(testData.labelA.getId(), testData.labelB.getId(), testData.labelC.getId()));
        transactionIds.addAll(List.of(testData.transactionA.getId(), testData.transactionB.getId(),
                testData.transactionC.getId()));
        view = view.refresh();
    }

    @Test
    void selectingCategoryShowsTransactionsFromItsSubtree() {
        Category category = testData.categoryA;
        Category childCategory = testData.categoryB;
        childCategory.setParentId(category.getId());
        reloadClassificationsView();

        ClassificationsViewPOM refreshed = view.refresh();
        refreshed.categoryTree().selectCategory(category.getName());

        assertEquals(2, refreshed.table().rowCount());
        assertTrue(refreshed.table().items().stream()
                .allMatch(transaction -> Set.of(category.getId(), childCategory.getId())
                        .contains(transaction.getCategoryId())));

        refreshed.categoryTree().selectCategoriesRoot();
        assertTrue(refreshed.table().items().isEmpty());
    }

    private Category createCategory(String name, Long parentId, String description) {
        Category category = categoryService().createCategory(name, parentId, description);
        categoryIds.add(category.getId());
        return category;
    }

    @Test
    void transactionFiltersStartCollapsedInClassificationsView() {
        assertTrue(view.filters().isCollapsed());
        assertTrue(view.filters().isSearchVisible());
        assertTrue(view.filters().isDatePresetVisible());
    }

    @Test
    void classificationTransactionFiltersCanBeExpandedAndCollapsedWithSummary() {
        view.filters().expand().setMinAmount(new BigDecimal("25.00")).collapse();

        assertTrue(view.filters().isCollapsed());
        assertTrue(view.filters().isCollapsedSummaryVisible());
        assertEquals(I18n.get("filter.summary.item", I18n.get("filter.minAmount"), "25.00"),
                view.filters().collapsedSummaryText());
    }

    @Test
    void classificationTransactionTableShowsDisplayPurpose() throws Exception {
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        transaction.setPurpose("EREF+classification-reference SVWZ+Invoice 77\nRepair parts");
        reloadClassificationsView();

        view.categoryTree().selectCategory(category.getName());

        assertEquals("Invoice 77 Repair parts",
                view.table().cellText(transaction, TransactionTablePOM.PURPOSE_COLUMN_ID));
    }

    @Test
    void classificationTreeNaturallySortsCategoriesLabelsAndSubcategories() throws Exception {
        String suffix = testData.prefix;
        Category category2 = testData.categoryA;
        Category category10 = testData.categoryB;
        Category child10 = testData.categoryC;
        category2.setName("Natural root 2 " + suffix);
        category10.setName("Natural root 10 " + suffix);
        child10.setName("Natural child 10 " + suffix);
        child10.setParentId(category2.getId());
        Category child2 = createCategory("Natural child 2 " + suffix, category2.getId(), null);
        Category nested10 = createCategory("Natural nested 10 " + suffix, child2.getId(), null);
        Category nested2 = createCategory("Natural nested 2 " + suffix, child2.getId(), null);
        Label label10 = testData.labelA;
        Label label2 = testData.labelB;
        label10.setName("Natural label 10 " + suffix);
        label2.setName("Natural label 2 " + suffix);

        reloadClassificationsView();
        CategoryTreePOM tree = view.categoryTree();
        TreeItem<String> categoriesRoot = tree.categoriesRoot();
        TreeItem<String> parentItem = tree.categoryItem(category2.getName());

        assertEquals(List.of(category2.getName(), category10.getName()), tree.childValues(categoriesRoot).stream()
                .filter(name -> name.startsWith("Natural root "))
                .toList());
        assertEquals(List.of(child2.getName(), child10.getName()), tree.childValues(parentItem));
        assertEquals(List.of(nested2.getName(), nested10.getName()),
                tree.childValues(tree.childItem(parentItem, child2.getName())));
        assertEquals(List.of(label2.getName(), label10.getName()), tree.childValues(tree.labelsRoot()).stream()
                .filter(name -> name.startsWith("Natural label "))
                .toList());
    }

    @Test
    void classificationSearchFindsCategoriesLabelsAndShowsMatchingSubcategoryParents() throws Exception {
        String suffix = testData.prefix;
        Category parent = testData.categoryA;
        Category matchingChild = testData.categoryB;
        Category unmatchedChild = testData.categoryC;
        parent.setName("Search parent " + suffix);
        matchingChild.setName("Target child " + suffix);
        matchingChild.setParentId(parent.getId());
        unmatchedChild.setName("Unmatched child " + suffix);
        unmatchedChild.setParentId(parent.getId());
        Label matchingLabel = testData.labelA;
        Label unmatchedLabel = testData.labelB;
        matchingLabel.setName("Target label " + suffix);
        unmatchedLabel.setName("Unmatched label " + suffix);

        reloadClassificationsView();
        CategoryTreePOM tree = view.categoryTree();
        tree.search().setText("TARGET");

        TreeItem<String> displayedCategoriesRoot = tree.categoriesRoot();
        TreeItem<String> displayedParent = tree.categoryItem(parent.getName());
        assertTrue(tree.isExpanded(displayedCategoriesRoot));
        assertTrue(tree.isExpanded(displayedParent));
        assertEquals(List.of(matchingChild.getName()), tree.childValues(displayedParent));
        assertEquals(List.of(matchingLabel.getName()), tree.childValues(tree.labelsRoot()).stream()
                .filter(name -> name.startsWith("Target label "))
                .toList());
        assertFalse(tree.childValues(tree.labelsRoot()).contains(unmatchedLabel.getName()));
        assertTrue(tree.search().hasClearButton());

        tree.search().clear();

        assertEquals("", tree.search().getText());
        assertEquals(parent.getName(), tree.categoryItem(parent.getName()).getValue());
        assertTrue(tree.childValues(tree.labelsRoot()).contains(unmatchedLabel.getName()));
        assertFalse(tree.search().hasClearButton());
    }

    @Test
    void categoryEditorMovesCategoryToSelectedParentAndOffersTopLevel() {
        Category oldParent = testData.categoryA;
        Category newParent = testData.categoryB;
        Category category = testData.categoryC;
        category.setParentId(oldParent.getId());
        Category child = createCategory("Child " + testData.prefix, category.getId(), null);
        try {
            reloadClassificationsView();
            CategoryTreePOM tree = view.categoryTree();
            TreeItem<String> categoryItem = tree.childItem(tree.categoryItem(oldParent.getName()), category.getName());
            tree.expand(tree.categoryItem(oldParent.getName()))
                    .selectItem(categoryItem)
                    .fireContextMenuAction(categoryItem, "editNodeMenuItem");

            var editor = view.categoryEditor();
            assertTrue(editor.parentChoices().contains(I18n.get("classifications.categoriesRoot")));
            editor.selectParent(newParent.getName()).save();

            assertEquals(category.getId(), categoryService().getCategory(child.getId()).orElseThrow().getParentId());
            CategoryTreePOM updatedTree = view.categoryTree();
            assertEquals(category.getName(), updatedTree
                    .childItem(updatedTree.categoryItem(newParent.getName()), category.getName()).getValue());
        } finally {
            categoryService().deleteCategory(oldParent.getId(), null, false);
            categoryService().deleteCategory(newParent.getId(), null, false);
        }
    }

    @Test
    void categoryEditorCanMoveCategoryToTopLevel() {
        Category parent = testData.categoryA;
        Category category = testData.categoryB;
        category.setParentId(parent.getId());
        try {
            reloadClassificationsView();
            CategoryTreePOM tree = view.categoryTree();
            TreeItem<String> categoryItem = tree.childItem(tree.categoryItem(parent.getName()), category.getName());
            tree.expand(tree.categoryItem(parent.getName()))
                    .selectItem(categoryItem)
                    .fireContextMenuAction(categoryItem, "editNodeMenuItem");

            view.categoryEditor()
                    .selectParent(I18n.get("classifications.categoriesRoot"))
                    .save();

            assertNull(categoryService().getCategory(category.getId()).orElseThrow().getParentId());
            assertNotNull(view.categoryTree().categoryItem(category.getName()));
        } finally {
            categoryService().deleteCategory(parent.getId(), null, false);
        }
    }

    @Test
    void classificationTableShowsAccountNameColumn() throws Exception {
        BankAccount account = testData.accountA;
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        view.categoryTree().selectCategory(category.getName());

        assertEquals(account.getAccountName() + " (DE89****3000)",
                view.table().cellText(transaction, TransactionTablePOM.ACCOUNT_COLUMN_ID));
    }

    @Test
    void doubleClickingClassificationTransactionOpensDetailsBelowTable() throws Exception {
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        view.categoryTree().selectCategory(category.getName());
        assertTrue(view.details().isHidden());

        view.table().doubleClickCell(transaction, TransactionTablePOM.PAYEE_COLUMN_ID);

        assertTrue(view.details().isVisible());
        assertEquals(transaction.getOriginalPayee(), view.details().originalPayee());
    }

    @Test
    void classificationSortOrderIsSharedAcrossCategoriesAndViewReloads() throws Exception {
        String sortSettingKey = "classification.transaction.columns.sort";
        SettingsService settingsService = applicationContext.getBean(SettingsService.class);
        String previousSortOrder = settingsService.getSettingValue(sortSettingKey);
        Category firstCategory = testData.categoryA;
        Category secondCategory = testData.categoryB;
        Transaction firstCategoryTransaction = testData.transactionC;
        Transaction olderTransaction = testData.transactionA;
        Transaction newerTransaction = testData.transactionB;
        olderTransaction.setCategoryId(secondCategory.getId());
        newerTransaction.setCategoryId(secondCategory.getId());
        firstCategoryTransaction.setCategoryId(firstCategory.getId());

        try {
            reloadClassificationsView();
            view.categoryTree().selectCategory(firstCategory.getName());
            view.table().sortByColumn(TransactionTablePOM.BOOKING_DATE_COLUMN_ID,
                    TableColumn.SortType.DESCENDING);
            assertEquals("date=DESCENDING", settingsService.getSettingValue(sortSettingKey));

            view.categoryTree().selectCategory(secondCategory.getName());
            assertEquals(List.of(I18n.get("col.bookingDate")), view.table().sortOrderHeadings());
            assertEquals("date=DESCENDING", settingsService.getSettingValue(sortSettingKey));
            assertEquals(List.of(newerTransaction.getId(), olderTransaction.getId()), view.table().transactionIds());

            reloadClassificationsView();
            assertEquals(List.of(I18n.get("col.bookingDate")), view.table().sortOrderHeadings());
            assertEquals(TableColumn.SortType.DESCENDING, view.table().firstSortType());
            assertEquals("date=DESCENDING", settingsService.getSettingValue(sortSettingKey));

            view.categoryTree().selectCategory(secondCategory.getName());
            assertEquals(List.of(newerTransaction.getId(), olderTransaction.getId()), view.table().transactionIds());
        } finally {
            settingsService.saveSettingValue(sortSettingKey, previousSortOrder == null ? "" : previousSortOrder);
        }
    }

    @Test
    void classificationTransactionDateColumnsUseCurrentLocaleShortDateFormat() throws Exception {
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        LocalDate bookingDate = transaction.getBookingDate();
        LocalDate valueDate = transaction.getValueDate();
        view.categoryTree().selectCategory(category.getName());
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale());

        assertEquals(dateFormatter.format(bookingDate),
                view.table().cellText(transaction, TransactionTablePOM.BOOKING_DATE_COLUMN_ID));
        assertEquals(dateFormatter.format(valueDate),
                view.table().cellText(transaction, TransactionTablePOM.VALUE_DATE_COLUMN_ID));
    }

    @Test
    void transactionFiltersNarrowCategorySubtreeWithoutEscapingIt() throws Exception {
        Category category = testData.categoryA;
        Category childCategory = testData.categoryB;
        Category otherCategory = testData.categoryC;
        childCategory.setParentId(category.getId());
        Transaction parentMatch = testData.transactionA;
        Transaction childMatch = testData.transactionB;
        Transaction otherMatch = testData.transactionC;

        reloadClassificationsView();
        view.filters().expand();
        view.categoryTree().selectCategory(category.getName());
        view.filters().search().setText(testData.prefix);

        assertEquals(List.of(parentMatch.getId(), childMatch.getId()),
                view.table().transactionIds());

        view.filters().selectCategory(childCategory.getName());

        assertEquals(List.of(childMatch.getId()), view.table().transactionIds());

        view.categoryTree().selectCategory(otherCategory.getName());

        assertTrue(view.table().items().isEmpty());

        view.filters().clearAll();

        assertEquals(List.of(otherMatch.getId()), view.table().transactionIds());
    }

    @Test
    void transactionCategoryFilterOptionsAreSortedAlphabetically() throws Exception {
        Category zulu = testData.categoryA;
        Category alpha = testData.categoryB;
        zulu.setName("Zulu sort " + testData.prefix);
        alpha.setName("Alpha sort " + testData.prefix);

        reloadClassificationsView();
        List<String> optionTexts = view.filters().openCategoryPicker().picker().optionTexts();
        assertEquals(I18n.get("filter.noCategory"), optionTexts.getFirst());
        assertTrue(optionTexts.indexOf(I18n.get("filter.allCategories")) > 0);
        assertTrue(optionTexts.indexOf(alpha.getName()) < optionTexts.indexOf(zulu.getName()));
    }

    @Test
    void categoryFilterSearchShowsFullHierarchyAndSupportsArrowKeys() throws Exception {
        Category parent = testData.categoryA;
        Category child = testData.categoryB;
        parent.setName("Keyboard parent " + testData.prefix);
        child.setName("Keyboard child " + testData.prefix);
        child.setParentId(parent.getId());
        reloadClassificationsView();
        var picker = view.filters().expand().openCategoryPicker().picker();
        picker.setSearchText("Keyboard").waitForOptionCount(2);
        List<String> results = picker.optionTexts();
        assertTrue(results.contains(parent.getName()));
        assertTrue(results.contains(parent.getName() + " → " + child.getName()));

        picker.pressKeyOnSearch(KeyCode.DOWN);
        assertEquals(1, picker.selectedOptionIndex());
        picker.pressKeyOnList(KeyCode.UP);
        assertEquals(0, picker.selectedOptionIndex());
        picker.pressKeyOnList(KeyCode.DOWN).pressKeyOnList(KeyCode.ENTER);
        assertEquals(parent.getName() + " → " + child.getName(), view.filters().categoryFilterText());
    }

    @Test
    void transactionHeadlineShowsCountAndSumOfFilteredAmounts() throws Exception {
        Category category = testData.categoryA;
        testData.transactionB.setCategoryId(category.getId());
        testData.transactionC.setCategoryId(testData.categoryB.getId());

        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());

        assertEquals(I18n.get("transactionWorkspace.count.many", 2), view.table().countText());
        BigDecimal total = testData.transactionA.getAmount().add(testData.transactionB.getAmount());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", total),
                view.table().totalText());

        view.filters().search().setText(testData.transactionB.getOriginalPayee());

        assertEquals(I18n.get("transactionWorkspace.count.one", 1), view.table().countText());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", testData.transactionB.getAmount()),
                view.table().totalText());
    }

    @Test
    void classificationAmountColumnShowsBareRightAlignedNumber() throws Exception {
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        view.categoryTree().selectCategory(category.getName());

        assertEquals(String.format("%,.2f", transaction.getAmount()),
                view.table().cellText(transaction, TransactionTablePOM.AMOUNT_COLUMN_ID));
        assertEquals(Pos.CENTER_RIGHT,
                view.table().cellAlignment(transaction, TransactionTablePOM.AMOUNT_COLUMN_ID));
    }

    @Test
    void transactionFiltersNarrowSelectedLabelTransactions() throws Exception {
        Label label = testData.labelA;
        Transaction matching = testData.transactionA;

        reloadClassificationsView();
        view.categoryTree().selectLabel(label.getName());
        view.filters().search().setText(matching.getOriginalPayee());

        assertEquals(List.of(matching.getId()), view.table().transactionIds());
    }

    @Test
    void invalidDateKeepsCurrentResultsButClearsWhenTreeScopeChanges() throws Exception {
        Category selectedCategory = testData.categoryA;
        Category emptyCategory = createCategory("Empty " + testData.prefix, null, null);
        Transaction selectedTransaction = testData.transactionA;
        reloadClassificationsView();
        view.categoryTree().selectCategory(selectedCategory.getName());
        view.filters().setFromDateText("not a date");

        assertEquals(List.of(selectedTransaction.getId()), view.table().transactionIds());
        assertTrue(view.filters().isFromDateInvalid());

        view.categoryTree().selectCategory(emptyCategory.getName());

        assertTrue(view.table().items().isEmpty());
    }

    @Test
    void categoryTransactionsSupportSameMultiSelectContextActionsAsTransactionsView() throws Exception {
        Category category = testData.categoryA;
        testData.transactionB.setCategoryId(category.getId());
        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());
        var table = view.table();

        assertEquals(SelectionMode.MULTIPLE, table.selectionMode());
        assertEquals(2, table.rowCount());
        assertEquals(List.of(
                        I18n.get("contextMenu.setCategory"),
                        I18n.get("contextMenu.setLabels")),
                table.rowContextMenuItems(0));

        table.selectRows(0, 1);
        List<Long> selectedIds = table.selectedTransactionIds();
        table.rightClickRow(0).fireRowContextMenuAction(0, I18n.get("contextMenu.setLabels"));
        table.picker().waitUntilOpen().save();

        assertEquals(selectedIds, table.selectedTransactionIds());
    }

    @Test
    void classificationTransactionColumnsCanBeShownAndHidden() {
        var table = view.table();
        double originalWindowWidth = view.windowWidth();
        view.setWindowWidth(Math.max(originalWindowWidth, 1600));
        List<String> expectedColumnIds = List.of(TransactionTablePOM.BOOKING_DATE_COLUMN_ID,
                TransactionTablePOM.VALUE_DATE_COLUMN_ID, TransactionTablePOM.PAYEE_COLUMN_ID,
                TransactionTablePOM.ACCOUNT_COLUMN_ID, TransactionTablePOM.PURPOSE_COLUMN_ID,
                TransactionTablePOM.AMOUNT_COLUMN_ID, TransactionTablePOM.CATEGORY_COLUMN_ID,
                TransactionTablePOM.LABELS_COLUMN_ID);
        List<String> expectedColumns = expectedColumnIds.stream()
                .map(columnId -> I18n.get("col." + columnId)).toList();
        List<String> initialColumnOrder = table.dataColumnIds();
        try {
            table.waitUntilVisibleColumnsFit();
            assertTrue(table.isColumnMenuOnLastColumn());
            assertTrue(table.totalVisibleColumnWidth() <= table.tableWidth() + 1,
                    "all transaction columns should fit in the widened test window");
            assertEquals(expectedColumns, table.columnMenuItems().subList(0, expectedColumns.size()));
            assertTrue(expectedColumnIds.stream().allMatch(table::isColumnMenuItemSelected));
            assertEquals(I18n.get("button.columns.reset"), table.columnMenuItems().getLast());

            table.setColumnMenuItemSelected(TransactionTablePOM.PURPOSE_COLUMN_ID, false);

            assertFalse(table.isColumnVisible(TransactionTablePOM.PURPOSE_COLUMN_ID));
            assertFalse(table.isColumnMenuItemSelected(TransactionTablePOM.PURPOSE_COLUMN_ID));
            assertTrue(applicationContext.getBean(SettingsService.class)
                    .getSettingValue("classification.transaction.columns").contains("purpose=false"));

            table.moveColumn(TransactionTablePOM.BOOKING_DATE_COLUMN_ID, 1);
            assertEquals("valueDate,date,payee,account,purpose,amount,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("classification.transaction.columns.order"));

            view = view.refresh();
            table = view.table();
            assertEquals(List.of(I18n.get("col.valueDate"), I18n.get("col.bookingDate"),
                            I18n.get("col.payee"), I18n.get("col.account"), I18n.get("col.purpose"),
                            I18n.get("col.amount"), I18n.get("col.category"), I18n.get("col.labels")),
                    table.dataColumnHeadings());
            assertFalse(table.isColumnVisible(TransactionTablePOM.PURPOSE_COLUMN_ID));

            table.fireColumnMenuAction(I18n.get("button.columns.reset"));
            assertTrue(expectedColumnIds.stream().allMatch(table::isColumnVisible));
            assertEquals("date=true,valueDate=true,payee=true,account=true,purpose=true,amount=true,category=true,labels=true",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("classification.transaction.columns"));
            assertEquals("date,valueDate,payee,account,purpose,amount,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("classification.transaction.columns.order"));
        } finally {
            for (String columnId : expectedColumnIds) table.setColumnMenuItemSelected(columnId, true);
            for (int index = 0; index < initialColumnOrder.size(); index++) {
                table.moveColumn(initialColumnOrder.get(index), index);
            }
            view.setWindowWidth(originalWindowWidth);
        }
    }

    @Test
    void clickingTransactionCategoryPickerPreselectsCurrentCategory() throws Exception {
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        view.categoryTree().selectCategory(category.getName());
        var table = view.table();
        String categoryColumn = TransactionTablePOM.CATEGORY_COLUMN_ID;
        assertEquals(category.getName(), table.categoryCellValue(transaction, categoryColumn));
        assertEquals("▾", table.assignmentCellArrowText(transaction, categoryColumn));
        table.openAssignmentCellPicker(transaction, categoryColumn);
        assertEquals(category.getName(), table.picker().selectedOptionText());
        table.closeAssignmentCellPicker(transaction, categoryColumn);
    }

    @Test
    void clickingTransactionLabelsPickerShowsCurrentLabelsSelected() throws Exception {
        Label label = testData.labelA;
        Category category = testData.categoryA;
        Transaction transaction = testData.transactionA;
        view.categoryTree().selectCategory(category.getName());
        var table = view.table();
        String labelsColumn = TransactionTablePOM.LABELS_COLUMN_ID;
        assertEquals("▾", table.assignmentCellArrowText(transaction, labelsColumn));
        table.openAssignmentCellPicker(transaction, labelsColumn);
        assertTrue(table.picker().isOptionChecked(label.getName()));
        table.closeAssignmentCellPicker(transaction, labelsColumn);
    }

    @Test
    void selectingLabelShowsOnlyItsTransactionsAndBothRootsShowNone() throws Exception {
        Label label = testData.labelA;
        Transaction matching = testData.transactionA;

        var tree = view.categoryTree();
        var table = view.table();
        assertEquals(List.of(I18n.get("classifications.categoriesRoot"), I18n.get("classifications.labelsRoot")),
                tree.childValues(tree.rootItem()));

        tree.selectCategoriesRoot();
        assertTrue(table.items().isEmpty());
        tree.selectLabelsRoot();
        assertTrue(table.items().isEmpty());
        tree.selectLabel(label.getName());

        assertEquals(List.of(matching.getId()), table.transactionIds());
        assertEquals(List.of(label.getName()),
                table.labelCellChipNames(matching, TransactionTablePOM.LABELS_COLUMN_ID));
        assertEquals(javafx.scene.paint.Color.web("#1976d2"),
                table.labelCellChips(matching, TransactionTablePOM.LABELS_COLUMN_ID).getFirst().getColor());
    }

    @Test
    void doubleClickingLabelOpensEditorAndSavesItsFields() {
        Label label = testData.labelA;
        view.categoryTree().doubleClickLabel(label.getName());
        view.labelEditor()
                .setName("Renamed label")
                .setComment("Updated comment")
                .setColor(javafx.scene.paint.Color.RED)
                .save();

        Label saved = labelService().getLabel(label.getId()).orElseThrow();
        assertEquals("Renamed label", saved.getName());
        assertEquals("Updated comment", saved.getComment());
        assertEquals("#FF0000", saved.getColor());
    }

    @Test
    void addLabelContextMenuAddsLabelUnderAllLabels() throws Exception {
        Category category = testData.categoryA;
        CategoryTreePOM categories = view.categoryTree();
        TreeItem<String> categoryItem = categories.categoryItem(category.getName());
        categories.rightClickItem(categoryItem);
        assertFalse(categories.isContextMenuItemDisabled(categoryItem, "addLabelMenuItem"));
        categories.fireContextMenuAction(categoryItem, "addLabelMenuItem");
        String labelName = "Added from tree " + System.nanoTime();
        view.labelEditor().setName(labelName).save();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> labelService().getAllLabels().stream().anyMatch(label -> labelName.equals(label.getName())));
        labelIds.add(labelService().getAllLabels().stream()
                .filter(label -> labelName.equals(label.getName()))
                .findFirst()
                .orElseThrow()
                .getId());

        assertTrue(view.categoryTree().childValues(view.categoryTree().labelsRoot()).contains(labelName));
    }

    @Test
    void labelChipStripShowsEllipsisWhenColumnIsTooNarrow() {
        // Standalone component layout test; no rendered application view is in scope.
        List<Label> labels = List.of(testData.labelA, testData.labelB, testData.labelC);
        HBox chips = LabelChipFactory.createAll(labels);

        view.onFxThread(() -> {
            new Scene(chips, 100, 30);
            chips.applyCss();
            chips.resize(100, 30);
            chips.requestLayout();
            chips.layout();
        });

        long visibleLabelCount = chips.getChildren().stream()
                .filter(javafx.scene.control.Label.class::isInstance)
                .map(javafx.scene.control.Label.class::cast)
                .filter(javafx.scene.control.Label::isVisible)
                .filter(chip -> !"...".equals(chip.getText()))
                .count();
        double chipFontSize = chips.getChildren().stream()
                .filter(javafx.scene.control.Label.class::isInstance)
                .map(javafx.scene.control.Label.class::cast)
                .filter(chip -> !"...".equals(chip.getText()))
                .findFirst()
                .orElseThrow()
                .getFont()
                .getSize();
        assertTrue(visibleLabelCount < labels.size(),
                "visible labels=" + visibleLabelCount + ", strip width=" + chips.getWidth()
                        + ", child widths=" + chips.getChildren().stream()
                        .map(node -> node.prefWidth(-1)).toList());
        assertTrue(chips.getChildren().stream()
                .filter(javafx.scene.control.Label.class::isInstance)
                .map(javafx.scene.control.Label.class::cast)
                .anyMatch(chip -> "...".equals(chip.getText()) && chip.isVisible()
                        && chip.getFont().getSize() > chipFontSize));
    }

    private void reloadClassificationsView() {
        view = view.refresh();
    }

    private LabelService labelService() {
        return applicationContext.getBean(LabelService.class);
    }
}
