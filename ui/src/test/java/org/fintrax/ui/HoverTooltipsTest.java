package org.fintrax.ui;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.fintrax.ui.control.HoverTooltips;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoverTooltipsTest extends AbstractUITest {
    private Button button;

    @Override
    public void start(Stage stage) {
        button = new Button("Hover");
        Parent root = new BorderPane(new HBox(8, button));
        stage.setScene(createTestScene(root));
        stage.show();
    }

    @Test
    void movingPointerFivePixelsClosesStandardTooltip() {
        Tooltip tooltip = HoverTooltips.create("Help");
        interact(() -> {
            HoverTooltips.attach(button, tooltip);
            button.setTooltip(tooltip);
        });
        WaitForAsyncUtils.waitForFxEvents();
        Point2D start = buttonCenter();
        fireMouseMoved(button, start.getX(), start.getY());
        interact(() -> tooltip.show(button, start.getX() + 10, start.getY() + 7));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(tooltip.isShowing());

        fireMouseMoved(button, start.getX(), start.getY() + 4);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(tooltip.isShowing(), "movement below threshold should keep tooltip open");

        fireMouseMoved(button, start.getX(), start.getY() - 5);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(tooltip.isShowing(), "5px vertical movement should close tooltip");
    }

    @Test
    void movingPointerInsideTooltipPopupClosesTooltip() {
        Tooltip tooltip = HoverTooltips.create("Help");
        interact(() -> {
            HoverTooltips.attach(button, tooltip);
            button.setTooltip(tooltip);
        });
        WaitForAsyncUtils.waitForFxEvents();
        Point2D start = buttonCenter();
        fireMouseMoved(button, start.getX(), start.getY());
        interact(() -> tooltip.show(button, start.getX(), start.getY()));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(tooltip.isShowing());

        Node popupRoot = tooltip.getScene().getRoot();
        fireMouseMoved(popupRoot, start.getX() + 5, start.getY());
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(tooltip.isShowing(), "movement inside tooltip popup should close tooltip");
    }

    private Point2D buttonCenter() {
        Point2D center = button.localToScreen(
                button.getBoundsInLocal().getWidth() / 2,
                button.getBoundsInLocal().getHeight() / 2);
        assertNotNull(center);
        return center;
    }

    private void fireMouseMoved(Node target, double screenX, double screenY) {
        Point2D local = target.screenToLocal(screenX, screenY);
        double localX = local == null ? 0 : local.getX();
        double localY = local == null ? 0 : local.getY();
        MouseEvent moved = new MouseEvent(MouseEvent.MOUSE_MOVED,
                localX, localY, screenX, screenY, MouseButton.NONE, 0,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(target, localX, localY));
        interact(() -> Event.fireEvent(target, moved));
    }
}
