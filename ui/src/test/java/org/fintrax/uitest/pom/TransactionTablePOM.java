package org.fintrax.uitest.pom;

import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.geometry.Orientation;
import javafx.geometry.Bounds;
import javafx.scene.control.ScrollBar;
import org.testfx.api.FxRobot;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import org.fintrax.config.I18n;
import org.fintrax.model.Transaction;

import java.util.ArrayList;
import java.util.List;

/**
 * Typed region POM for the shared transaction table and workspace summary.
 * Scoped to the workspace table via its configured id.
 */
public class TransactionTablePOM extends ViewPOM {
    public static final String BOOKING_DATE_COLUMN_ID = "bookingDate";
    public static final String VALUE_DATE_COLUMN_ID = "valueDate";
    public static final String PAYEE_COLUMN_ID = "payee";
    public static final String ACCOUNT_COLUMN_ID = "account";
    public static final String PURPOSE_COLUMN_ID = "purpose";
    public static final String AMOUNT_COLUMN_ID = "amount";
    public static final String BALANCE_COLUMN_ID = "balance";
    public static final String CATEGORY_COLUMN_ID = "category";
    public static final String LABELS_COLUMN_ID = "labels";

    private static final List<String> COLUMN_IDS = List.of(
            BOOKING_DATE_COLUMN_ID, VALUE_DATE_COLUMN_ID, PAYEE_COLUMN_ID, ACCOUNT_COLUMN_ID,
            PURPOSE_COLUMN_ID, AMOUNT_COLUMN_ID, BALANCE_COLUMN_ID, CATEGORY_COLUMN_ID, LABELS_COLUMN_ID);

    private final String tableId;

    public TransactionTablePOM(Parent scopeRoot, FxRobot fxRobot) {
        this(scopeRoot, fxRobot, "classificationTransactionsTable");
    }

    public TransactionTablePOM(Parent scopeRoot, FxRobot fxRobot, String tableId) {
        super(scopeRoot, fxRobot);
        this.tableId = tableId;
    }

    /** Returns the dropdown picker popup POM used by cell assignment controls. */
    public DropdownPickerPOM picker() {
        return new DropdownPickerPOM(scope(), fxRobot());
    }

    // ── Rows and selection ──────────────────────────────────────────────────

    /** Returns a snapshot of the displayed transactions. */
    public List<Transaction> items() {
        return read(() -> List.copyOf(table().getItems()));
    }

    /** Returns the number of displayed transactions. */
    public int rowCount() {
        return read(() -> table().getItems().size());
    }

    /** Returns transaction ids in display order. */
    public List<Long> transactionIds() {
        return items().stream().map(Transaction::getId).toList();
    }

    /** Returns the transaction at the given display index. */
    public Transaction itemAt(int index) {
        return read(() -> table().getItems().get(index));
    }

    /** Returns the display index of a transaction, or -1 when absent. */
    public int indexOf(Transaction transaction) {
        return read(() -> table().getItems().indexOf(transaction));
    }

    /** Returns the table selection mode. */
    public SelectionMode selectionMode() {
        return read(() -> table().getSelectionModel().getSelectionMode());
    }

    /** Selects a row index. */
    public TransactionTablePOM selectRow(int index) {
        interact(() -> table().getSelectionModel().select(index));
        return this;
    }

    /** Selects multiple row indices. */
    public TransactionTablePOM selectRows(int... indices) {
        interact(() -> {
            for (int index : indices) table().getSelectionModel().select(index);
        });
        return this;
    }

    /** Clicks a displayed transaction row through TestFX's pointer interaction. */
    public TransactionTablePOM clickTransaction(Transaction transaction) {
        int index = indexOf(transaction);
        if (index < 0) throw new ElementNotFoundException("Transaction not displayed: " + transaction.getId());
        fxRobot().clickOn(rowFor(index));
        return this;
    }

    /** Returns whether the payee text is rendered in bold for a transaction. */
    public boolean isPayeeBold(Transaction transaction) {
        return read(() -> cellFor(transaction, PAYEE_COLUMN_ID).getFont().getStyle().contains("Bold"));
    }

    /** Clears the table selection. */
    public TransactionTablePOM clearSelection() {
        interact(() -> table().getSelectionModel().clearSelection());
        return this;
    }

    /** Applies CSS and layout after a selection or theme change. */
    public TransactionTablePOM layout() {
        interact(() -> {
            scope().applyCss();
            scope().layout();
            table().applyCss();
            table().layout();
        });
        return this;
    }

    /** Returns selected row indices. */
    public List<Integer> selectedRowIndices() {
        return read(() -> List.copyOf(table().getSelectionModel().getSelectedIndices()));
    }

    /** Returns selected transactions. */
    public List<Transaction> selectedItems() {
        return read(() -> List.copyOf(table().getSelectionModel().getSelectedItems()));
    }

    /** Returns selected transaction ids. */
    public List<Long> selectedTransactionIds() {
        return selectedItems().stream().map(Transaction::getId).toList();
    }

    // ── Scrolling and rows ──────────────────────────────────────────────────

    /** Scrolls a row index into the viewport. */
    public TransactionTablePOM scrollToRow(int index) {
        interact(() -> table().scrollTo(index));
        return this;
    }

    /** Scrolls a transaction into the viewport. */
    public TransactionTablePOM scrollToItem(Transaction transaction) {
        int index = indexOf(transaction);
        if (index < 0) throw new ElementNotFoundException("Transaction not displayed: " + transaction.getId());
        return scrollToRow(index);
    }

    /** Returns the rendered table row for an index, waiting for it to appear. */
    @SuppressWarnings("unchecked")
    public TableRow<Transaction> rowFor(int rowIndex) {
        waitFor(() -> findRow(rowIndex) != null);
        return read(() -> findRow(rowIndex));
    }

    /** Returns the background color of a rendered transaction row. */
    public Color rowBackgroundColor(int rowIndex) {
        return read(() -> {
            var fill = rowFor(rowIndex).getBackground().getFills().getLast().getFill();
            return fill instanceof Color color ? color : null;
        });
    }

    /** Returns the text color of a row cell carrying the given style class. */
    public Color cellTextColor(int rowIndex, String styleClass) {
        return read(() -> {
            TableRow<Transaction> row = rowFor(rowIndex);
            TableCell<?, ?> cell = row.lookupAll(".table-cell").stream()
                    .filter(TableCell.class::isInstance)
                    .map(node -> (TableCell<?, ?>) node)
                    .filter(candidate -> candidate.getStyleClass().contains(styleClass))
                    .findFirst()
                    .orElseThrow(() -> new ElementNotFoundException(
                            "No cell with style class '" + styleClass + "' in row " + rowIndex));
            return cell.getTextFill() instanceof Color color ? color : null;
        });
    }

    /** Returns the right border color of the first cell in a rendered row. */
    public Color rightBorderColor(int rowIndex) {
        return read(() -> {
            TableCell<?, ?> cell = cellForRow(rowIndex);
            if (cell.getBorder() == null) throw new ElementNotFoundException("No cell border in row " + rowIndex);
            return (Color) cell.getBorder().getStrokes().getFirst().getRightStroke();
        });
    }

    @SuppressWarnings("unchecked")
    private TableRow<Transaction> findRow(int rowIndex) {
        return table().lookupAll(".table-row-cell").stream()
                .filter(node -> node instanceof TableRow<?>)
                .map(node -> (TableRow<Transaction>) node)
                .filter(row -> row.getIndex() == rowIndex)
                .findFirst()
                .orElse(null);
    }

    // ── Columns and sorting ─────────────────────────────────────────────────

    /** Returns the displayed column heading texts in order. */
    public List<String> columnHeadings() {
        return read(() -> table().getColumns().stream().map(TableColumn::getText).toList());
    }

    /** Returns the displayed column heading texts excluding the column-menu column. */
    public List<String> dataColumnHeadings() {
        return read(() -> table().getColumns().stream()
                .filter(column -> !(column.getGraphic() instanceof MenuButton))
                .map(TableColumn::getText)
                .toList());
    }

    /** Returns the IDs of data columns in display order. */
    public List<String> dataColumnIds() {
        return read(() -> table().getColumns().stream()
                .filter(column -> !(column.getGraphic() instanceof MenuButton))
                .map(column -> columnId(column.getText()))
                .toList());
    }

    /** Returns whether a column exists with the given column ID. */
    public boolean hasColumn(String columnId) {
        return read(() -> findColumn(columnId) != null);
    }

    /** Returns whether a column is visible. */
    public boolean isColumnVisible(String columnId) {
        return read(() -> column(columnId).isVisible());
    }

    /** Returns a column's rendered width. */
    public double columnWidth(String columnId) {
        return read(() -> column(columnId).getWidth());
    }

    /** Returns the table's current width. */
    public double tableWidth() {
        return read(() -> table().getWidth());
    }

    /** Returns the sum of visible column widths. */
    public double totalVisibleColumnWidth() {
        return read(() -> table().getColumns().stream()
                .filter(TableColumn::isVisible)
                .mapToDouble(TableColumn::getWidth)
                .sum());
    }

    /** Returns whether the table currently renders a visible horizontal scrollbar. */
    public boolean hasVisibleHorizontalScrollbar() {
        return read(() -> table().lookupAll(".scroll-bar").stream()
                .filter(ScrollBar.class::isInstance)
                .map(ScrollBar.class::cast)
                .anyMatch(scrollBar -> scrollBar.getOrientation() == Orientation.HORIZONTAL
                        && scrollBar.isVisible()));
    }

    /** Returns all data-column visibility menu labels, excluding the reset action. */
    public List<String> columnVisibilityMenuItems() {
        return read(() -> menuButton().getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(MenuItem::getText)
                .toList());
    }

    /** Returns whether every data-column visibility menu item is selected. */
    public boolean areAllColumnVisibilityItemsSelected() {
        return read(() -> menuButton().getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast)
                .allMatch(CheckMenuItem::isSelected));
    }

    /** Returns whether the reset-columns action is the last menu item. */
    public boolean isResetColumnsActionLast() {
        return read(() -> !menuButton().getItems().isEmpty()
                && I18n.get("button.columns.reset").equals(menuButton().getItems().getLast().getText()));
    }

    /** Returns whether every data column is visible. */
    public boolean areAllDataColumnsVisible() {
        return read(() -> table().getColumns().stream()
                .filter(column -> !(column.getGraphic() instanceof MenuButton))
                .allMatch(TableColumn::isVisible));
    }

    /** Waits until all visible columns fit within the table width. */
    public TransactionTablePOM waitUntilVisibleColumnsFit() {
        waitFor(() -> totalVisibleColumnWidth() <= tableWidth() + 1);
        return this;
    }

    /** Sorts the table by a single column in the given direction. */
    public TransactionTablePOM sortByColumn(String columnId, TableColumn.SortType sortType) {
        interact(() -> {
            TableColumn<Transaction, ?> column = column(columnId);
            column.setSortType(sortType);
            table().getSortOrder().setAll(column);
        });
        return this;
    }

    /** Returns the heading texts in the current sort order. */
    public List<String> sortOrderHeadings() {
        return read(() -> table().getSortOrder().stream().map(TableColumn::getText).toList());
    }

    /** Returns the sort type of the first sorted column, or {@code null}. */
    public TableColumn.SortType firstSortType() {
        return read(() -> table().getSortOrder().isEmpty()
                ? null : table().getSortOrder().getFirst().getSortType());
    }

    public List<TableColumn.SortType> sortOrderTypes() {
        return read(() -> table().getSortOrder().stream().map(TableColumn::getSortType).toList());
    }

    public TransactionTablePOM setSortOrder(List<Sort> sorts) {
        interact(() -> {
            table().getSortOrder().clear();
            for (Sort sort : sorts) {
                TableColumn<Transaction, ?> column = column(sort.columnId());
                column.setSortType(sort.sortType());
                table().getSortOrder().add(column);
            }
        });
        return this;
    }

    public boolean areRowsInSortOrder() {
        return read(() -> {
            List<Transaction> visible = List.copyOf(table().getItems());
            List<Transaction> sorted = new ArrayList<>(visible);
            sorted.sort(table().getComparator());
            return sorted.equals(visible);
        });
    }

    public boolean areSortIndicatorsVisibleAndCentered() {
        return read(() -> table().getSortOrder().stream().allMatch(column -> {
            Node header = table().lookupAll(".column-header").stream()
                    .filter(candidate -> candidate.lookup(".label") instanceof Label label
                            && column.getText().equals(label.getText()))
                    .findFirst().orElse(null);
            if (header == null) return false;
            Node arrow = header.lookup(".arrow");
            Node dots = header.lookup(".sort-order-dots-container");
            if (arrow == null || dots == null || !arrow.isVisible()) return false;
            Bounds arrowBounds = arrow.localToScene(arrow.getBoundsInLocal());
            Bounds dotsBounds = dots.localToScene(dots.getBoundsInLocal());
            double arrowCenter = arrowBounds.getMinX() + arrowBounds.getWidth() / 2;
            double dotsCenter = dotsBounds.getMinX() + dotsBounds.getWidth() / 2;
            return Math.abs(arrowCenter - dotsCenter) <= 0.5;
        }));
    }

    public TransactionTablePOM resetColumns() {
        return fireColumnMenuAction(I18n.get("button.columns.reset"));
    }

    /** Moves a column to a new index. */
    public TransactionTablePOM moveColumn(String columnId, int newIndex) {
        interact(() -> {
            TableColumn<Transaction, ?> column = column(columnId);
            table().getColumns().remove(column);
            table().getColumns().add(newIndex, column);
        });
        return this;
    }

    // ── Column visibility menu ──────────────────────────────────────────────

    /** Returns whether the column-menu button is the graphic of the last table column. */
    public boolean isColumnMenuOnLastColumn() {
        return read(() -> {
            MenuButton menu = menuButton();
            return !table().getColumns().isEmpty()
                    && table().getColumns().getLast().getGraphic() == menu;
        });
    }

    /** Returns the column-menu item texts. */
    public List<String> columnMenuItems() {
        return read(() -> menuButton().getItems().stream().map(MenuItem::getText).toList());
    }

    /** Returns whether the checkable column-menu item for the given column ID is selected. */
    public boolean isColumnMenuItemSelected(String columnId) {
        return read(() -> {
            CheckMenuItem item = checkMenuItem(columnHeading(columnId));
            if (item == null) throw new ElementNotFoundException("Column menu item not found: " + columnId);
            return item.isSelected();
        });
    }

    /** Sets a checkable column-menu item's selected state by column ID. */
    public TransactionTablePOM setColumnMenuItemSelected(String columnId, boolean selected) {
        interact(() -> {
            CheckMenuItem item = checkMenuItem(columnHeading(columnId));
            if (item == null) throw new ElementNotFoundException("Column menu item not found: " + columnId);
            item.setSelected(selected);
        });
        return this;
    }

    /** Fires a column-menu item by its text (e.g. the reset action). */
    public TransactionTablePOM fireColumnMenuAction(String itemText) {
        interact(() -> menuButton().getItems().stream()
                .filter(item -> itemText.equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Column menu item not found: " + itemText))
                .fire());
        return this;
    }

    // ── Cells and interactions ──────────────────────────────────────────────

    /** Returns the rendered cell for a transaction and column ID, waiting for it to appear. */
    public TableCell<?, ?> cellFor(Transaction transaction, String columnId) {
        TableColumn<Transaction, ?> column = column(columnId);
        scrollToItem(transaction);
        waitFor(() -> findCellForTransaction(transaction, column) != null);
        return read(() -> findCellForTransaction(transaction, column));
    }

    /** Returns the rendered cell for a row index and column ID, waiting for it to appear. */
    public TableCell<?, ?> cellFor(int rowIndex, String columnId) {
        TableColumn<Transaction, ?> column = column(columnId);
        scrollToRow(rowIndex);
        waitFor(() -> findCellAt(rowIndex, column) != null);
        return read(() -> findCellAt(rowIndex, column));
    }

    /** Returns the rendered cell for a specific row index (any column). */
    public TableCell<?, ?> cellForRow(int rowIndex) {
        waitFor(() -> findRow(rowIndex) != null);
        return read(() -> {
            TableRow<Transaction> row = findRow(rowIndex);
            if (row == null) throw new ElementNotFoundException("No table row: " + rowIndex);
            return row.lookupAll(".table-cell").stream()
                    .filter(TableCell.class::isInstance)
                    .map(node -> (TableCell<?, ?>) node)
                    .filter(cell -> !cell.isEmpty())
                    .findFirst()
                    .orElseThrow(() -> new ElementNotFoundException("No table cell in row: " + rowIndex));
        });
    }

    /** Returns the text of a transaction's cell in the given column ID. */
    public String cellText(Transaction transaction, String columnId) {
        TableCell<?, ?> cell = cellFor(transaction, columnId);
        return read(cell::getText);
    }

    public String cellTextByHeading(Transaction transaction, String heading) {
        TableColumn<Transaction, ?> column = columnByHeading(heading);
        scrollToItem(transaction);
        waitFor(() -> findCellForTransaction(transaction, column) != null);
        return read(() -> {
            TableCell<?, ?> cell = findCellForTransaction(transaction, column);
            if (cell.getGraphic() instanceof Label label) return label.getText();
            return cell.getText();
        });
    }

    public Object cellValueByHeading(Transaction transaction, String heading) {
        return read(() -> columnByHeading(heading).getCellData(transaction));
    }

    public double columnPreferredWidthByHeading(String heading) {
        return read(() -> columnByHeading(heading).getPrefWidth());
    }

    public double columnMaximumWidthByHeading(String heading) {
        return read(() -> columnByHeading(heading).getMaxWidth());
    }

    public boolean isColumnResizableByHeading(String heading) {
        return read(() -> columnByHeading(heading).isResizable());
    }

    public boolean isColumnSortableByHeading(String heading) {
        return read(() -> columnByHeading(heading).isSortable());
    }

    public TransactionTablePOM sortByHeading(String heading, TableColumn.SortType sortType) {
        interact(() -> {
            TableColumn<Transaction, ?> column = columnByHeading(heading);
            column.setSortType(sortType);
            table().getSortOrder().setAll(column);
            table().sort();
        });
        return this;
    }

    /** Returns the alignment of a transaction's cell in the given column ID. */
    public Pos cellAlignment(Transaction transaction, String columnId) {
        TableCell<?, ?> cell = cellFor(transaction, columnId);
        return read(cell::getAlignment);
    }

    /** Double-clicks a transaction's cell in the given column ID. */
    public TransactionTablePOM doubleClickCell(Transaction transaction, String columnId) {
        TableCell<?, ?> cell = cellFor(transaction, columnId);
        interact(() -> Event.fireEvent(cell, new MouseEvent(MouseEvent.MOUSE_CLICKED,
                1, 1, 1, 1, MouseButton.PRIMARY, 2,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(cell, 1, 1))));
        return this;
    }

    /** Right-clicks a row to select it and make its context menu available. */
    public TransactionTablePOM rightClickRow(int rowIndex) {
        TableCell<?, ?> cell = cellForRow(rowIndex);
        interact(() -> {
            sendMouse(cell, MouseEvent.MOUSE_PRESSED, MouseButton.SECONDARY, 1);
            sendMouse(cell, MouseEvent.MOUSE_CLICKED, MouseButton.SECONDARY, 1);
        });
        return this;
    }

    /** Returns the row context menu. */
    public ContextMenu rowContextMenu(int rowIndex) {
        TableRow<Transaction> row = rowFor(rowIndex);
        return read(row::getContextMenu);
    }

    /** Returns the row context menu item texts. */
    public List<String> rowContextMenuItems(int rowIndex) {
        ContextMenu menu = rowContextMenu(rowIndex);
        return read(() -> menu.getItems().stream().map(MenuItem::getText).toList());
    }

    /** Fires a row context menu item by its text. */
    public TransactionTablePOM fireRowContextMenuAction(int rowIndex, String itemText) {
        ContextMenu menu = rowContextMenu(rowIndex);
        interact(() -> menu.getItems().stream()
                .filter(item -> itemText.equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Row context menu item not found: " + itemText))
                .fire());
        return this;
    }

    /** Opens the category or label assignment picker from a row context menu. */
    public DropdownPickerPOM openAssignmentPickerFromContextMenu(int rowIndex, String actionText) {
        selectRow(rowIndex);
        fireRowContextMenuAction(rowIndex, actionText);
        return picker().waitUntilOpen();
    }

    /** Dismisses the currently open context menu using Escape. */
    public TransactionTablePOM dismissContextMenu() {
        fxRobot().press(javafx.scene.input.KeyCode.ESCAPE);
        return this;
    }

    // ── Assignment cells ────────────────────────────────────────────────────

    /** Returns the displayed value from the assignment cell identified by column ID. */
    public String categoryCellValue(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        return read(() -> {
            Label value = (Label) control.getChildren().getFirst();
            return value.getText();
        });
    }

    /** Returns the arrow button text on an assignment cell identified by column ID. */
    public String assignmentCellArrowText(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        return read(() -> ((Button) control.getChildren().get(1)).getText());
    }

    public boolean assignmentPickerButtonHasScreenPosition(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        return read(() -> {
            Node pickerButton = ((Button) control.getChildren().get(1));
            return pickerButton.getScene() != null
                    && pickerButton.localToScreen(pickerButton.getBoundsInLocal()) != null;
        });
    }

    /** Fires the dropdown button on an assignment cell by column ID and waits for its picker popup. */
    public TransactionTablePOM openAssignmentCellPicker(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        Button button = read(() -> (Button) control.getChildren().get(1));
        interact(button::fire);
        picker().waitUntilOpen();
        return this;
    }

    /** Closes an assignment picker by toggling the same cell dropdown button identified by column ID. */
    public TransactionTablePOM closeAssignmentCellPicker(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        Button button = read(() -> (Button) control.getChildren().get(1));
        interact(button::fire);
        picker().waitUntilClosed();
        return this;
    }

    /** Returns label chip names displayed in an assignment cell identified by column ID. */
    public List<String> labelCellChipNames(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        return read(() -> {
            Node first = control.getChildren().getFirst();
            if (!(first instanceof HBox chips)) return List.of();
            List<String> names = new ArrayList<>();
            for (Node child : chips.getChildren()) {
                if (child instanceof Label label && !"...".equals(label.getText())) names.add(label.getText());
            }
            return List.copyOf(names);
        });
    }

    /** Returns label chips displayed in an assignment cell identified by column ID. */
    public List<LabelChipPOM> labelCellChips(Transaction transaction, String columnId) {
        HBox control = assignmentControl(transaction, columnId);
        return read(() -> {
            Node first = control.getChildren().getFirst();
            if (!(first instanceof HBox chips)) return List.of();
            List<LabelChipPOM> result = new ArrayList<>();
            for (Node child : chips.getChildren()) {
                if (child instanceof Label label && !"...".equals(label.getText())) {
                    result.add(new LabelChipPOM(label, fxRobot()));
                }
            }
            return List.copyOf(result);
        });
    }

    // ── Workspace summary ───────────────────────────────────────────────────

    /** Returns the transaction count badge text. */
    public String countText() {
        return read(() -> typed("#transactionCountValue", Label.class).getText());
    }

    /** Returns the transaction total amount text. */
    public String totalText() {
        return read(() -> typed("#transactionTotalAmount", Label.class).getText());
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private TableView<Transaction> table() {
        return (TableView<Transaction>) typed("#" + tableId, TableView.class);
    }

    private MenuButton menuButton() {
        return table().getColumns().stream()
                .map(TableColumn::getGraphic)
                .filter(MenuButton.class::isInstance)
                .map(MenuButton.class::cast)
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Column menu button not found"));
    }

    private CheckMenuItem checkMenuItem(String itemText) {
        return menuButton().getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast)
                .filter(item -> itemText.equals(item.getText()))
                .findFirst()
                .orElse(null);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<Transaction, ?> column(String columnId) {
        String heading = columnHeading(columnId);
        return table().getColumns().stream()
                .filter(column -> heading.equals(column.getText()))
                .map(column -> (TableColumn<Transaction, ?>) column)
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Table column not found: " + columnId));
    }

    private TableColumn<Transaction, ?> findColumn(String columnId) {
        String heading = columnHeading(columnId);
        return table().getColumns().stream()
                .filter(column -> heading.equals(column.getText()))
                .findFirst()
                .orElse(null);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<Transaction, ?> columnByHeading(String heading) {
        return table().getColumns().stream()
                .filter(column -> heading.equals(column.getText()))
                .map(column -> (TableColumn<Transaction, ?>) column)
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Table column not found: " + heading));
    }

    private TableCell<?, ?> findCellForTransaction(Transaction transaction, TableColumn<Transaction, ?> column) {
        return table().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> !cell.isEmpty() && cell.getTableColumn() == column
                        && cell.getTableRow() != null
                        && cell.getTableRow().getItem() instanceof Transaction row
                        && transaction.getId().equals(row.getId()))
                .findFirst()
                .orElse(null);
    }

    private TableCell<?, ?> findCellAt(int rowIndex, TableColumn<Transaction, ?> column) {
        return table().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> !cell.isEmpty() && cell.getTableColumn() == column
                        && cell.getIndex() == rowIndex)
                .findFirst()
                .orElse(null);
    }

    private HBox assignmentControl(Transaction transaction, String columnId) {
        TableCell<?, ?> cell = cellFor(transaction, columnId);
        return read(() -> {
            if (cell.getGraphic() instanceof HBox control) return control;
            throw new ElementNotFoundException("No assignment control in cell for column: " + columnId);
        });
    }

    private String columnId(String heading) {
        return COLUMN_IDS.stream()
                .filter(columnId -> columnHeading(columnId).equals(heading))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Unknown table column heading: " + heading));
    }

    private static String columnHeading(String columnId) {
        return I18n.get("col." + columnId);
    }

    public record Sort(String columnId, TableColumn.SortType sortType) { }

    private static void sendMouse(Node target, javafx.event.EventType<MouseEvent> type,
                                  MouseButton button, int clickCount) {
        Event.fireEvent(target, new MouseEvent(type,
                1, 1, 1, 1, button, clickCount,
                false, false, false, false,
                false, false, false, false, false, true,
                new PickResult(target, 1, 1)));
    }
}
