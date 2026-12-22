package org.fintrax.ui;

import javafx.beans.binding.Bindings;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.ActivityAction;
import org.fintrax.model.ActivityLog;
import org.fintrax.model.EntityType;
import org.fintrax.model.Label;
import org.fintrax.ui.control.LabelChipFactory;
import org.fintrax.ui.control.TableCellTooltips;
import org.fintrax.uitest.pom.ActivityLogTablePOM;
import org.fintrax.uitest.pom.ActivityLogViewPOM;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TableCellTooltipsTest extends AbstractUITest {
    private static final LocalDateTime TIMESTAMP = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
    private static final String LONG_DESCRIPTION = "Long activity description ".repeat(20).strip();

    private Parent root;
    private ActivityLogViewPOM view;

    @Override
    public void start(Stage stage) throws Exception {
        view = showView(stage, "activityLog", (viewRoot, reloader) ->
                new ActivityLogViewPOM(viewRoot, this, reloader));
        root = initialRoot();
    }

    @Test
    void hoveringTruncatedCellShowsFullTextTooltip() throws TimeoutException {
        ActivityLogTablePOM table = view.table();
        table.setItems(List.of(ActivityLog.builder().timestamp(TIMESTAMP).action(ActivityAction.CREATE)
                .entityType(EntityType.ACCOUNT).entityId(1L).description(LONG_DESCRIPTION).build()));
        WaitForAsyncUtils.waitForFxEvents();

        assertNull(table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID));

        javafx.scene.Node descriptionText = table.textNodeForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID);
        assertNotNull(descriptionText);
        fireMouseEnteredTarget(descriptionText);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID) != null);
        assertEquals(LONG_DESCRIPTION,
                table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID).getText());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID).isShowing());
    }

    @Test
    void movingPointerFivePixelsClosesTableCellTooltip() throws TimeoutException {
        ActivityLogTablePOM table = view.table();
        table.setItems(List.of(ActivityLog.builder().timestamp(TIMESTAMP).action(ActivityAction.CREATE)
                .entityType(EntityType.ACCOUNT).entityId(1L).description(LONG_DESCRIPTION).build()));
        WaitForAsyncUtils.waitForFxEvents();

        javafx.scene.Node descriptionText = table.textNodeForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID);
        assertNotNull(descriptionText);
        Point2D start = descriptionText.localToScreen(
                descriptionText.getBoundsInLocal().getWidth() / 2,
                descriptionText.getBoundsInLocal().getHeight() / 2);
        assertNotNull(start);
        fireMouseMoved(descriptionText, start.getX(), start.getY());
        fireMouseEnteredTarget(descriptionText);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID) != null);
        var tooltip = table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, tooltip::isShowing);

        // Dispatch movement through the root; child-target events invoke JavaFX's own hover-exit handling.
        fireMouseMoved(root, start.getX() + 4, start.getY());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(tooltip.isShowing(), "movement below threshold should keep tooltip open");

        fireMouseMoved(root, start.getX() + 5, start.getY());
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(tooltip.isShowing(), "5px horizontal movement should close tooltip");
        assertNull(table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID));
    }

    @Test
    void movingPointerFivePixelsVerticallyClosesTableCellTooltip() throws TimeoutException {
        ActivityLogTablePOM table = view.table();
        table.setItems(List.of(ActivityLog.builder().timestamp(TIMESTAMP).action(ActivityAction.CREATE)
                .entityType(EntityType.ACCOUNT).entityId(1L).description(LONG_DESCRIPTION).build()));
        WaitForAsyncUtils.waitForFxEvents();

        javafx.scene.Node descriptionText = table.textNodeForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID);
        assertNotNull(descriptionText);
        Point2D start = descriptionText.localToScreen(
                descriptionText.getBoundsInLocal().getWidth() / 2,
                descriptionText.getBoundsInLocal().getHeight() / 2);
        assertNotNull(start);
        fireMouseMoved(descriptionText, start.getX(), start.getY());
        fireMouseEnteredTarget(descriptionText);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID) != null);
        var tooltip = table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, tooltip::isShowing);

        fireMouseMoved(root, start.getX(), start.getY() + 4);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(tooltip.isShowing(), "movement below threshold should keep tooltip open");

        fireMouseMoved(root, start.getX(), start.getY() + 5);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(tooltip.isShowing(), "5px vertical movement should close tooltip");
        assertNull(table.tooltipForItem(LONG_DESCRIPTION, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID));
    }

    @Test
    void hoveringFittingCellShowsNoTooltip() {
        ActivityLogTablePOM table = view.table();
        table.setItems(List.of(ActivityLog.builder().timestamp(TIMESTAMP).action(ActivityAction.CREATE)
                .entityType(EntityType.ACCOUNT).entityId(1L).description("short").build()));
        WaitForAsyncUtils.waitForFxEvents();

        TableCell<?, ?> timestampCell = table.cellForItem(TIMESTAMP, ActivityLogTablePOM.TIMESTAMP_COLUMN_ID);
        view.movePointerTo(timestampCell);
        view.pauseForMillis(600);
        WaitForAsyncUtils.waitForFxEvents();
        assertNull(timestampCell.getTooltip());
    }

    @Test
    void emptyTableCellHasNoTooltip() {
        ActivityLogTablePOM table = view.table();
        table.setItems(List.of(ActivityLog.builder().timestamp(TIMESTAMP).action(ActivityAction.CREATE)
                .entityType(EntityType.ACCOUNT).entityId(1L).description(LONG_DESCRIPTION).build()));
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(table.hasEmptyCellWithoutTooltip());
    }

    @Test
    void hoveringTruncatedLabelChipsShowsFullLabelTextTooltip() throws TimeoutException {
        TableView<String> table = new TableView<>();
        table.setPrefSize(400, 400);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        TableColumn<String, String> chipsColumn = new TableColumn<>("Labels");
        chipsColumn.setPrefWidth(120);
        chipsColumn.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue()));
        chipsColumn.setCellFactory(column -> new TableCell<>() {
            private final HBox chips = LabelChipFactory.createAll(List.of(
                    Label.builder().id(1L).name("Groceries and household supplies").color("#3B82F6").build(),
                    Label.builder().id(2L).name("Holidays and travel expenses").color("#22C55E").build(),
                    Label.builder().id(3L).name("Subscriptions and digital services").color("#EF4444").build()));
            private final HBox control = new HBox(4, chips, new Button("▾"));

            {
                HBox.setHgrow(chips, Priority.ALWAYS);
                control.prefWidthProperty().bind(Bindings.max(0, column.widthProperty().subtract(12)));
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : control);
            }
        });
        table.getColumns().add(chipsColumn);
        TableCellTooltips.install(table);
        String joinedLabels = "Groceries and household supplies, Holidays and travel expenses, "
                + "Subscriptions and digital services";
        view.onFxThread(() -> {
            table.getItems().add(joinedLabels);
            ((BorderPane) root).setCenter(table);
            BorderPane.setAlignment(table, Pos.CENTER);
        });
        WaitForAsyncUtils.waitForFxEvents();

        TableCell<?, ?> chipCell = cellWithItem(table, joinedLabels);
        view.onFxThread(() -> {
            ((BorderPane) root).applyCss();
            ((BorderPane) root).layout();
            table.applyCss();
            table.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(LabelChipFactory.isTruncated(chipCell.getGraphic()));
        assertNull(chipCell.getTooltip());

        javafx.scene.Node overflowLabel = chipCell.lookup(".label-chip-overflow");
        assertNotNull(overflowLabel);
        fireMouseEnteredTarget(overflowLabel);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chipCell.getTooltip() != null);
        assertNotNull(chipCell.getTooltip());
        assertEquals(joinedLabels, chipCell.getTooltip().getText());
    }

    private void fireMouseEnteredTarget(javafx.scene.Node target) {
        double localX = target.getBoundsInLocal().getWidth() / 2;
        double localY = target.getBoundsInLocal().getHeight() / 2;
        Point2D screenPoint = target.localToScreen(localX, localY);
        assertNotNull(screenPoint);
        MouseEvent entered = new MouseEvent(MouseEvent.MOUSE_ENTERED_TARGET,
                localX, localY, screenPoint.getX(), screenPoint.getY(), MouseButton.NONE, 0,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(target, localX, localY));
        view.onFxThread(() -> Event.fireEvent(target, entered));
    }

    private void fireMouseMoved(javafx.scene.Node target, double screenX, double screenY) {
        Point2D local = target.screenToLocal(screenX, screenY);
        double localX = local == null ? 0 : local.getX();
        double localY = local == null ? 0 : local.getY();
        MouseEvent moved = new MouseEvent(MouseEvent.MOUSE_MOVED,
                localX, localY, screenX, screenY, MouseButton.NONE, 0,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(target, localX, localY));
        view.onFxThread(() -> Event.fireEvent(target, moved));
    }

    private TableCell<?, ?> cellWithItem(TableView<?> table, Object item) {
        return table.lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance)
                .map(TableCell.class::cast)
                .filter(cell -> item.equals(cell.getItem()))
                .findFirst()
                .orElseThrow();
    }
}
