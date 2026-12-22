package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import org.fintrax.ui.control.HoverTooltips;
import org.testfx.api.FxRobot;

/** POM for the standalone hover-tooltip test scene. */
public final class TooltipScenePOM extends ViewPOM {
    private final Button button;

    public TooltipScenePOM(Parent sceneRoot, FxRobot fxRobot, Button button) {
        super(sceneRoot, fxRobot);
        this.button = button;
    }

    public Tooltip attachTooltip(String text) {
        return read(() -> {
            Tooltip tooltip = HoverTooltips.create(text);
            HoverTooltips.attach(button, tooltip);
            button.setTooltip(tooltip);
            return tooltip;
        });
    }

    public Point2D buttonCenterOnScreen() {
        Point2D center = read(() -> button.localToScreen(
                button.getBoundsInLocal().getWidth() / 2,
                button.getBoundsInLocal().getHeight() / 2));
        if (center == null) throw new IllegalStateException("Tooltip button is not attached to a showing scene");
        return center;
    }

    public void showTooltipAt(Tooltip tooltip, double screenX, double screenY) {
        fxRobot().interact(() -> tooltip.show(button, screenX, screenY));
    }

    public boolean isTooltipShowing(Tooltip tooltip) {
        return read(tooltip::isShowing);
    }

    public void movePointerToScreenPoint(Node target, double screenX, double screenY) {
        Point2D local = read(() -> target.screenToLocal(screenX, screenY));
        double localX = local == null ? 0 : local.getX();
        double localY = local == null ? 0 : local.getY();
        MouseEvent moved = new MouseEvent(MouseEvent.MOUSE_MOVED,
                localX, localY, screenX, screenY, MouseButton.NONE, 0,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(target, localX, localY));
        fxRobot().interact(() -> Event.fireEvent(target, moved));
    }

    public void movePointerOverButton(double screenX, double screenY) {
        movePointerToScreenPoint(button, screenX, screenY);
    }

    public void movePointerInsideTooltip(Tooltip tooltip, double screenX, double screenY) {
        Node popupRoot = read(() -> tooltip.getScene().getRoot());
        movePointerToScreenPoint(popupRoot, screenX, screenY);
    }
}
