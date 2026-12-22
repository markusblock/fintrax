package org.fintrax.uitest.pom;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Window;
import org.testfx.api.FxRobot;

import java.util.ArrayList;
import java.util.List;

/**
 * Typed control POM for {@code SearchableDropdownPicker}'s popup content
 * ({@code #searchableDropdownPicker}), shared by filter-panel pickers and
 * table-cell assignment pickers.
 */
public class DropdownPickerPOM extends AbstractPOM {

    private final Parent scopeRoot;

    public DropdownPickerPOM(Parent scopeRoot, FxRobot fxRobot) {
        super(scopeRoot, fxRobot);
        this.scopeRoot = scopeRoot;
    }

    /** Returns whether the picker popup content is present. */
    public boolean isOpen() {
        return read(() -> find("#searchableDropdownPicker") != null);
    }

    /** Waits for the picker popup to appear. */
    public DropdownPickerPOM waitUntilOpen() {
        waitFor(() -> find("#searchableDropdownPicker") != null);
        return this;
    }

    /** Waits for the picker popup to close. */
    public DropdownPickerPOM waitUntilClosed() {
        waitFor(() -> find("#pickerSearch") == null);
        return this;
    }

    /** Sets the picker search text. */
    public DropdownPickerPOM setSearchText(String text) {
        interact(() -> pickerNode("#pickerSearch", TextField.class).setText(text));
        return this;
    }

    /** Returns the picker search text. */
    public String getSearchText() {
        return read(() -> pickerNode("#pickerSearch", TextField.class).getText());
    }

    /** Returns the displayed option texts currently rendered by the picker. */
    public List<String> optionTexts() {
        return read(this::renderedOptionTexts);
    }

    /** Waits until at least one option is rendered. */
    public DropdownPickerPOM waitForOptions() {
        waitFor(() -> !renderedOptionTexts().isEmpty());
        return this;
    }

    /** Waits until the picker renders exactly the given number of options. */
    public DropdownPickerPOM waitForOptionCount(int expected) {
        waitFor(() -> {
            ListView<?> list = pickerNode("#pickerList", ListView.class);
            return list.getItems().size() == expected && renderedOptionTexts().size() >= expected;
        });
        return this;
    }

    /** Returns the display text of the currently selected option, or {@code null}. */
    public String selectedOptionText() {
        return read(() -> {
            ListView<?> list = pickerNode("#pickerList", ListView.class);
            Object selected = list.getSelectionModel().getSelectedItem();
            if (selected == null) return null;
            return list.lookupAll(".list-cell").stream()
                    .filter(ListCell.class::isInstance)
                    .map(node -> (ListCell<?>) node)
                    .filter(cell -> !cell.isEmpty() && cell.getItem() == selected)
                    .map(DropdownPickerPOM::optionDisplayText)
                    .findFirst()
                    .orElse(null);
        });
    }

    /** Returns the selected option index in the picker list, or -1. */
    public int selectedOptionIndex() {
        return read(() -> pickerNode("#pickerList", ListView.class)
                .getSelectionModel().getSelectedIndex());
    }

    public boolean isSelectedOption(Object option) {
        return read(() -> java.util.Objects.equals(
                pickerNode("#pickerList", ListView.class).getSelectionModel().getSelectedItem(), option));
    }

    /** Returns the picker list item count. */
    public int optionCount() {
        return read(() -> pickerNode("#pickerList", ListView.class).getItems().size());
    }

    public String saveButtonText() {
        return read(() -> pickerNode("#pickerSave", Button.class).getText());
    }

    public String deselectAllButtonText() {
        return read(() -> pickerNode("#pickerDeselectAll", Button.class).getText());
    }

    public boolean isDeselectAllDisabled() {
        return read(() -> pickerNode("#pickerDeselectAll", Button.class).isDisabled());
    }

    public boolean isClearButtonVisible() {
        return read(() -> pickerNode("#pickerClear", Button.class).isVisible());
    }

    public boolean hasCreateAction() {
        return read(() -> find("#pickerCreateButton") != null);
    }

    public boolean isCreateActionVisible() {
        return read(() -> find("#pickerCreateButton") instanceof Button button && button.isVisible());
    }

    public DropdownPickerPOM waitForCreateAction() {
        waitFor(this::isCreateActionVisible);
        return this;
    }

    /** Selects a named option, focuses its list, and sends Space to toggle it. */
    public DropdownPickerPOM toggleOptionWithSpace(String optionName) {
        interact(() -> {
            ListView<?> list = pickerNode("#pickerList", ListView.class);
            int index = list.getItems().isEmpty() ? -1 : list.lookupAll(".list-cell").stream()
                    .filter(ListCell.class::isInstance)
                    .map(ListCell.class::cast)
                    .filter(cell -> !cell.isEmpty() && optionName.equals(optionDisplayText(cell)))
                    .mapToInt(ListCell::getIndex)
                    .findFirst().orElse(-1);
            if (index < 0) throw new ElementNotFoundException("Picker option not found: " + optionName);
            list.getSelectionModel().select(index);
            list.requestFocus();
            Event.fireEvent(list, keyEvent(KeyCode.SPACE));
        });
        return this;
    }

    /** Returns whether a checkbox option matching the name is currently checked. */
    public boolean isOptionChecked(String optionName) {
        return read(() -> {
            CheckBox checkBox = checkBoxFor(optionName);
            return checkBox != null && checkBox.isSelected();
        });
    }

    /** Checks or unchecks a multiple-selection option, firing the checkbox action when state changes. */
    public DropdownPickerPOM setOptionChecked(String optionName, boolean checked) {
        if (read(() -> checkBoxFor(optionName) != null)) {
            setRenderedOptionChecked(optionName, checked);
            return this;
        }
        setSearchText(optionName);
        waitForOptions();
        setRenderedOptionChecked(optionName, checked);
        return this;
    }

    private void setRenderedOptionChecked(String optionName, boolean checked) {
        interact(() -> {
            CheckBox checkBox = checkBoxFor(optionName);
            if (checkBox == null) throw new ElementNotFoundException("Picker option not found: " + optionName);
            if (checkBox.isSelected() != checked) checkBox.fire();
        });
    }

    /** Sends a key press to the picker search field. */
    public DropdownPickerPOM pressKeyOnSearch(KeyCode key) {
        interact(() -> Event.fireEvent(pickerNode("#pickerSearch", TextField.class), keyEvent(key)));
        return this;
    }

    /** Sends a key press to the picker option list. */
    public DropdownPickerPOM pressKeyOnList(KeyCode key) {
        interact(() -> Event.fireEvent(pickerNode("#pickerList", ListView.class), keyEvent(key)));
        return this;
    }

    /** Fires the picker save/select button (multiple selection). */
    public DropdownPickerPOM save() {
        interact(() -> pickerNode("#pickerSave", Button.class).fire());
        waitUntilClosed();
        return this;
    }

    /** Fires the picker clear button (single selection with current value). */
    public DropdownPickerPOM clear() {
        interact(() -> pickerNode("#pickerClear", Button.class).fire());
        return this;
    }

    /** Fires the picker deselect-all button (multiple selection). */
    public DropdownPickerPOM deselectAll() {
        interact(() -> pickerNode("#pickerDeselectAll", Button.class).fire());
        return this;
    }

    /** Fires the picker create button. */
    public DropdownPickerPOM create() {
        interact(() -> pickerNode("#pickerCreateButton", Button.class).fire());
        return this;
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private List<String> renderedOptionTexts() {
        ListView<?> list = pickerNode("#pickerList", ListView.class);
        List<String> texts = new ArrayList<>();
        for (Node node : list.lookupAll(".list-cell")) {
            if (!(node instanceof ListCell<?> cell) || cell.isEmpty()) continue;
            String text = optionDisplayText(cell);
            if (text != null) texts.add(text);
        }
        return texts;
    }

    private static String optionDisplayText(ListCell<?> cell) {
        if (!(cell.getGraphic() instanceof HBox row)) return cell.getText();
        Label display = null;
        for (Node child : row.getChildren()) {
            if (child instanceof Label label) display = label;
        }
        return display == null ? null : display.getText();
    }

    private CheckBox checkBoxFor(String optionName) {
        ListView<?> list = pickerNode("#pickerList", ListView.class);
        for (Node node : list.lookupAll(".list-cell")) {
            if (!(node instanceof ListCell<?> cell) || cell.isEmpty()) continue;
            String display = optionDisplayText(cell);
            if (display == null || !display.equals(optionName)) continue;
            if (cell.getGraphic() instanceof HBox row) {
                for (Node child : row.getChildren()) {
                    if (child instanceof CheckBox checkBox) return checkBox;
                }
            }
        }
        return null;
    }

    private <T extends Node> T pickerNode(String selector, Class<T> type) {
        Node node = find(selector);
        if (node == null) throw new ElementNotFoundException("Picker node not found: " + selector);
        if (!type.isInstance(node))
            throw new IllegalStateException(selector + " resolved as " + node.getClass().getSimpleName());
        return type.cast(node);
    }

    private Node find(String selector) {
        Node node = scopeRoot.lookup(selector);
        if (node != null) return node;
        for (Window window : Window.getWindows()) {
            if (window.getScene() == null || window.getScene().getRoot() == null) continue;
            node = window.getScene().getRoot().lookup(selector);
            if (node != null) return node;
        }
        return null;
    }

    private static KeyEvent keyEvent(KeyCode keyCode) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", keyCode,
                false, false, false, false);
    }
}
