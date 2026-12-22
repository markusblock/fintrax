package org.fintrax.uitest.pom;

import javafx.scene.Parent;

abstract class EditorDialogPOM extends ViewPOM {

    EditorDialogPOM(Parent dialogRoot) {
        super(dialogRoot);
    }

    protected void saveAndWait(String saveButtonId) {
        interact(() -> button(saveButtonId).fire());
        waitFor(() -> read(() -> scope().getScene() == null
                || !scope().getScene().getWindow().isShowing()));
    }
}
