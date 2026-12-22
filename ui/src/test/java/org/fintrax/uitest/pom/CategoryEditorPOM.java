package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import org.testfx.api.FxRobot;
import javafx.scene.control.ComboBox;

import java.util.List;

/** Typed POM for editing a classification category. */
public class CategoryEditorPOM extends EditorDialogPOM {

    public CategoryEditorPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    /** Returns available parent labels in display order. */
    public List<String> parentChoices() {
        return read(() -> displayValues(parentSelector()));
    }

    /** Selects a parent by its displayed label. */
    public CategoryEditorPOM selectParent(String displayName) {
        int index = parentChoices().indexOf(displayName);
        if (index < 0) throw new ElementNotFoundException("Category parent choice not found: " + displayName);
        interact(() -> parentSelector().getSelectionModel().select(index));
        return this;
    }

    private ComboBox<?> parentSelector() {
        return (ComboBox<?>) lookup("#parentCategoryCombo");
    }

    private static <T> List<String> displayValues(ComboBox<T> selector) {
        return selector.getItems().stream().map(selector.getConverter()::toString).toList();
    }

    /** Saves the category and waits for its dialog to close. */
    public CategoryEditorPOM save() {
        saveAndWait("#saveButton");
        return this;
    }
}
