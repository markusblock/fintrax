package org.fintrax.ui.controller;

import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import lombok.extern.slf4j.Slf4j;
import org.kordamp.ikonli.javafx.FontIcon;
import org.fintrax.config.I18n;
import org.fintrax.ui.FintraxUI;
import org.fintrax.fintx.PinStorage;
import org.fintrax.model.BankAccount;
import org.fintrax.service.AccountService;
import org.fintrax.service.ResetService;
import org.fintrax.service.CategoryService;
import org.fintrax.service.hibiscus.HibiscusXmlImporter;
import org.fintrax.service.LabelService;
import org.fintrax.service.RuleArchiveService;
import org.fintrax.service.RuleService;
import org.fintrax.service.SyncService;
import org.fintrax.service.SettingsService;
import org.fintrax.store.ResetGroup;
import org.fintrax.ui.control.TableCellTooltips;
import org.fintrax.ui.control.TableColumnConfig;
import org.fintrax.ui.control.TableSortOrderPersistence;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
@Scope("prototype")
public class SettingsController {
    @FXML
    private BorderPane rootPane;
    @FXML
    private ComboBox<String> languageCombo;
    @FXML
    private ComboBox<String> themeCombo;
    @FXML
    private Label dataDirLabel;
    @FXML
    private Label storageStatusLabel;
    @FXML
    private Label backupDirLabel;
    @FXML
    private Label backupStatusLabel;
    @FXML
    private Button chooseStorageDirectoryButton;
    @FXML
    private Button chooseBackupDirectoryButton;
    @FXML
    private Button tryDemoButton;
    @FXML
    private VBox demoProfileCard;
    @FXML
    private TableView<CredentialRow> credentialTable;
    @FXML
    private TableColumn<CredentialRow, String> accountColumn;
    @FXML
    private TableColumn<CredentialRow, String> statusColumn;

    private final AccountService accountService;
    private final PinStorage pinStorage;
    private final HibiscusXmlImporter hibiscusXmlImporter;
    private final ResetService resetService;
    private final SyncService syncService;
    private final SettingsService settingsService;
    private final RuleService ruleService;
    private final RuleArchiveService ruleArchiveService;
    private final CategoryService categoryService;
    private final LabelService labelService;
    private final NewTransactionState newTransactionState;

    public SettingsController(AccountService accountService, PinStorage pinStorage,
                               HibiscusXmlImporter hibiscusXmlImporter, ResetService resetService,
                               SyncService syncService, SettingsService settingsService,
                               RuleService ruleService, RuleArchiveService ruleArchiveService,
                               CategoryService categoryService, LabelService labelService,
                               NewTransactionState newTransactionState) {
        this.accountService = accountService;
        this.pinStorage = pinStorage;
        this.hibiscusXmlImporter = hibiscusXmlImporter;
        this.resetService = resetService;
        this.syncService = syncService;
        this.settingsService = settingsService;
        this.ruleService = ruleService;
        this.ruleArchiveService = ruleArchiveService;
        this.categoryService = categoryService;
        this.labelService = labelService;
        this.newTransactionState = newTransactionState;
    }

    @FXML
    public void initialize() {
        log.info("SettingsController initialized");

        languageCombo.getItems().setAll("English", "Deutsch");
        languageCombo.setValue("de".equals(settingsService.getLanguage()) ? "Deutsch" : "English");
        languageCombo.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null && !newValue.equals(oldValue)) {
                onLanguageChanged(newValue);
            }
        });

        themeCombo.getItems().setAll("Light", "Dark");
        themeCombo.setValue("dark".equals(settingsService.getTheme()) ? "Dark" : "Light");
        themeCombo.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null && !newValue.equals(oldValue)) {
                onThemeChanged(newValue);
            }
        });

        dataDirLabel.setText(settingsService.getStoragePath().toString());
        backupDirLabel.setText(settingsService.getBackupDestination().toString());
        chooseStorageDirectoryButton.setDisable(settingsService.isDemoMode());
        chooseBackupDirectoryButton.setDisable(settingsService.isDemoMode());
        demoProfileCard.setVisible(!settingsService.isDemoMode());
        demoProfileCard.setManaged(!settingsService.isDemoMode());
        if (settingsService.isDemoMode()) {
            storageStatusLabel.setText(I18n.get("settings.demo.paths.fixed"));
            backupStatusLabel.setText(I18n.get("settings.demo.paths.fixed"));
        }
        settingsService.getBackupWarning().ifPresent(warning ->
                backupStatusLabel.setText(I18n.get("settings.backup.unavailable", warning)));

        accountColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                Objects.toString(cell.getValue().getAccountName(), "")));
        statusColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                Objects.toString(cell.getValue().getStatus(), "")));
        TableCellTooltips.install(credentialTable);
        loadCredentials();
        TableSortOrderPersistence.install(credentialTable, "settings.credentials.sort", settingsService,
                List.of(new TableColumnConfig("account", accountColumn),
                        new TableColumnConfig("status", statusColumn)));
    }

    private void loadCredentials() {
        List<BankAccount> accounts = accountService.getAllAccounts();
        credentialTable.getItems().clear();

        for (BankAccount account : accounts) {
            String pin = pinStorage.retrievePin(String.valueOf(account.getId()));
            String status = pin != null ? I18n.get("settings.credential.stored") : I18n.get("settings.credential.missing");
            String accountName = account.getAccountName() != null
                    ? account.getAccountName() : account.getBankName();
            credentialTable.getItems().add(new CredentialRow(account.getId(), accountName, status));
        }
    }

    @FXML
    private void onDeleteCredential() {
        CredentialRow selected = credentialTable.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        pinStorage.deletePin(String.valueOf(selected.accountId));
        loadCredentials();
        log.info("Deleted credential for account {}", selected.accountId);
    }

    private void onLanguageChanged(String lang) {
        settingsService.saveLanguage("Deutsch".equals(lang) ? "de" : "en");
        I18n.setLocale(settingsService.getLocale());
        refreshMainLocale();
        reloadMainView();
        log.info("Language changed to: {}", lang);
    }

    private void onThemeChanged(String theme) {
        settingsService.saveTheme("Dark".equals(theme) ? "dark" : "light");
        FintraxUI.applyTheme(rootPane.getScene(), settingsService.getTheme());
        log.info("Theme changed to: {}", theme);
    }

    @FXML
    private void onChooseBackupDirectory() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(I18n.get("settings.backup.choose.title"));
        Path currentDestination = settingsService.getBackupDestination();
        if (currentDestination.toFile().isDirectory()) {
            chooser.setInitialDirectory(currentDestination.toFile());
        }
        File selected = chooser.showDialog(rootPane.getScene().getWindow());
        if (selected != null) {
            saveBackupDestination(selected.toPath());
        }
    }

    @FXML
    private void onChooseStorageDirectory() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(I18n.get("settings.storage.choose.title"));
        Path currentStoragePath = settingsService.getStoragePath();
        if (currentStoragePath.toFile().isDirectory()) {
            chooser.setInitialDirectory(currentStoragePath.toFile());
        }
        File selected = chooser.showDialog(rootPane.getScene().getWindow());
        if (selected != null) {
            saveStoragePath(selected.toPath());
        }
    }

    @FXML
    private void onTryDemo() {
        try {
            FintraxUI.restartInDemoMode();
        } catch (IOException exception) {
            log.error("Could not start the isolated demo application", exception);
            Alert alert = new Alert(Alert.AlertType.ERROR);
            FintraxUI.configureDialog(alert);
            alert.setTitle(I18n.get("settings.demo.launch.failed.title"));
            alert.setHeaderText(I18n.get("settings.demo.launch.failed.title"));
            alert.setContentText(I18n.get("settings.demo.launch.failed.message", exception.getMessage()));
            alert.initOwner(rootPane.getScene().getWindow());
            alert.showAndWait();
        }
    }

    void saveStoragePath(Path path) {
        try {
            settingsService.saveStoragePath(path);
            dataDirLabel.setText(path.toAbsolutePath().normalize().toString());
            storageStatusLabel.setText(I18n.get("settings.storage.restartRequired"));
        } catch (RuntimeException exception) {
            log.warn("Cannot save storage directory {}", path, exception);
            storageStatusLabel.setText(I18n.get("settings.storage.saveError", exception.getMessage()));
        }
    }

    void saveBackupDestination(Path destination) {
        try {
            settingsService.saveBackupDestination(destination);
            backupDirLabel.setText(destination.toAbsolutePath().normalize().toString());
            backupStatusLabel.setText(I18n.get("settings.backup.restartRequired"));
        } catch (RuntimeException exception) {
            log.warn("Cannot save backup destination {}", destination, exception);
            backupStatusLabel.setText(I18n.get("settings.backup.saveError", exception.getMessage()));
        }
    }

    private void reloadMainView() {
        Object controller = rootPane.getScene().getRoot().getProperties().get(MainController.class.getName());
        if (controller instanceof MainController mainController) {
            mainController.reloadCurrentView();
        }
    }

    private void refreshMainLocale() {
        Object controller = rootPane.getScene().getRoot().getProperties().get(MainController.class.getName());
        if (controller instanceof MainController mainController) {
            mainController.refreshLocale();
        }
    }

    @FXML
    private void onImportHibiscus() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("settings.import.title"));
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(I18n.get("settings.import.supported.filter"),
                        "*.xml", "*.zip", "*.json"));
        File file = fileChooser.showOpenDialog(rootPane.getScene().getWindow());

        if (file == null) return;
        String filename = file.getName().toLowerCase(java.util.Locale.ROOT);
        if (filename.endsWith(".zip") || filename.endsWith(".json")) {
            importRules(file);
            return;
        }

        Dialog<Boolean> dialog = new Dialog<>();
        FintraxUI.configureDialog(dialog);
        dialog.setTitle(I18n.get("settings.import.hibiscus"));
        dialog.setHeaderText(I18n.get("settings.import.hibiscus"));

        ButtonType importButtonType = new ButtonType(I18n.get("button.import"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(importButtonType, ButtonType.CANCEL);

        CheckBox categoriesBox = new CheckBox(I18n.get("settings.import.categories"));
        categoriesBox.setSelected(true);
        CheckBox rulesBox = new CheckBox(I18n.get("settings.import.rules"));
        rulesBox.setSelected(true);

        VBox content = new VBox(categoriesBox, rulesBox);
        content.getStyleClass().add("dialog-content");
        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(buttonType -> buttonType == importButtonType);

        Optional<Boolean> result = dialog.showAndWait();
        if (result.isPresent() && result.get()) {
            try {
                HibiscusXmlImporter.ImportResult importResult = hibiscusXmlImporter.importFile(
                        file, categoriesBox.isSelected(), rulesBox.isSelected());
                newTransactionState.markNew(importResult.getNewTransactionIds());

                showImportSuccess(importResult);

                loadCredentials();
            } catch (Exception e) {
                log.error("Import failed", e);
                Alert alert = new Alert(Alert.AlertType.ERROR);
                FintraxUI.configureDialog(alert);
                alert.setTitle(I18n.get("settings.import.error", e.getMessage()));
                alert.setHeaderText(I18n.get("settings.import.error", e.getMessage()));
                alert.setContentText(e.getMessage());
                alert.showAndWait();
            }
        }
    }

    private void importRules(File file) {
        try {
            RuleArchiveService.ImportResult result = ruleArchiveService.importRules(file.toPath());
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            FintraxUI.configureDialog(alert);
            alert.setTitle(I18n.get("settings.rules.import.success"));
            alert.setHeaderText(I18n.get("settings.rules.import.success"));
            alert.setContentText(I18n.get("settings.rules.import.result", result.added(), result.updated()));
            alert.initOwner(rootPane.getScene().getWindow());
            alert.showAndWait();
        } catch (Exception exception) {
            log.error("Rules import failed", exception);
            showRulesError(I18n.get("settings.rules.import.error", exception.getMessage()));
        }
    }

    @FXML
    private void onExportRules() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("settings.rules.export.title"));
        fileChooser.setInitialFileName("fintrax-rules.zip");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(I18n.get("settings.export.rules.filter"), "*.zip"));
        File file = fileChooser.showSaveDialog(rootPane.getScene().getWindow());
        if (file == null) return;
        if (!file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
            file = new File(file.getParentFile(), file.getName() + ".zip");
        }

        try {
            ruleArchiveService.exportRules(file.toPath());
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            FintraxUI.configureDialog(alert);
            alert.setTitle(I18n.get("settings.rules.export.success"));
            alert.setHeaderText(I18n.get("settings.rules.export.success"));
            alert.setContentText(I18n.get("settings.rules.export.result", file.getName()));
            alert.initOwner(rootPane.getScene().getWindow());
            alert.showAndWait();
        } catch (Exception exception) {
            log.error("Rules export failed", exception);
            showRulesError(I18n.get("settings.rules.export.error", exception.getMessage()));
        }
    }

    private void showRulesError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        FintraxUI.configureDialog(alert);
        alert.setTitle(I18n.get("settings.rules.error"));
        alert.setHeaderText(I18n.get("settings.rules.error"));
        alert.setContentText(message);
        alert.initOwner(rootPane.getScene().getWindow());
        alert.showAndWait();
    }

    void showImportSuccess(HibiscusXmlImporter.ImportResult importResult) {
        Alert report = new Alert(Alert.AlertType.INFORMATION);
        FintraxUI.configureDialog(report);
        report.setTitle(I18n.get("settings.import.success"));
        report.setHeaderText(I18n.get("settings.import.success"));
        report.setContentText(I18n.get("settings.import.result", importResult.toString()));
        report.initOwner(rootPane.getScene().getWindow());

        ButtonType applyRulesType = new ButtonType(
                I18n.get("settings.import.applyRules"), ButtonBar.ButtonData.OK_DONE);
        ButtonType closeType = new ButtonType(I18n.get("button.close"), ButtonBar.ButtonData.CANCEL_CLOSE);
        report.getButtonTypes().setAll(applyRulesType, closeType);
        ((Button) report.getDialogPane().lookupButton(applyRulesType)).setId("applyRulesAfterImport");

        report.showAndWait().ifPresent(button -> {
            if (button == applyRulesType) {
                new RuleReviewDialog(rootPane.getScene().getWindow(),
                        new RuleReviewDialog.Services(ruleService, accountService, categoryService, labelService,
                                settingsService),
                        ruleService::previewAllRules, false).show();
            }
        });
    }

    @FXML
    private void onResetData() {
        if (syncService.isSyncing()) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            FintraxUI.configureDialog(alert);
            alert.setTitle(I18n.get("settings.reset.busy"));
            alert.setHeaderText(I18n.get("settings.reset.busy"));
            alert.setContentText(I18n.get("settings.reset.busy.desc"));
            alert.showAndWait();
            return;
        }

        Dialog<Set<ResetGroup>> dialog = new Dialog<>();
        FintraxUI.configureDialog(dialog);
        dialog.setTitle(I18n.get("settings.reset.title"));
        dialog.setHeaderText(I18n.get("settings.reset.header"));

        ButtonType resetButtonType = new ButtonType(
                I18n.get("button.reset"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(resetButtonType, ButtonType.CANCEL);

        Label warning = new Label(I18n.get("settings.reset.warning"));
        warning.setWrapText(true);
        warning.getStyleClass().add("danger-copy");

        Map<ResetGroup, CheckBox> choices = new LinkedHashMap<>();
        VBox content = new VBox(warning);
        content.getStyleClass().add("dialog-content");
        addResetChoice(content, choices, ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY,
                "settings.reset.accounts");
        addResetChoice(content, choices, ResetGroup.CATEGORIES_RULES_LABELS,
                "settings.reset.categories");
        addResetChoice(content, choices, ResetGroup.STORED_CREDENTIALS,
                "settings.reset.credentials");
        addResetChoice(content, choices, ResetGroup.APPLICATION_SETTINGS,
                "settings.reset.settings");

        HBox selectionButtons = new HBox(8);
        Button selectAll = new Button(I18n.get("button.selectAll"));
        selectAll.setGraphic(icon("fth-check-square", 14));
        selectAll.getStyleClass().add("button-outlined");
        Button clearAll = new Button(I18n.get("button.clearAll"));
        clearAll.setGraphic(icon("fth-x-square", 14));
        clearAll.getStyleClass().add("button-outlined");
        selectionButtons.getChildren().addAll(selectAll, clearAll);
        content.getChildren().add(selectionButtons);
        dialog.getDialogPane().setContent(content);

        Button resetButton = (Button) dialog.getDialogPane().lookupButton(resetButtonType);
        resetButton.setDisable(true);
        Runnable updateResetButton = () -> resetButton.setDisable(
                choices.values().stream().noneMatch(CheckBox::isSelected));
        choices.values().forEach(checkBox -> checkBox.selectedProperty().addListener(
                (observable, oldValue, newValue) -> updateResetButton.run()));
        selectAll.setOnAction(event -> choices.values().forEach(checkBox -> checkBox.setSelected(true)));
        clearAll.setOnAction(event -> choices.values().forEach(checkBox -> checkBox.setSelected(false)));

        dialog.setResultConverter(buttonType -> {
            if (buttonType != resetButtonType) return null;
            return choices.entrySet().stream()
                    .filter(entry -> entry.getValue().isSelected())
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toSet());
        });

        Optional<Set<ResetGroup>> result = dialog.showAndWait();
        if (result.isEmpty() || result.get().isEmpty()) return;

        try {
            resetService.reset(result.get());
            loadCredentials();

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            FintraxUI.configureDialog(alert);
            alert.setTitle(I18n.get("settings.reset.success"));
            alert.setHeaderText(I18n.get("settings.reset.success"));
            alert.setContentText(I18n.get("settings.reset.result"));
            alert.showAndWait();
        } catch (Exception e) {
            log.error("Reset failed", e);
            Alert alert = new Alert(Alert.AlertType.ERROR);
            FintraxUI.configureDialog(alert);
            alert.setTitle(I18n.get("settings.reset.error"));
            alert.setHeaderText(I18n.get("settings.reset.error"));
            alert.setContentText(e.getMessage());
            alert.showAndWait();
        }
    }

    private void addResetChoice(VBox content, Map<ResetGroup, CheckBox> choices,
                                ResetGroup group, String labelKey) {
        CheckBox checkBox = new CheckBox(I18n.get(labelKey));
        checkBox.setWrapText(true);
        choices.put(group, checkBox);
        content.getChildren().add(checkBox);
    }

    private FontIcon icon(String literal, int size) {
        FontIcon icon = new FontIcon();
        icon.setIconLiteral(literal);
        icon.setIconSize(size);
        return icon;
    }

    public static class CredentialRow {
        public final Long accountId;
        public final String accountName;
        public final String status;

        public CredentialRow(Long accountId, String accountName, String status) {
            this.accountId = accountId;
            this.accountName = accountName;
            this.status = status;
        }

        public String getAccountName() { return accountName; }
        public String getStatus() { return status; }
    }
}
