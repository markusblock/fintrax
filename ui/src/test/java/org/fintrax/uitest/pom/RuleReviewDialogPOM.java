package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
import javafx.geometry.Pos;
import javafx.stage.Stage;
import javafx.geometry.Bounds;
import org.testfx.api.FxRobot;
import org.fintrax.service.TransactionRulePreview;

import java.util.List;

/** POM for the rule review dialog opened after a bank sync. */
public class RuleReviewDialogPOM extends ViewPOM {
    public RuleReviewDialogPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    public List<Long> transactionIds() {
        return read(() -> ((TableView<?>) typed("#ruleReviewTable", TableView.class)).getItems().stream()
                .map(TransactionRulePreview.class::cast)
                .map(TransactionRulePreview::transactionId)
                .toList());
    }

    public boolean isResizable() {
        return read(() -> ((Stage) scope().getScene().getWindow()).isResizable());
    }

    public double height() {
        return read(() -> ((Stage) scope().getScene().getWindow()).getHeight());
    }

    public RuleReviewDialogPOM setHeight(double height) {
        interact(() -> ((Stage) scope().getScene().getWindow()).setHeight(height));
        return this;
    }

    public boolean onlyFillMissing() {
        return read(() -> typed("#onlyFillMissingRules", CheckBox.class).isSelected());
    }

    public RuleReviewDialogPOM setOnlyFillMissing(boolean selected) {
        fxRobot().interact(() -> typed("#onlyFillMissingRules", CheckBox.class).setSelected(selected));
        return this;
    }

    public SelectionMode selectionMode() {
        return read(() -> reviewTable().getSelectionModel().getSelectionMode());
    }

    public List<String> columnHeadings() {
        return read(() -> reviewTable().getColumns().stream().map(TableColumn::getText).toList());
    }

    public ColumnOrder captureColumnOrder() {
        return read(() -> new ColumnOrder(List.copyOf(reviewTable().getColumns())));
    }

    public RuleReviewDialogPOM restoreColumnOrder(ColumnOrder order) {
        interact(() -> reviewTable().getColumns().setAll(order.columns));
        return this;
    }

    public double selectionColumnWidth() {
        return read(() -> reviewTable().getColumns().getFirst().getPrefWidth());
    }

    public List<String> columnMenuItems() {
        return read(() -> typed("#ruleReviewColumnMenuButton", javafx.scene.control.MenuButton.class)
                .getItems().stream().map(item -> item.getText()).toList());
    }

    public boolean isColumnMenuOnLastColumn() {
        return read(() -> reviewTable().getColumns().getLast().getGraphic()
                == typed("#ruleReviewColumnMenuButton", javafx.scene.control.MenuButton.class));
    }

    public int columnMenuItemCount() {
        return read(() -> typed("#ruleReviewColumnMenuButton", javafx.scene.control.MenuButton.class)
                .getItems().size());
    }

    public boolean isColumnVisible(String heading) {
        return read(() -> column(heading).isVisible());
    }

    public RuleReviewDialogPOM setColumnMenuItemSelected(String heading, boolean selected) {
        interact(() -> {
            CheckMenuItem item = typed("#ruleReviewColumnMenuButton", javafx.scene.control.MenuButton.class)
                    .getItems().stream()
                    .filter(CheckMenuItem.class::isInstance)
                    .map(CheckMenuItem.class::cast)
                    .filter(candidate -> heading.equals(candidate.getText()))
                    .findFirst()
                    .orElseThrow(() -> new ElementNotFoundException("Review column menu item not found: " + heading));
            item.setSelected(selected);
        });
        return this;
    }

    public RuleReviewDialogPOM moveColumn(String heading, int index) {
        interact(() -> {
            TableColumn<TransactionRulePreview, ?> column = column(heading);
            reviewTable().getColumns().remove(column);
            reviewTable().getColumns().add(index, column);
        });
        return this;
    }

    public Object cellValue(Long transactionId, String heading) {
        return read(() -> column(heading).getCellObservableValue(preview(transactionId)).getValue());
    }

    public String cellText(Long transactionId, String heading) {
        TableCell<?, ?> cell = cellFor(transactionId, heading);
        return read(cell::getText);
    }

    public Pos cellAlignment(Long transactionId, String heading) {
        return read(() -> cellFor(transactionId, heading).getAlignment());
    }

    public Long proposedCategoryId(Long transactionId) {
        return read(() -> preview(transactionId).proposedCategoryId());
    }

    public boolean isTransactionSelected(Long transactionId) {
        return read(() -> selectedProperty(transactionId).get());
    }

    public RuleReviewDialogPOM setTransactionSelected(Long transactionId, boolean selected) {
        fxRobot().interact(() -> selectedProperty(transactionId).set(selected));
        return this;
    }

    public String selectAllTooltip() {
        return read(() -> typed("#ruleReviewSelectAllCheckbox", CheckBox.class).getTooltip().getText());
    }

    public boolean isSelectAllSelected() {
        return read(() -> typed("#ruleReviewSelectAllCheckbox", CheckBox.class).isSelected());
    }

    public boolean isSelectAllIndeterminate() {
        return read(() -> typed("#ruleReviewSelectAllCheckbox", CheckBox.class).isIndeterminate());
    }

    public RuleReviewDialogPOM toggleSelectAll() {
        fxRobot().interact(() -> typed("#ruleReviewSelectAllCheckbox", CheckBox.class).fire());
        return this;
    }

    public boolean isApplyDisabled() {
        return read(() -> button("#applyReviewedRulesButton").isDisabled());
    }

    public boolean areActionButtonsVisibleWithinDialog() {
        return read(() -> {
            Node dialogPane = scope().lookup(".dialog-pane");
            if (dialogPane == null) return false;
            Bounds dialogBounds = dialogPane.localToScene(dialogPane.getBoundsInLocal());
            return List.of(button("#applyReviewedRulesButton"), button("#cancelRuleReviewButton")).stream()
                    .allMatch(action -> action.isVisible()
                            && action.localToScene(action.getBoundsInLocal()).getMinY() >= dialogBounds.getMinY()
                            && action.localToScene(action.getBoundsInLocal()).getMaxY() <= dialogBounds.getMaxY());
        });
    }

    public List<String> selectionActions(Long transactionId) {
        return read(() -> {
            ContextMenu menu = rowFor(transactionId).getContextMenu();
            return menu == null ? List.of() : menu.getItems().stream().map(item -> item.getText()).toList();
        });
    }

    public List<Long> proposedLabelIds(Long transactionId) {
        return read(() -> List.copyOf(preview(transactionId).proposedLabelIds()));
    }

    public RuleReviewDialogPOM fireSelectionAction(Long transactionId, String actionText) {
        interact(() -> {
            ContextMenu menu = rowFor(transactionId).getContextMenu();
            if (menu == null) throw new ElementNotFoundException("Review row has no selection menu");
            menu.getItems().stream()
                    .filter(item -> actionText.equals(item.getText()))
                    .findFirst()
                    .orElseThrow(() -> new ElementNotFoundException("Selection action not found: " + actionText))
                    .fire();
        });
        return this;
    }

    public RuleReviewDialogPOM selectRows(Long... transactionIds) {
        interact(() -> {
            var selection = reviewTable().getSelectionModel();
            selection.clearSelection();
            for (Long transactionId : transactionIds) selection.select(reviewTable().getItems().indexOf(preview(transactionId)));
        });
        return this;
    }

    public RuleReviewDialogPOM selectRow(Long transactionId) {
        interact(() -> reviewTable().getSelectionModel().clearAndSelect(
                reviewTable().getItems().indexOf(preview(transactionId))));
        return this;
    }

    public RuleReviewDialogPOM apply() {
        fxRobot().interact(() -> button("#applyReviewedRulesButton").fire());
        return this;
    }

    public static final class ColumnOrder {
        private final List<TableColumn<TransactionRulePreview, ?>> columns;

        private ColumnOrder(List<TableColumn<TransactionRulePreview, ?>> columns) {
            this.columns = columns;
        }
    }

    public boolean isEmptyResultVisible() {
        return read(() -> typed("#ruleReviewEmptyResult", Label.class).isVisible());
    }

    public boolean usesScrollableContent() {
        return read(() -> scope().lookup(".dialog-pane") instanceof javafx.scene.control.DialogPane pane
                && pane.getContent() instanceof javafx.scene.control.ScrollPane);
    }

    public boolean isSelectionColumnHeadingBlank() {
        return read(() -> reviewTable().getColumns().getFirst().getText().isBlank());
    }

    public void cancel() {
        fxRobot().interact(() -> button("#cancelRuleReviewButton").fire());
    }

    private TableView<TransactionRulePreview> reviewTable() {
        return typed("#ruleReviewTable", TableView.class);
    }

    private TransactionRulePreview preview(Long transactionId) {
        return reviewTable().getItems().stream()
                .filter(row -> transactionId.equals(row.transactionId()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Review row not found: " + transactionId));
    }

    private TableColumn<TransactionRulePreview, ?> column(String heading) {
        return reviewTable().getColumns().stream()
                .filter(candidate -> heading.equals(candidate.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Review column not found: " + heading));
    }

    private TableCell<?, ?> cellFor(Long transactionId, String heading) {
        TransactionRulePreview item = preview(transactionId);
        TableColumn<TransactionRulePreview, ?> column = column(heading);
        reviewTable().scrollTo(item);
        waitFor(() -> reviewTable().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(TableCell.class::cast)
                .anyMatch(cell -> !cell.isEmpty() && cell.getTableColumn() == column
                        && cell.getTableRow() != null && cell.getTableRow().getItem() == item));
        return read(() -> reviewTable().lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(TableCell.class::cast)
                .filter(cell -> !cell.isEmpty() && cell.getTableColumn() == column
                        && cell.getTableRow() != null && cell.getTableRow().getItem() == item)
                .findFirst().orElseThrow());
    }

    private TableRow<TransactionRulePreview> rowFor(Long transactionId) {
        TransactionRulePreview item = preview(transactionId);
        reviewTable().scrollTo(item);
        waitFor(() -> reviewTable().lookupAll(".table-row-cell").stream()
                .filter(TableRow.class::isInstance)
                .map(row -> (TableRow<?>) row)
                .anyMatch(row -> !row.isEmpty() && row.getItem() == item));
        @SuppressWarnings("unchecked")
        TableRow<TransactionRulePreview> row = (TableRow<TransactionRulePreview>) reviewTable()
                .lookupAll(".table-row-cell").stream()
                .filter(TableRow.class::isInstance)
                .map(candidate -> (TableRow<?>) candidate)
                .filter(candidate -> !candidate.isEmpty() && candidate.getItem() == item)
                .findFirst().orElseThrow();
        return row;
    }

    private javafx.beans.property.BooleanProperty selectedProperty(Long transactionId) {
        TransactionRulePreview item = preview(transactionId);
        return (javafx.beans.property.BooleanProperty) reviewTable().getColumns().getFirst()
                .getCellObservableValue(item);
    }
}
