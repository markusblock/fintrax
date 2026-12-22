package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import org.fintrax.config.I18n;
import org.fintrax.model.ActivityLog;

import java.util.List;

/** POM for the activity log table and its column controls. */
public class ActivityLogTablePOM extends ViewPOM {
    public ActivityLogTablePOM(Parent viewRoot) {
        super(viewRoot);
    }

    public List<ActivityLog> items() {
        return read(() -> List.copyOf(table().getItems()));
    }

    public ActivityLogTablePOM setItems(List<ActivityLog> items) {
        interact(() -> table().getItems().setAll(items));
        return this;
    }

    public ActivityLogTablePOM addItem(ActivityLog item) {
        interact(() -> table().getItems().add(item));
        return this;
    }

    public List<String> columnHeadings() {
        return read(() -> table().getColumns().stream().map(TableColumn::getText).toList());
    }

    public List<String> dataColumnHeadings() {
        return read(() -> table().getColumns().stream()
                .filter(column -> !(column.getGraphic() instanceof MenuButton))
                .map(TableColumn::getText)
                .toList());
    }

    public List<String> columnMenuItems() {
        return read(() -> columnMenu().getItems().stream().map(MenuItem::getText).toList());
    }

    public boolean isColumnMenuOnLastColumn() {
        return read(() -> !table().getColumns().isEmpty()
                && table().getColumns().getLast().getGraphic() == columnMenu());
    }

    public boolean isColumnVisible(String heading) {
        return read(() -> column(heading).isVisible());
    }

    public ActivityLogTablePOM setColumnVisible(String heading, boolean visible) {
        interact(() -> checkMenuItem(heading).setSelected(visible));
        return this;
    }

    public ActivityLogTablePOM moveColumn(String heading, int index) {
        interact(() -> {
            TableColumn<ActivityLog, ?> column = column(heading);
            table().getColumns().remove(column);
            table().getColumns().add(index, column);
        });
        return this;
    }

    public ActivityLogTablePOM restoreColumnOrder(List<String> headings) {
        for (int index = 0; index < headings.size(); index++) {
            moveColumn(headings.get(index), index);
        }
        return this;
    }

    public ActivityLogTablePOM sortBy(String heading, TableColumn.SortType sortType) {
        interact(() -> {
            TableColumn<ActivityLog, ?> column = column(heading);
            column.setSortType(sortType);
            table().getSortOrder().setAll(column);
            table().sort();
        });
        return this;
    }

    public List<String> sortOrderHeadings() {
        return read(() -> table().getSortOrder().stream().map(TableColumn::getText).toList());
    }

    public TableColumn.SortType firstSortType() {
        return read(() -> table().getSortOrder().isEmpty()
                ? null : table().getSortOrder().getFirst().getSortType());
    }

    public ActivityLogTablePOM sort() {
        interact(() -> table().sort());
        return this;
    }

    public Object cellValue(ActivityLog item, String heading) {
        return read(() -> column(heading).getCellObservableValue(item).getValue());
    }

    public TableCell<?, ?> cellForItem(Object item) {
        waitFor(() -> findCell(item, null) != null);
        return read(() -> findCell(item, null));
    }

    public TableCell<?, ?> cellForItem(Object item, String heading) {
        waitFor(() -> findCell(item, heading) != null);
        return read(() -> findCell(item, heading));
    }

    public Node textNodeForItem(Object item, String heading) {
        return read(() -> {
            Node text = cellForItem(item, heading).lookup(".text");
            if (text == null) throw new ElementNotFoundException("No text node for activity log cell: " + heading);
            return text;
        });
    }

    public Tooltip tooltipForItem(Object item, String heading) {
        return read(() -> cellForItem(item, heading).getTooltip());
    }

    public boolean hasEmptyCellWithoutTooltip() {
        return read(() -> table().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(TableCell.class::cast)
                .anyMatch(cell -> cell.isEmpty() && cell.getTooltip() == null));
    }

    public ActivityLogTablePOM resetColumns() {
        interact(() -> columnMenu().getItems().stream()
                .filter(item -> I18n.get("button.columns.reset").equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Column reset action not found"))
                .fire());
        return this;
    }

    private TableView<ActivityLog> table() {
        return typed("#logTable", TableView.class);
    }

    private MenuButton columnMenu() {
        return typed("#columnMenuButton", MenuButton.class);
    }

    private TableColumn<ActivityLog, ?> column(String heading) {
        return read(() -> table().getColumns().stream()
                .filter(candidate -> heading.equals(candidate.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Activity log column not found: " + heading)));
    }

    private CheckMenuItem checkMenuItem(String heading) {
        return read(() -> columnMenu().getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast)
                .filter(item -> heading.equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Column menu item not found: " + heading)));
    }

    private TableCell<?, ?> findCell(Object item, String heading) {
        return table().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> item.equals(cell.getItem()))
                .filter(cell -> heading == null || heading.equals(cell.getTableColumn().getText()))
                .findFirst()
                .orElse(null);
    }
}
