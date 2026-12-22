package org.fintrax.ui;

import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.fintrax.uitest.pom.TooltipScenePOM;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoverTooltipsTest extends AbstractUITest {
    private TooltipScenePOM view;

    @Override
    public void start(Stage stage) {
        Button button = new Button("Hover");
        Parent root = new BorderPane(new HBox(8, button));
        view = new TooltipScenePOM(root, this, button);
        stage.setScene(createTestScene(root));
        stage.show();
    }

    @Test
    void movingPointerFivePixelsClosesStandardTooltip() {
        Tooltip tooltip = view.attachTooltip("Help");
        WaitForAsyncUtils.waitForFxEvents();
        Point2D start = view.buttonCenterOnScreen();
        view.movePointerOverButton(start.getX(), start.getY());
        view.showTooltipAt(tooltip, start.getX() + 10, start.getY() + 7);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(view.isTooltipShowing(tooltip));

        view.movePointerOverButton(start.getX(), start.getY() + 4);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(view.isTooltipShowing(tooltip), "movement below threshold should keep tooltip open");

        view.movePointerOverButton(start.getX(), start.getY() - 5);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(view.isTooltipShowing(tooltip), "5px vertical movement should close tooltip");
    }

    @Test
    void movingPointerInsideTooltipPopupClosesTooltip() {
        Tooltip tooltip = view.attachTooltip("Help");
        WaitForAsyncUtils.waitForFxEvents();
        Point2D start = view.buttonCenterOnScreen();
        view.movePointerOverButton(start.getX(), start.getY());
        view.showTooltipAt(tooltip, start.getX(), start.getY());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(view.isTooltipShowing(tooltip));

        view.movePointerInsideTooltip(tooltip, start.getX() + 5, start.getY());
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(view.isTooltipShowing(tooltip), "movement inside tooltip popup should close tooltip");
    }
}
