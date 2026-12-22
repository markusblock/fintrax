package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import org.testfx.api.FxRobot;

abstract class EditorDialogPOM extends ViewPOM {

    EditorDialogPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    protected void saveAndWait(String saveButtonId) {
        interact(() -> button(saveButtonId).fire());
        waitFor(() -> read(() -> scope().getScene() == null
                || !scope().getScene().getWindow().isShowing()));
    }
}
