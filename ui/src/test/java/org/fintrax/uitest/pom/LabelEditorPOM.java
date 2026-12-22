package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.TextField;
import javafx.scene.paint.Color;
import org.testfx.api.FxRobot;

/** Typed POM for creating or editing a classification label. */
public class LabelEditorPOM extends EditorDialogPOM {

    public LabelEditorPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    /** Sets the label name. */
    public LabelEditorPOM setName(String name) {
        interact(() -> typed("#labelNameField", TextField.class).setText(name));
        return this;
    }

    /** Sets the label comment. */
    public LabelEditorPOM setComment(String comment) {
        interact(() -> typed("#labelCommentField", TextField.class).setText(comment));
        return this;
    }

    /** Sets the label color. */
    public LabelEditorPOM setColor(Color color) {
        interact(() -> typed("#labelColorPicker", ColorPicker.class).setValue(color));
        return this;
    }

    /** Saves the label and waits for its dialog to close. */
    public LabelEditorPOM save() {
        saveAndWait("#labelSaveButton");
        return this;
    }
}
