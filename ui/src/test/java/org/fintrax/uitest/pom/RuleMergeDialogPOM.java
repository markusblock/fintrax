package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.RadioButton;
import javafx.scene.control.CheckBox;
import javafx.stage.Window;
import org.testfx.api.FxRobot;

/** POM for selecting the destination and source cleanup policy when merging rules. */
public final class RuleMergeDialogPOM extends ViewPOM {
    public RuleMergeDialogPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    public static RuleMergeDialogPOM resolve(FxRobot fxRobot) {
        Parent root = readOnFx(() -> Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(java.util.Objects::nonNull)
                .map(javafx.scene.Scene::getRoot)
                .filter(Parent.class::isInstance)
                .map(Parent.class::cast)
                .filter(candidate -> candidate.lookup("#mergeRulesContinue") != null)
                .findFirst()
                .orElse(null));
        if (root == null) throw new ElementNotFoundException("Rule merge dialog is not open");
        return new RuleMergeDialogPOM(root, fxRobot);
    }

    public boolean isNewRuleDisabled() {
        return read(() -> typed("#mergeIntoNewRule", RadioButton.class).isDisabled());
    }

    public boolean isExistingRuleSelected() {
        return read(() -> typed("#mergeIntoExistingRule", RadioButton.class).isSelected());
    }

    public boolean isDeleteSourcesSelected() {
        return read(() -> typed("#deleteSourceRulesCheckBox", CheckBox.class).isSelected());
    }

    public RuleMergeDialogPOM setDeleteSourcesSelected(boolean selected) {
        interact(() -> typed("#deleteSourceRulesCheckBox", CheckBox.class).setSelected(selected));
        return this;
    }

    public RuleMergeDialogPOM chooseExistingRuleDestination() {
        interact(() -> typed("#mergeIntoExistingRule", RadioButton.class).setSelected(true));
        return this;
    }

    public RuleMergeDialogPOM chooseTargetRule(String name) {
        interact(() -> button("#mergeTargetRuleButton").fire());
        DropdownPickerPOM picker = new DropdownPickerPOM(scope(), fxRobot());
        picker.waitUntilOpen().setSearchText(name).waitForOptions().pressKeyOnSearch(javafx.scene.input.KeyCode.ENTER);
        return this;
    }

    public RuleEditorDialogPOM continueToEditor() {
        interact(() -> button("#mergeRulesContinue").fire());
        waitFor(() -> showingRootContains("#ruleNameField"));
        return RuleEditorDialogPOM.resolve(fxRobot());
    }

    private boolean showingRootContains(String selector) {
        return Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(java.util.Objects::nonNull)
                .map(javafx.scene.Scene::getRoot)
                .anyMatch(root -> root.lookup(selector) != null);
    }
}
