package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import org.testfx.api.FxRobot;

import java.util.List;

/** POM for the rule editor dialog and its condition/action rows. */
public final class RuleEditorDialogPOM extends ViewPOM {
    public RuleEditorDialogPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    public static RuleEditorDialogPOM resolve(FxRobot fxRobot) {
        Parent root = readOnFx(() -> Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(java.util.Objects::nonNull)
                .map(javafx.scene.Scene::getRoot)
                .filter(Parent.class::isInstance)
                .map(Parent.class::cast)
                .filter(candidate -> candidate.lookup("#ruleNameField") != null)
                .findFirst()
                .orElse(null));
        if (root == null) throw new ElementNotFoundException("Rule editor dialog is not open");
        return new RuleEditorDialogPOM(root, fxRobot);
    }

    public String name() {
        return read(() -> textField("#ruleNameField").getText());
    }

    public boolean isResizable() {
        return read(() -> ((javafx.stage.Stage) scope().getScene().getWindow()).isResizable());
    }

    public RuleEditorDialogPOM setName(String name) {
        fxRobot().interact(() -> textField("#ruleNameField").setText(name));
        return this;
    }

    public boolean isSaveDisabled() {
        return read(() -> saveButton().isDisabled());
    }

    public boolean isNameErrorVisible() {
        return read(() -> typed("#ruleNameErrorLabel", Label.class).isVisible());
    }

    public boolean areActionErrorsVisible() {
        return read(() -> typed("#ruleActionsErrorLabel", Label.class).isVisible());
    }

    public String matchMode() {
        return read(() -> typed("#conditionMatchModeCombo", ComboBox.class).getValue().toString());
    }

    public RuleEditorDialogPOM setMatchMode(String mode) {
        fxRobot().interact(() -> typed("#conditionMatchModeCombo", ComboBox.class).setValue(mode));
        return this;
    }

    public int conditionCount() {
        return read(() -> scope().lookupAll(".rule-condition-row").size());
    }

    public String conditionValue(String fieldLabel) {
        return read(() -> conditionRow(fieldLabel).getChildren().stream()
                .filter(TextField.class::isInstance)
                .map(TextField.class::cast)
                .findFirst().orElseThrow().getText());
    }

    public String conditionValue(int index) {
        return read(() -> conditionRow(index).getChildren().stream()
                .filter(TextField.class::isInstance)
                .map(TextField.class::cast)
                .findFirst().orElseThrow().getText());
    }

    public RuleEditorDialogPOM setCondition(String fieldLabel, String operator, String value) {
        fxRobot().interact(() -> {
            GridPane row = conditionRow(fieldLabel);
            comboAt(row, 1).setValue(operator);
            ((TextField) row.getChildren().get(2)).setText(value);
        });
        return this;
    }

    public RuleEditorDialogPOM setConditionValue(int index, String value) {
        fxRobot().interact(() -> ((TextField) conditionRow(index).getChildren().get(2)).setText(value));
        return this;
    }

    public RuleEditorDialogPOM setConditionOperator(int index, String operator) {
        fxRobot().interact(() -> comboAt(conditionRow(index), 1).setValue(operator));
        return this;
    }

    public RuleEditorDialogPOM focusConditionValue(int index) {
        fxRobot().clickOn((TextField) conditionRow(index).getChildren().get(2));
        return this;
    }

    public boolean isRegexHelpVisible() {
        return read(() -> {
            Node guide = scope().lookup(".regex-help-guide");
            return guide != null && guide.isVisible();
        });
    }

    public List<String> regexExamplePatterns() {
        return labelTexts(".regex-example-pattern");
    }

    public List<String> regexExampleTexts() {
        return labelTexts(".regex-example-text");
    }

    public List<String> regexExampleExplanations() {
        return labelTexts(".regex-example-explanation");
    }

    public int regexExampleCount() {
        return read(() -> scope().lookupAll(".regex-example-row").size());
    }

    public int actionCount() {
        return read(() -> scope().lookupAll(".rule-action-row").size());
    }

    public RuleEditorDialogPOM setActionType(int index, String actionType) {
        fxRobot().interact(() -> comboAt(actionRow(index), 0).setValue(actionType));
        return this;
    }

    public String actionType(int index) {
        return read(() -> String.valueOf(comboAt(actionRow(index), 0).getValue()));
    }

    public int actionIndex(String actionType) {
        return read(() -> {
            List<Node> rows = scope().lookupAll(".rule-action-row").stream().toList();
            for (int index = 0; index < rows.size(); index++) {
                if (actionType.equals(String.valueOf(comboAt((GridPane) rows.get(index), 0).getValue()))) return index;
            }
            throw new ElementNotFoundException("Rule action not found: " + actionType);
        });
    }

    public String actionTargetText(String actionType) {
        return actionTargetText(actionIndex(actionType));
    }

    public RuleEditorDialogPOM chooseActionTarget(String actionType, String targetName) {
        return chooseActionTarget(actionIndex(actionType), targetName);
    }

    public RuleEditorDialogPOM createActionTarget(String actionType, String targetName) {
        return createActionTarget(actionIndex(actionType), targetName);
    }

    public String actionTargetText(int index) {
        return read(() -> ((Button) actionRow(index).getChildren().get(1)).getText());
    }

    public RuleEditorDialogPOM chooseActionTarget(int index, String targetName) {
        openActionTargetPicker(index);
        DropdownPickerPOM picker = new DropdownPickerPOM(scope(), fxRobot());
        picker.setSearchText(targetName).waitForOptions().pressKeyOnSearch(javafx.scene.input.KeyCode.ENTER);
        waitFor(() -> actionTargetText(index).contains(targetName));
        return this;
    }

    public RuleEditorDialogPOM createActionTarget(int index, String targetName) {
        openActionTargetPicker(index);
        DropdownPickerPOM picker = new DropdownPickerPOM(scope(), fxRobot());
        picker.setSearchText(targetName).waitForCreateAction().create();
        waitFor(() -> targetName.equals(actionTargetText(index)));
        return this;
    }

    public RuleEditorDialogPOM toggleActionTargetPicker(int index) {
        fxRobot().interact(() -> ((Button) actionRow(index).getChildren().get(1)).fire());
        return this;
    }

    public RuleEditorDialogPOM addAction() {
        fxRobot().interact(() -> button("#addRuleActionButton").fire());
        return this;
    }

    public void save() {
        fxRobot().interact(() -> saveButton().fire());
    }

    public void cancel() {
        fxRobot().interact(() -> {
            String selector = scope().lookup("#editRuleCancel") != null ? "#editRuleCancel" : "#createRuleCancel";
            button(selector).fire();
        });
    }

    private void openActionTargetPicker(int index) {
        toggleActionTargetPicker(index);
        new DropdownPickerPOM(scope(), fxRobot()).waitUntilOpen();
    }

    private Button saveButton() {
        Node save = scope().lookup("#createRuleSave");
        if (save == null) save = lookup("#editRuleSave");
        if (!(save instanceof Button button)) throw new ElementNotFoundException("Rule editor save action not found");
        return button;
    }

    private GridPane conditionRow(String fieldLabel) {
        return scope().lookupAll(".rule-condition-row").stream()
                .filter(GridPane.class::isInstance)
                .map(GridPane.class::cast)
                .filter(row -> comboAt(row, 0).getValue() != null
                        && fieldLabel.equals(comboAt(row, 0).getValue().toString()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Rule condition not found: " + fieldLabel));
    }

    private GridPane conditionRow(int index) {
        return read(() -> scope().lookupAll(".rule-condition-row").stream()
                .filter(GridPane.class::isInstance)
                .map(GridPane.class::cast)
                .skip(index)
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Rule condition not found: " + index)));
    }

    private List<String> labelTexts(String selector) {
        return read(() -> scope().lookupAll(selector).stream()
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .map(Label::getText)
                .toList());
    }

    private GridPane actionRow(int index) {
        return read(() -> scope().lookupAll(".rule-action-row").stream()
                .filter(GridPane.class::isInstance)
                .map(GridPane.class::cast)
                .skip(index)
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Rule action not found: " + index)));
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<String> comboAt(GridPane row, int index) {
        return (ComboBox<String>) row.getChildren().get(index);
    }
}
