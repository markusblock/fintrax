package org.fintrax.ui;

import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.BankAccount;
import org.fintrax.model.Category;
import org.fintrax.model.EntityType;
import org.fintrax.model.Label;
import org.fintrax.model.Transaction;
import org.fintrax.service.AccountService;
import org.fintrax.service.LabelService;
import org.fintrax.service.SettingsService;
import org.fintrax.ui.control.LabelChipFactory;
import org.fintrax.uitest.pom.CategoryTreePOM;
import org.fintrax.uitest.pom.ClassificationsViewPOM;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassificationsViewTest extends AbstractUITest {

    private ClassificationsViewPOM view;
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
        loadView(stage, "classifications");
        view = new ClassificationsViewPOM(initialRoot(), viewReloader());
        stage.setScene(createTestScene(initialRoot()));
        stage.show();
        useAllTimeDatePreset(initialRoot());
    }

    @Test
    void selectingCategoryShowsTransactionsFromItsSubtree() {
        Category category = createCategory("Transactions " + System.nanoTime(), null);
        Category childCategory = createCategory("Child " + System.nanoTime(), category.getId());
        Category otherCategory = createCategory("Other " + System.nanoTime(), null);

        createTransaction(category.getId(), "Parent transaction", "20", LocalDate.of(2025, 2, 1));
        createTransaction(childCategory.getId(), "Child transaction", "7", LocalDate.of(2025, 2, 2));
        createTransaction(otherCategory.getId(), "Unrelated", "100", LocalDate.of(2025, 3, 1));

        ClassificationsViewPOM refreshed = view.refresh();
        refreshed.categoryTree().selectCategory(category.getName());

        assertEquals(2, refreshed.table().rowCount());
        assertTrue(refreshed.table().items().stream()
                .allMatch(transaction -> Set.of(category.getId(), childCategory.getId())
                        .contains(transaction.getCategoryId())));

        refreshed.categoryTree().selectCategoriesRoot();
        assertTrue(refreshed.table().items().isEmpty());
    }

    private Category createCategory(String name, Long parentId) {
        return createCategory(name, parentId, null);
    }

    private Category createCategory(String name, Long parentId, String description) {
        Category category = categoryService().createCategory(name, parentId, description);
        categoryIds.add(category.getId());
        return category;
    }

    private Label createLabel(String name, String color, String comment) {
        Label label = labelService().createLabel(name, color, comment);
        labelIds.add(label.getId());
        return label;
    }

    private Transaction createTransaction(Long categoryId, String payee, String amount, LocalDate bookingDate) {
        Transaction transaction = transactionService().
                createTransaction(Transaction.builder()
                        .categoryId(categoryId)
                        .originalPayee(payee)
                        .amount(new BigDecimal(amount))
                        .bookingDate(bookingDate)
                        .build());
        transactionIds.add(transaction.getId());
        return transaction;
    }

    private Transaction createTransaction(Long categoryId, String payee, String amount,
                                          LocalDate bookingDate, LocalDate valueDate) {
        Transaction transaction = transactionService().createTransaction(Transaction.builder()
                .categoryId(categoryId)
                .originalPayee(payee)
                .amount(new BigDecimal(amount))
                .bookingDate(bookingDate)
                .valueDate(valueDate)
                .build());
        transactionIds.add(transaction.getId());
        return transaction;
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
        Category category = createCategory("Display purpose " + System.nanoTime(), null, null);
        Transaction transaction = transactionService()
                .createTransaction(Transaction.builder().categoryId(category.getId())
                        .originalPayee("Display purpose payee")
                        .purpose("EREF+classification-reference SVWZ+Invoice 77\nRepair parts")
                        .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).build());
        transactionIds.add(transaction.getId());
        reloadClassificationsView();

        view.categoryTree().selectCategory(category.getName());

        assertEquals("Invoice 77 Repair parts",
                view.table().cellText(transaction, I18n.get("col.purpose")));
    }

    @Test
    void classificationTreeNaturallySortsCategoriesLabelsAndSubcategories() throws Exception {
        String suffix = Long.toString(System.nanoTime());
        Category category2 = createCategory("Natural root 2 " + suffix, null, null);
        Category category10 = createCategory("Natural root 10 " + suffix, null, null);
        Category child10 = createCategory("Natural child 10 " + suffix, category2.getId(), null);
        Category child2 = createCategory("Natural child 2 " + suffix, category2.getId(), null);
        Category nested10 = createCategory("Natural nested 10 " + suffix, child2.getId(), null);
        Category nested2 = createCategory("Natural nested 2 " + suffix, child2.getId(), null);
        Label label10 = createLabel("Natural label 10 " + suffix, "#1976d2", null);
        Label label2 = createLabel("Natural label 2 " + suffix, "#cc4400", null);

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
        String suffix = Long.toString(System.nanoTime());
        Category parent = createCategory("Search parent " + suffix, null, null);
        Category matchingChild = createCategory("Target child " + suffix, parent.getId(), null);
        createCategory("Unmatched child " + suffix, parent.getId(), null);
        Label matchingLabel = createLabel("Target label " + suffix, "#1976d2", null);
        Label unmatchedLabel = createLabel("Unmatched label " + suffix, "#cc4400", null);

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
    void categoryEditorMovesCategoryToSelectedParentAndOffersTopLevel() throws Exception {
        Category oldParent = createCategory("Old parent " + System.nanoTime(), null, null);
        Category newParent = createCategory("New parent " + System.nanoTime(), null, null);
        Category category = createCategory("Movable " + System.nanoTime(), oldParent.getId(), null);
        Category child = createCategory("Child " + System.nanoTime(), category.getId(), null);
        try {
            reloadClassificationsView();
            TreeView<String> tree = lookup("#classificationTree").query();
            TreeItem<String> oldParentItem = categoryTreeItem(tree, oldParent.getName());
            TreeItem<String> categoryItem = treeItem(oldParentItem, category.getName());
            interact(() -> oldParentItem.setExpanded(true));
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> hasTreeCell(tree, categoryItem));
            TreeCell<?> categoryCell = treeCellFor(tree, categoryItem);

            openCategoryEditor(tree, categoryItem, categoryCell);
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                    () -> lookup("#parentCategoryCombo").tryQuery().isPresent());
            ComboBox<?> parentSelector = lookup("#parentCategoryCombo").query();
            assertTrue(hasParentChoice(parentSelector, I18n.get("classifications.categoriesRoot")));
            selectParent(parentSelector, newParent.getName());
            interact(() -> lookup("#saveButton").<Button>query().fire());
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                    () -> newParent.getId().equals(categoryService().getCategory(category.getId())
                            .orElseThrow().getParentId()));

            assertEquals(category.getId(), categoryService().getCategory(child.getId()).orElseThrow().getParentId());
            TreeView<String> updatedTree = lookup("#classificationTree").query();
            TreeItem<String> newParentItem = categoryTreeItem(updatedTree, newParent.getName());
            assertEquals(category.getName(), treeItem(newParentItem, category.getName()).getValue());
        } finally {
            categoryService().deleteCategory(oldParent.getId(), null, false);
            categoryService().deleteCategory(newParent.getId(), null, false);
        }
    }

    @Test
    void categoryEditorCanMoveCategoryToTopLevel() throws Exception {
        Category parent = createCategory("Parent " + System.nanoTime(), null, null);
        Category category = createCategory("Movable " + System.nanoTime(), parent.getId(), null);
        try {
            reloadClassificationsView();
            TreeView<String> tree = lookup("#classificationTree").query();
            TreeItem<String> parentItem = categoryTreeItem(tree, parent.getName());
            interact(() -> parentItem.setExpanded(true));
            TreeItem<String> categoryItem = treeItem(parentItem, category.getName());
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> hasTreeCell(tree, categoryItem));
            TreeCell<?> categoryCell = treeCellFor(tree, categoryItem);

            openCategoryEditor(tree, categoryItem, categoryCell);
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                    () -> lookup("#parentCategoryCombo").tryQuery().isPresent());
            selectParent(lookup("#parentCategoryCombo").query(), I18n.get("classifications.categoriesRoot"));
            interact(() -> lookup("#saveButton").<Button>query().fire());
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                    () -> categoryService().getCategory(category.getId()).orElseThrow().getParentId() == null);

            assertNotNull(categoryTreeItem(lookup("#classificationTree").query(), category.getName()));
        } finally {
            categoryService().deleteCategory(parent.getId(), null, false);
        }
    }

    @Test
    void classificationTableShowsAccountNameColumn() throws Exception {
        BankAccount account = applicationContext.getBean(AccountService.class)
                .createAccount("DE89370400440532013000", null, "Detail test bank", "Test holder", null, null);
        Category category = createCategory("Account column " + System.nanoTime(), null, null);
        Transaction transaction = transactionService().createTransaction(
                Transaction.builder()
                        .categoryId(category.getId())
                        .accountId(account.getId())
                        .originalPayee("Account column transaction")
                        .amount(new BigDecimal("10"))
                        .bookingDate(LocalDate.of(2025, 2, 1))
                        .build());
        transactionIds.add(transaction.getId());

        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());

        assertEquals("Detail test bank (DE89****3000)",
                view.table().cellText(transaction, I18n.get("col.account")));
    }

    @Test
    void doubleClickingClassificationTransactionOpensDetailsBelowTable() throws Exception {
        Category category = createCategory("Transaction details " + System.nanoTime(), null, null);
        Transaction transaction = createTransaction(category.getId(), "Details payee", "12",
                LocalDate.of(2025, 2, 1));

        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());
        assertTrue(view.details().isHidden());

        view.table().doubleClickCell(transaction, I18n.get("col.payee"));

        assertTrue(view.details().isVisible());
        assertEquals(transaction.getOriginalPayee(), view.details().originalPayee());
    }

    @Test
    void classificationSortOrderIsSharedAcrossCategoriesAndViewReloads() throws Exception {
        String sortSettingKey = "classification.transaction.columns.sort";
        SettingsService settingsService = applicationContext.getBean(SettingsService.class);
        String previousSortOrder = settingsService.getSettingValue(sortSettingKey);
        Category firstCategory = createCategory(
                "First sort category " + System.nanoTime(), null, null);
        Category secondCategory = createCategory(
                "Second sort category " + System.nanoTime(), null, null);
        Transaction olderTransaction = createTransaction(secondCategory.getId(), "Older transaction", "10",
                LocalDate.of(2025, 2, 1));
        Transaction newerTransaction = createTransaction(secondCategory.getId(), "Newer transaction", "20",
                LocalDate.of(2025, 2, 2));
        createTransaction(firstCategory.getId(), "First category transaction", "30",
                LocalDate.of(2025, 2, 3));

        try {
            reloadClassificationsView();
            view.categoryTree().selectCategory(firstCategory.getName());
            view.table().sortByColumn(I18n.get("col.bookingDate"), TableColumn.SortType.DESCENDING);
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
        Category category = createCategory("Localized date " + System.nanoTime(), null, null);
        LocalDate bookingDate = LocalDate.of(2025, 2, 1);
        LocalDate valueDate = bookingDate.plusDays(3);
        Transaction transaction = createTransaction(category.getId(), "Localized date transaction", "20",
                bookingDate, valueDate);

        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(I18n.getCurrentLocale());

        assertEquals(dateFormatter.format(bookingDate),
                view.table().cellText(transaction, I18n.get("col.bookingDate")));
        assertEquals(dateFormatter.format(valueDate),
                view.table().cellText(transaction, I18n.get("col.valueDate")));
    }

    @Test
    void transactionFiltersNarrowCategorySubtreeWithoutEscapingIt() throws Exception {
        Category category = createCategory("Filter parent " + System.nanoTime(), null, null);
        Category childCategory = createCategory(
                "Filter child " + System.nanoTime(), category.getId(), null);
        Category otherCategory = createCategory("Filter other " + System.nanoTime(), null, null);
        Transaction parentMatch = createTransaction(category.getId(), "Family vacation", "20",
                LocalDate.of(2025, 2, 1));
        Transaction childMatch = createTransaction(childCategory.getId(), "Family ticket", "7",
                LocalDate.of(2025, 2, 2));
        createTransaction(childCategory.getId(), "Child groceries", "30", LocalDate.of(2025, 2, 3));
        Transaction otherMatch = createTransaction(otherCategory.getId(), "Family elsewhere", "40",
                LocalDate.of(2025, 2, 4));

        reloadClassificationsView();
        view.filters().expand();
        view.categoryTree().selectCategory(category.getName());
        view.filters().search().setText("family");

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
        String suffix = Long.toString(System.nanoTime());
        Category zulu = createCategory("Zulu sort " + suffix, null, null);
        Category alpha = createCategory("Alpha sort " + suffix, null, null);

        reloadClassificationsView();
        List<String> optionTexts = view.filters().openCategoryPicker().picker().optionTexts();
        assertEquals(I18n.get("filter.noCategory"), optionTexts.getFirst());
        assertTrue(optionTexts.indexOf(I18n.get("filter.allCategories")) > 0);
        assertTrue(optionTexts.indexOf(alpha.getName()) < optionTexts.indexOf(zulu.getName()));
    }

    @Test
    void categoryFilterSearchShowsFullHierarchyAndSupportsArrowKeys() throws Exception {
        String suffix = Long.toString(System.nanoTime());
        Category parent = createCategory("Keyboard parent " + suffix, null, null);
        Category child = createCategory("Keyboard child " + suffix, parent.getId(), null);
        reloadClassificationsView();
        var picker = view.filters().expand().openCategoryPicker().picker();
        picker.setSearchText(suffix).waitForOptionCount(2);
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
        Category category = createCategory("Amount total " + System.nanoTime(), null, null);
        Category otherCategory = createCategory("Other total " + System.nanoTime(), null, null);
        createTransaction(category.getId(), "Income", "25", LocalDate.of(2025, 2, 1));
        createTransaction(category.getId(), "Expense", "-8", LocalDate.of(2025, 2, 2));
        createTransaction(otherCategory.getId(), "Unrelated", "100", LocalDate.of(2025, 2, 3));

        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());

        assertEquals(I18n.get("transactionWorkspace.count.many", 2), view.table().countText());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", new BigDecimal("17")),
                view.table().totalText());

        view.filters().search().setText("Expense");

        assertEquals(I18n.get("transactionWorkspace.count.one", 1), view.table().countText());
        assertEquals(String.format(I18n.getCurrentLocale(), "%,.2f EUR", new BigDecimal("-8")),
                view.table().totalText());
    }

    @Test
    void classificationAmountColumnShowsBareRightAlignedNumber() throws Exception {
        Category category = createCategory("Amount column " + System.nanoTime(), null, null);
        Transaction transaction = createTransaction(category.getId(), "Amount column transaction", "17",
                LocalDate.of(2025, 2, 1));

        reloadClassificationsView();
        view.categoryTree().selectCategory(category.getName());

        assertEquals(String.format("%,.2f", transaction.getAmount()),
                view.table().cellText(transaction, I18n.get("col.amount")));
        assertEquals(Pos.CENTER_RIGHT, view.table().cellAlignment(transaction, I18n.get("col.amount")));
    }

    @Test
    void transactionFiltersNarrowSelectedLabelTransactions() throws Exception {
        Label label = createLabel("Filtered label " + System.nanoTime(), "#1976d2", null);
        Label otherLabel = createLabel("Other filtered label " + System.nanoTime(), "#cc4400", null);
        Category category = createCategory("Label filter " + System.nanoTime(), null, null);
        Transaction matching = createTransaction(category.getId(), "Travel receipt", "20",
                LocalDate.of(2025, 2, 1));
        Transaction sameSearchOtherLabel = createTransaction(category.getId(), "Travel reimbursement", "30",
                LocalDate.of(2025, 2, 2));
        transactionService().updateLabels(matching.getId(), Set.of(label.getId()));
        transactionService().updateLabels(
                sameSearchOtherLabel.getId(), Set.of(otherLabel.getId()));

        reloadClassificationsView();
        view.categoryTree().selectLabel(label.getName());
        view.filters().search().setText("travel");

        assertEquals(List.of(matching.getId()), view.table().transactionIds());
    }

    @Test
    void invalidDateKeepsCurrentResultsButClearsWhenTreeScopeChanges() throws Exception {
        Category selectedCategory = createCategory("Invalid date selected " + System.nanoTime(),
                null, null);
        Category otherCategory = createCategory("Invalid date other " + System.nanoTime(), null,
                null);
        Transaction selectedTransaction = createTransaction(selectedCategory.getId(), "Selected scope", "20",
                LocalDate.of(2025, 2, 1));
        createTransaction(otherCategory.getId(), "Other scope", "30", LocalDate.of(2025, 2, 2));

        reloadClassificationsView();
        view.categoryTree().selectCategory(selectedCategory.getName());
        view.filters().setFromDateText("not a date");

        assertEquals(List.of(selectedTransaction.getId()), view.table().transactionIds());
        assertTrue(view.filters().isFromDateInvalid());

        view.categoryTree().selectCategory(otherCategory.getName());

        assertTrue(view.table().items().isEmpty());
    }

    @Test
    void categoryTransactionsSupportSameMultiSelectContextActionsAsTransactionsView() throws Exception {
        Category category = createCategory("Bulk " + System.nanoTime(), null, null);
        createTransaction(category.getId(), "First bulk transaction", "20", LocalDate.of(2025, 2, 1));
        createTransaction(category.getId(), "Second bulk transaction", "30", LocalDate.of(2025, 2, 2));
        createLabel("Bulk label " + System.nanoTime(), null, null);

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
    void classificationTransactionColumnsCanBeShownAndHidden() throws Exception {
        MenuButton columnMenu = lookup("#columnMenuButton").query();
        TableView<Transaction> table = lookup("#classificationTransactionsTable").query();
        Stage stage = (Stage) table.getScene().getWindow();
        double originalWindowWidth = stage.getWidth();
        interact(() -> stage.setWidth(Math.max(originalWindowWidth, 1280)));
        WaitForAsyncUtils.waitForFxEvents();

        assertSame(columnMenu, table.getColumns().getLast().getGraphic());
        double totalVisibleColumnWidth = table.getColumns().stream()
                .filter(TableColumn::isVisible)
                .mapToDouble(TableColumn::getWidth)
                .sum();
        assertTrue(totalVisibleColumnWidth <= table.getWidth() + 1,
                "all transaction columns should fit in the widened test window");
        List<CheckMenuItem> columnItems = columnMenu.getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast)
                .toList();
        assertEquals(List.of("col.bookingDate", "col.valueDate", "col.payee", "col.account", "col.purpose",
                        "col.amount", "col.category", "col.labels").stream().map(I18n::get).toList(),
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
                    .getSettingValue("classification.transaction.columns").contains("purpose=false"));

            interact(() -> {
                var dateColumn = table.getColumns().remove(0);
                table.getColumns().add(1, dateColumn);
            });
            assertEquals("valueDate,date,payee,account,purpose,amount,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("classification.transaction.columns.order"));

            Parent restoredView = applicationContext.getBean(ViewLoader.class).load("classifications");
            interact(() -> stage.getScene().setRoot(restoredView));
            TableView<?> restoredTable = lookup("#classificationTransactionsTable").query();
            assertEquals(List.of("col.valueDate", "col.bookingDate", "col.payee", "col.account", "col.purpose",
                            "col.amount", "col.category", "col.labels").stream().map(I18n::get).toList(),
                    restoredTable.getColumns().stream().limit(8).map(TableColumn::getText).toList());
            assertFalse(restoredTable.getColumns().stream()
                    .filter(column -> I18n.get("col.purpose").equals(column.getText()))
                    .findFirst().orElseThrow().isVisible());

            MenuButton restoredMenu = lookup("#columnMenuButton").query();
            interact(restoredMenu.getItems().getLast()::fire);
            assertTrue(restoredTable.getColumns().stream().limit(8)
                    .allMatch(TableColumn::isVisible));
            assertEquals("date=true,valueDate=true,payee=true,account=true,purpose=true,amount=true,category=true,labels=true",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("classification.transaction.columns"));
            assertEquals("date,valueDate,payee,account,purpose,amount,category,labels",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("classification.transaction.columns.order"));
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
    void clickingTransactionCategoryPickerPreselectsCurrentCategory() throws Exception {
        String suffix = Long.toString(System.nanoTime());
        Category parent = createCategory("Picker parent " + suffix, null, null);
        Category category = createCategory("Picker child " + suffix, parent.getId(), null);
        Transaction transaction = createTransaction(category.getId(), "Category picker transaction", "20",
                LocalDate.of(2025, 2, 1));
        reloadClassificationsView();

        view.categoryTree().selectCategory(parent.getName());
        var table = view.table();
        String categoryColumn = I18n.get("col.category");
        assertEquals(category.getName(), table.categoryCellValue(transaction, categoryColumn));
        assertEquals("▾", table.assignmentCellArrowText(transaction, categoryColumn));
        table.openAssignmentCellPicker(transaction, categoryColumn);
        assertEquals(parent.getName() + " → " + category.getName(), table.picker().selectedOptionText());
        table.closeAssignmentCellPicker(transaction, categoryColumn);
    }

    @Test
    void clickingTransactionLabelsPickerShowsCurrentLabelsSelected() throws Exception {
        Label label = createLabel("Picker label " + System.nanoTime(), "#1976d2", null);
        Category category = createCategory("Picker category " + System.nanoTime(), null, null);
        Transaction transaction = createTransaction(category.getId(), "Label picker transaction", "20",
                LocalDate.of(2025, 2, 1));
        transactionService().updateLabels(transaction.getId(), Set.of(label.getId()));
        reloadClassificationsView();

        view.categoryTree().selectCategory(category.getName());
        var table = view.table();
        String labelsColumn = I18n.get("col.labels");
        assertEquals("▾", table.assignmentCellArrowText(transaction, labelsColumn));
        table.openAssignmentCellPicker(transaction, labelsColumn);
        assertTrue(table.picker().isOptionChecked(label.getName()));
        table.closeAssignmentCellPicker(transaction, labelsColumn);
    }

    @Test
    void selectingLabelShowsOnlyItsTransactionsAndBothRootsShowNone() throws Exception {
        Label label = createLabel("Travel " + System.nanoTime(), "#1976d2", null);
        Category category = createCategory("Label category " + System.nanoTime(), null, null);
        Transaction matching = createTransaction(category.getId(), "Labeled transaction", "20",
                LocalDate.of(2025, 2, 1));
        createTransaction(category.getId(), "Unlabeled transaction", "30", LocalDate.of(2025, 2, 2));
        transactionService().updateLabels(matching.getId(), Set.of(label.getId()));

        reloadClassificationsView();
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
        assertEquals(List.of(label.getName()), table.labelCellChipNames(matching, I18n.get("col.labels")));
        assertEquals(javafx.scene.paint.Color.web(label.getColor()),
                table.labelCellChips(matching, I18n.get("col.labels")).getFirst().getColor());
    }

    @Test
    void doubleClickingLabelOpensEditorAndSavesItsFields() throws Exception {
        Label label = createLabel("Editable label " + System.nanoTime(), "#1976d2", "Before");
        reloadClassificationsView();
        CategoryTreePOM tree = view.categoryTree();
        tree.doubleClickLabel(label.getName());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#labelNameField").tryQuery().isPresent());
        TextField nameField = lookup("#labelNameField").query();
        TextField commentField = lookup("#labelCommentField").query();
        ColorPicker colorPicker = lookup("#labelColorPicker").query();
        interact(() -> {
            nameField.setText("Renamed label");
            commentField.setText("Updated comment");
            colorPicker.setValue(javafx.scene.paint.Color.RED);
            lookup("#labelSaveButton").<Button>query().fire();
        });

        Label saved = labelService().getLabel(label.getId()).orElseThrow();
        assertEquals("Renamed label", saved.getName());
        assertEquals("Updated comment", saved.getComment());
        assertEquals("#FF0000", saved.getColor());
    }

    @Test
    void addLabelContextMenuAddsLabelUnderAllLabels() throws Exception {
        Category category = createCategory("Context menu category " + System.nanoTime(), null, null);
        reloadClassificationsView();
        CategoryTreePOM categories = view.categoryTree();
        TreeItem<String> categoryItem = categories.categoryItem(category.getName());
        categories.rightClickItem(categoryItem);
        assertFalse(categories.isContextMenuItemDisabled(categoryItem, "addLabelMenuItem"));
        categories.fireContextMenuAction(categoryItem, "addLabelMenuItem");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#labelNameField").tryQuery().isPresent());
        String labelName = "Added from tree " + System.nanoTime();
        interact(() -> {
            lookup("#labelNameField").<TextField>query().setText(labelName);
            lookup("#labelSaveButton").<Button>query().fire();
        });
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
        List<Label> labels = List.of(
                createLabel("Long travel label one", "#1976d2", null),
                createLabel("Long travel label two", "#cc4400", null),
                createLabel("Long travel label three", "#669900", null));
        HBox chips = LabelChipFactory.createAll(labels);

        interact(() -> {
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

    private TreeItem<String> treeItem(TreeItem<String> parent, String value) {
        return parent.getChildren().stream()
                .filter(item -> item.getValue().equals(value))
                .findFirst()
                .orElseThrow();
    }

    private void selectCategoryFilter(Button categoryFilter, String name) throws Exception {
        interact(categoryFilter::fire);
        waitForCategoryPicker();
        TextField search = lookup("#pickerSearch").query();
        ListView<?> options = lookup("#pickerList").query();
        interact(() -> search.setText(name));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> options.getItems().size() == 1);
        interact(() -> Event.fireEvent(search, keyEvent(KeyCode.ENTER)));
    }

    private void waitForCategoryPicker() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#searchableDropdownPicker").tryQuery().isPresent());
    }

    private void waitForCategoryPickerToClose() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> lookup("#pickerSearch").tryQuery().isEmpty());
    }

    private List<String> pickerOptionTexts(ListView<?> options) {
        return options.lookupAll(".list-cell").stream()
                .filter(ListCell.class::isInstance)
                .map(ListCell.class::cast)
                .filter(cell -> !cell.isEmpty())
                .map(cell -> (HBox) cell.getGraphic())
                .map(row -> (javafx.scene.control.Label) row.getChildren().get(1))
                .map(javafx.scene.control.Label::getText)
                .toList();
    }

    private KeyEvent keyEvent(KeyCode keyCode) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", keyCode,
                false, false, false, false);
    }

    private TreeItem<String> categoryTreeItem(TreeView<String> tree, String name) {
        TreeItem<String> categoriesRoot = treeItem(tree.getRoot(), I18n.get("classifications.categoriesRoot"));
        return treeItem(categoriesRoot, name);
    }

    private boolean hasTreeCell(TreeView<?> tree, TreeItem<?> item) {
        return tree.lookupAll(".tree-cell").stream()
                .filter(TreeCell.class::isInstance)
                .map(TreeCell.class::cast)
                .anyMatch(cell -> !cell.isEmpty() && cell.getTreeItem() == item);
    }

    private TreeCell<?> treeCellFor(TreeView<?> tree, TreeItem<?> item) {
        return tree.lookupAll(".tree-cell").stream()
                .filter(TreeCell.class::isInstance)
                .map(TreeCell.class::cast)
                .filter(cell -> !cell.isEmpty() && cell.getTreeItem() == item)
                .findFirst()
                .orElseThrow();
    }

    private void openCategoryEditor(TreeView<String> tree, TreeItem<String> item, TreeCell<?> cell) {
        interact(() -> tree.getSelectionModel().select(item));
        MenuItem editItem = cell.getContextMenu().getItems().stream()
                .filter(menuItem -> "editNodeMenuItem".equals(menuItem.getId()))
                .findFirst()
                .orElseThrow();
        interact(editItem::fire);
    }

    private void selectParent(ComboBox<?> selector, String label) {
        ComboBox rawSelector = selector;
        Object choice = (Object) rawSelector.getItems().stream()
                .filter(item -> label.equals(rawSelector.getConverter().toString(item)))
                .findFirst()
                .orElseThrow();
        interact(() -> rawSelector.getSelectionModel().select(choice));
    }

    private boolean hasParentChoice(ComboBox<?> selector, String label) {
        ComboBox rawSelector = selector;
        return rawSelector.getItems().stream()
                .anyMatch(choice -> label.equals(rawSelector.getConverter().toString(choice)));
    }

    private void reloadClassificationsView() {
        view = view.refresh();
    }

    private TableCell<?, ?> cellForTransaction(TableView<Transaction> table, TableColumn<?, ?> column,
                                               Transaction transaction) {
        return table.lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> !cell.isEmpty() && cell.getTableColumn() == column
                        && cell.getTableRow() != null && cell.getTableRow().getItem() instanceof Transaction row
                        && transaction.getId().equals(row.getId()))
                .findFirst()
                .orElseThrow();
    }

    private Node cellForRow(TableView<Transaction> table, int rowIndex) {
        return table.lookupAll(".table-cell").stream()
                .filter(node -> node instanceof TableCell<?, ?>)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> !cell.isEmpty() && cell.getIndex() == rowIndex)
                .findFirst()
                .orElseThrow();
    }

    private TableRow<Transaction> rowFor(TableView<Transaction> table, int rowIndex) {
        return table.lookupAll(".table-row-cell").stream()
                .filter(node -> node instanceof TableRow<?> row && row.getIndex() == rowIndex)
                .map(node -> (TableRow<Transaction>) node)
                .findFirst()
                .orElseThrow();
    }

    private void acceptBulkEditDialog() {
        interact(lookup("#pickerSave").<Button>query()::fire);
    }

    private LabelService labelService() {
        return applicationContext.getBean(LabelService.class);
    }
}
