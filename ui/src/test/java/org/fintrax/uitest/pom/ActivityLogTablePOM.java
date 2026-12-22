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
import org.testfx.api.FxRobot;
import org.fintrax.config.I18n;
import org.fintrax.model.ActivityLog;

import java.util.List;

/** POM for the activity log table and its column controls. */
public class ActivityLogTablePOM extends ViewPOM {
    public static final String TIMESTAMP_COLUMN_ID = "timestamp";
    public static final String ACTION_COLUMN_ID = "action";
    public static final String ENTITY_TYPE_COLUMN_ID = "entityType";
    public static final String ENTITY_ID_COLUMN_ID = "entityId";
    public static final String DESCRIPTION_COLUMN_ID = "description";

    private static final List<String> COLUMN_IDS = List.of(TIMESTAMP_COLUMN_ID, ACTION_COLUMN_ID,
            ENTITY_TYPE_COLUMN_ID, ENTITY_ID_COLUMN_ID, DESCRIPTION_COLUMN_ID);

    public ActivityLogTablePOM(Parent viewRoot, FxRobot fxRobot) {
        super(viewRoot, fxRobot);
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

    public List<String> dataColumnIds() {
        return read(() -> table().getColumns().stream()
                .filter(column -> !(column.getGraphic() instanceof MenuButton))
                .map(column -> columnId(column.getText()))
                .toList());
    }

    public List<String> columnMenuItems() {
        return read(() -> columnMenu().getItems().stream().map(MenuItem::getText).toList());
    }

    public boolean isColumnMenuOnLastColumn() {
        return read(() -> !table().getColumns().isEmpty()
                && table().getColumns().getLast().getGraphic() == columnMenu());
    }

    public boolean isColumnVisible(String columnId) {
        return read(() -> column(columnId).isVisible());
    }

    public ActivityLogTablePOM setColumnVisible(String columnId, boolean visible) {
        interact(() -> checkMenuItem(columnId).setSelected(visible));
        return this;
    }

    public ActivityLogTablePOM moveColumn(String columnId, int index) {
        interact(() -> {
            TableColumn<ActivityLog, ?> column = column(columnId);
            table().getColumns().remove(column);
            table().getColumns().add(index, column);
        });
        return this;
    }

    public ActivityLogTablePOM restoreColumnOrder(List<String> columnIds) {
        for (int index = 0; index < columnIds.size(); index++) {
            moveColumn(columnIds.get(index), index);
        }
        return this;
    }

    public ActivityLogTablePOM sortBy(String columnId, TableColumn.SortType sortType) {
        interact(() -> {
            TableColumn<ActivityLog, ?> column = column(columnId);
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

    public Object cellValue(ActivityLog item, String columnId) {
        return read(() -> column(columnId).getCellObservableValue(item).getValue());
    }

    public TableCell<?, ?> cellForItem(Object item) {
        waitFor(() -> findCell(item, null) != null);
        return read(() -> findCell(item, null));
    }

    public TableCell<?, ?> cellForItem(Object item, String columnId) {
        waitFor(() -> findCell(item, columnId) != null);
        return read(() -> findCell(item, columnId));
    }

    public Node textNodeForItem(Object item, String columnId) {
        return read(() -> {
            Node text = cellForItem(item, columnId).lookup(".text");
            if (text == null) throw new ElementNotFoundException("No text node for activity log cell: " + columnId);
            return text;
        });
    }

    public Tooltip tooltipForItem(Object item, String columnId) {
        return read(() -> cellForItem(item, columnId).getTooltip());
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

    private TableColumn<ActivityLog, ?> column(String columnId) {
        String heading = columnHeading(columnId);
        return read(() -> table().getColumns().stream()
                .filter(candidate -> heading.equals(candidate.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Activity log column not found: " + columnId)));
    }

    private CheckMenuItem checkMenuItem(String columnId) {
        String heading = columnHeading(columnId);
        return read(() -> columnMenu().getItems().stream()
                .filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast)
                .filter(item -> heading.equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Column menu item not found: " + columnId)));
    }

    private TableCell<?, ?> findCell(Object item, String columnId) {
        String heading = columnId == null ? null : columnHeading(columnId);
        return table().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(node -> (TableCell<?, ?>) node)
                .filter(cell -> item.equals(cell.getItem()))
                .filter(cell -> heading == null || heading.equals(cell.getTableColumn().getText()))
                .findFirst()
                .orElse(null);
    }

    private String columnId(String heading) {
        return COLUMN_IDS.stream()
                .filter(columnId -> columnHeading(columnId).equals(heading))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Unknown activity log column heading: " + heading));
    }

    private static String columnHeading(String columnId) {
        return I18n.get("col." + columnId);
    }
}
