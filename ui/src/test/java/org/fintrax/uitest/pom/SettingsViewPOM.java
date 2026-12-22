package org.fintrax.uitest.pom;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import org.testfx.api.FxRobot;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.fintrax.ui.controller.SettingsController;

import java.util.List;

/** View POM for application settings exposed in the main shell. */
public class SettingsViewPOM extends ViewPOM {
    public SettingsViewPOM(Parent viewRoot, FxRobot fxRobot) {
        super(viewRoot, fxRobot);
    }

    public String theme() {
        return read(() -> String.valueOf(typed("#themeCombo", ComboBox.class).getValue()));
    }

    public SettingsViewPOM setLanguage(String language) {
        interact(() -> typed("#languageCombo", ComboBox.class).setValue(language));
        return this;
    }

    public SettingsViewPOM selectTheme(String theme) {
        interact(() -> typed("#themeCombo", ComboBox.class).setValue(theme));
        return this;
    }

    public SettingsViewPOM selectThemeLight() {
        return selectTheme("Light");
    }

    public SettingsViewPOM selectThemeDark() {
        return selectTheme("Dark");
    }

    public boolean isImportButtonVisible() {
        return read(() -> button("#importDataButton").isVisible());
    }

    public boolean isExportRulesButtonVisible() {
        return read(() -> button("#exportRulesButton").isVisible());
    }

    public boolean isChooseBackupDirectoryButtonVisible() {
        return read(() -> button("#chooseBackupDirectoryButton").isVisible());
    }

    public boolean isChooseStorageDirectoryButtonVisible() {
        return read(() -> button("#chooseStorageDirectoryButton").isVisible());
    }

    public String backupDirectory() {
        return read(() -> typed("#backupDirLabel", Label.class).getText());
    }

    public String backupStatus() {
        return read(() -> typed("#backupStatusLabel", Label.class).getText());
    }

    public String storageDirectory() {
        return read(() -> typed("#dataDirLabel", Label.class).getText());
    }

    public String storageStatus() {
        return read(() -> typed("#storageStatusLabel", Label.class).getText());
    }

    public RuleReviewDialogPOM openImportRuleReview() {
        Button applyRulesButton = read(() -> findOwnedDialogButton("#applyRulesAfterImport"));
        Platform.runLater(applyRulesButton::fire);
        waitFor(() -> findOwnedDialogRoot("#ruleReviewTable") != null);
        return read(() -> new RuleReviewDialogPOM(findOwnedDialogRoot("#ruleReviewTable"), fxRobot()));
    }

    public SettingsViewPOM setCredentialRows(List<SettingsController.CredentialRow> rows) {
        interact(() -> credentialsTable().getItems().setAll(rows));
        return this;
    }

    public SettingsViewPOM sortCredentialsByAccountName(TableColumn.SortType sortType) {
        interact(() -> {
            TableView<SettingsController.CredentialRow> table = credentialsTable();
            TableColumn<SettingsController.CredentialRow, ?> accountColumn = table.getColumns().getFirst();
            accountColumn.setSortType(sortType);
            table.getSortOrder().setAll(accountColumn);
            table.sort();
        });
        return this;
    }

    public String firstCredentialAccountName() {
        return read(() -> credentialsTable().getItems().getFirst().getAccountName());
    }

    public int credentialSortOrderSize() {
        return read(() -> credentialsTable().getSortOrder().size());
    }

    public boolean credentialSortUsesFirstColumn() {
        return read(() -> !credentialsTable().getSortOrder().isEmpty()
                && credentialsTable().getSortOrder().getFirst() == credentialsTable().getColumns().getFirst());
    }

    public SettingsViewPOM clearCredentialSortOrder() {
        interact(() -> credentialsTable().getSortOrder().clear());
        return this;
    }

    @SuppressWarnings("unchecked")
    private TableView<SettingsController.CredentialRow> credentialsTable() {
        return typed("#credentialTable", TableView.class);
    }

    private Button findOwnedDialogButton(String selector) {
        Parent root = findOwnedDialogRoot(selector);
        Node node = root == null ? null : root.lookup(selector);
        if (!(node instanceof Button button)) {
            throw new ElementNotFoundException("Dialog control not found: " + selector);
        }
        return button;
    }

    private Parent findOwnedDialogRoot(String markerSelector) {
        Window owner = scope().getScene().getWindow();
        return Window.getWindows().stream()
                .filter(Window::isShowing)
                .filter(window -> window instanceof Stage stage && stage.getOwner() == owner)
                .map(Window::getScene)
                .filter(scene -> scene != null)
                .map(Scene::getRoot)
                .filter(root -> root.lookup(markerSelector) != null)
                .findFirst()
                .orElse(null);
    }
}
