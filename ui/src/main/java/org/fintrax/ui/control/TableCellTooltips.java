package org.fintrax.ui.control;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.util.Callback;
import javafx.util.Duration;

import java.util.List;

/**
 * Shows a tooltip with the cell's full text when the mouse hovers a truncated
 * table cell. Cells clip their content with ellipsis, so the tooltip makes long
 * values readable.
 *
 * <p>The tooltip appears on hover for truncated content. A popup therefore never
 * exists before or during a click on a cell, which keeps clicks on table cells reliable.</p>
 */
public final class TableCellTooltips {
    private static final Text TEXT_MEASURER = new Text();
    // Matches the standard JavaFX Tooltip default show delay.
    private static final Duration DWELL_TIME = Duration.millis(1000);
    private static final String DWELL_KEY = "fintrax.tableCellTooltipDwell";

    private TableCellTooltips() {}

    /** Wraps the cell factory of every current column of the table. */
    public static <S> void install(TableView<S> table) {
        HoverTooltips.attach(table, null);
        for (TableColumn<S, ?> column : List.copyOf(table.getColumns())) {
            installOn(column);
        }
    }

    private static <S, T> void installOn(TableColumn<S, T> column) {
        Callback<TableColumn<S, T>, TableCell<S, T>> previous = column.getCellFactory();
        column.setCellFactory(col -> {
            TableCell<S, T> cell = previous == null ? defaultCell() : previous.call(col);
            cell.addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, event -> {
                if (isInteractiveTarget(cell, event.getTarget())) {
                    clearTooltip(cell);
                } else if (cell.getTooltip() == null && !cell.getProperties().containsKey(DWELL_KEY)) {
                    startDwell(cell);
                }
            });
            cell.addEventFilter(MouseEvent.MOUSE_EXITED_TARGET,
                    event -> clearTooltipWhenPointerLeavesCell(cell, event));
            cell.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> clearTooltip(cell));
            return cell;
        });
    }

    private static <S, T> TableCell<S, T> defaultCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(item.toString());
                    setGraphic(null);
                }
            }
        };
    }

    private static void startDwell(TableCell<?, ?> cell) {
        PauseTransition dwell = new PauseTransition(DWELL_TIME);
        dwell.setOnFinished(event -> refresh(cell));
        dwell.play();
        cell.getProperties().put(DWELL_KEY, dwell);
    }

    private static void clearTooltip(TableCell<?, ?> cell) {
        Object dwell = cell.getProperties().remove(DWELL_KEY);
        if (dwell instanceof PauseTransition pending) {
            pending.stop();
        }
        Tooltip tooltip = cell.getTooltip();
        if (tooltip != null) {
            tooltip.hide();
            cell.setTooltip(null);
        }
    }

    private static void clearTooltipWhenPointerLeavesCell(TableCell<?, ?> cell, MouseEvent event) {
        Point2D pointer = cell.screenToLocal(event.getScreenX(), event.getScreenY());
        if (pointer == null || !cell.contains(pointer.getX(), pointer.getY())) {
            clearTooltip(cell);
        }
    }

    private static boolean isInteractiveTarget(TableCell<?, ?> cell, Object target) {
        if (!(target instanceof Node node)) return false;
        while (node != null && node != cell) {
            if (node instanceof ButtonBase) return true;
            node = node.getParent();
        }
        return false;
    }

    private static void refresh(TableCell<?, ?> cell) {
        cell.getProperties().remove(DWELL_KEY);
        String text = cell.getText();
        boolean truncated;
        if (text != null && !text.isBlank()) {
            truncated = isTextTruncated(cell, text);
        } else if (cell.getItem() != null) {
            text = cell.getItem().toString();
            truncated = LabelChipFactory.isTruncated(cell.getGraphic());
        } else {
            truncated = false;
        }
        if (!truncated || text == null || text.isBlank()) {
            cell.setTooltip(null);
            return;
        }
        Tooltip tooltip = cell.getTooltip();
        if (tooltip == null) {
            tooltip = HoverTooltips.create(text);
            // Let a click that dismisses the visible tooltip still reach the cell.
            tooltip.setConsumeAutoHidingEvents(false);
            clearHiddenTooltip(cell, tooltip);
            HoverTooltips.attach(cell, tooltip);
            cell.setTooltip(tooltip);
        } else {
            tooltip.setText(text);
        }
        show(cell);
    }

    private static void clearHiddenTooltip(TableCell<?, ?> cell, Tooltip tooltip) {
        tooltip.showingProperty().addListener((observable, wasShowing, isShowing) -> {
            boolean becameHidden = Boolean.TRUE.equals(wasShowing) && !Boolean.TRUE.equals(isShowing);
            if (becameHidden && cell.getTooltip() == tooltip) {
                cell.getProperties().remove(DWELL_KEY);
                cell.setTooltip(null);
            }
        });
    }

    private static void show(TableCell<?, ?> cell) {
        Tooltip tooltip = cell.getTooltip();
        if (tooltip == null) return;
        double x = cell.getWidth() / 2;
        double y = cell.getHeight() / 2;
        Point2D screen = cell.localToScreen(x, y);
        if (screen == null) return;
        tooltip.show(cell, screen.getX(), screen.getY());
    }

    private static boolean isTextTruncated(TableCell<?, ?> cell, String text) {
        TEXT_MEASURER.setText(text);
        TEXT_MEASURER.setFont(cell.getFont());
        double textWidth = TEXT_MEASURER.getLayoutBounds().getWidth();
        Insets padding = cell.getPadding();
        Insets borderInsets = cell.getBorder() == null ? Insets.EMPTY : cell.getBorder().getInsets();
        double availableWidth = cell.getWidth() - padding.getLeft() - padding.getRight()
                - Math.max(0, borderInsets.getLeft()) - Math.max(0, borderInsets.getRight());
        return availableWidth > 0 && textWidth > availableWidth;
    }
}
