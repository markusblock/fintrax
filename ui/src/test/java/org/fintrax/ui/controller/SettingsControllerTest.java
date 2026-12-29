package org.fintrax.ui.controller;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.TableColumn;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.service.SettingsService;
import org.fintrax.service.hibiscus.HibiscusXmlImporter;
import org.fintrax.ui.AbstractUITest;
import org.fintrax.ui.ViewLoader;
import org.fintrax.uitest.pom.RuleReviewDialogPOM;
import org.fintrax.uitest.pom.SettingsViewPOM;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsControllerTest extends AbstractUITest {
    private SettingsController settingsController;
    private SettingsViewPOM view;
    private Parent viewRoot;

    @Override
    public void start(Stage stage) throws Exception {
        Parent root = applicationContext.getBean(ViewLoader.class).load("settings");
        viewRoot = root;
        settingsController = (SettingsController) root.getProperties().get(SettingsController.class.getName());
        view = new SettingsViewPOM(root, this);
        stage.setScene(createTestScene(root));
        stage.show();
    }

    @Test
    void successfulImportReportOffersSharedApplyRulesReview() {
        Platform.runLater(() -> settingsController.showImportSuccess(
                new HibiscusXmlImporter.ImportResult(1, 2, 3, 4, 5)));
        WaitForAsyncUtils.waitForFxEvents();

        RuleReviewDialogPOM review = view.openImportRuleReview();
        assertTrue(review.isEmptyResultVisible());
        review.cancel();
    }

    @Test
    void settingsOfferRulesExportBesideImport() {
        assertTrue(view.isImportButtonVisible());
        assertTrue(view.isExportRulesButtonVisible());
    }

    @Test
    void settingsExposeTryDemoAction() {
        javafx.scene.control.Button tryDemoButton = (javafx.scene.control.Button) viewRoot.lookup("#tryDemoButton");

        assertTrue(tryDemoButton.isVisible());
        assertEquals(I18n.get("settings.demo.try"), tryDemoButton.getText());
    }

    @Test
    void changingLanguageSavesImmediately() {
        view.setLanguage("Deutsch");

        assertEquals("de", applicationContext.getBean(SettingsService.class).getLanguage());
    }

    @Test
    void changingThemeSavesImmediately() {
        view.selectThemeDark();

        assertEquals("dark", applicationContext.getBean(SettingsService.class).getTheme());
    }

    @Test
    void changingBackupFolderReportsRestartRequirement() {
        assertTrue(view.isChooseBackupDirectoryButtonVisible());
        Path selectedDestination = Path.of(view.backupDirectory()).resolveSibling("next-backups");

        view.onFxThread(() -> settingsController.saveBackupDestination(selectedDestination));

        assertEquals(selectedDestination.toAbsolutePath().normalize().toString(), view.backupDirectory());
        assertEquals(I18n.get("settings.backup.restartRequired"), view.backupStatus());
    }

    @Test
    void changingStorageFolderReportsRestartRequirement() {
        assertTrue(view.isChooseStorageDirectoryButtonVisible());
        Path selectedDestination = Path.of(view.storageDirectory()).resolveSibling("next-data");

        view.onFxThread(() -> settingsController.saveStoragePath(selectedDestination));

        assertEquals(selectedDestination.toAbsolutePath().normalize().toString(), view.storageDirectory());
        assertEquals(I18n.get("settings.storage.restartRequired"), view.storageStatus());
    }

    @Test
    void credentialTableSortOrderSurvivesViewReload() throws Exception {
        view.setCredentialRows(List.of(new SettingsController.CredentialRow(1L, "Zulu", "Stored"),
                new SettingsController.CredentialRow(2L, "Alpha", "Missing")))
                .sortCredentialsByAccountName(TableColumn.SortType.ASCENDING);
        assertEquals("Alpha", view.firstCredentialAccountName());
        assertEquals("account=ASCENDING", applicationContext.getBean(SettingsService.class)
                .getSettingValue("settings.credentials.sort"));

        Parent restoredRoot = applicationContext.getBean(ViewLoader.class).load("settings");
        Stage stage = (Stage) viewRoot.getScene().getWindow();
        view.onFxThread(() -> stage.getScene().setRoot(restoredRoot));

        viewRoot = restoredRoot;
        view = new SettingsViewPOM(restoredRoot, this);
        assertEquals(1, view.credentialSortOrderSize());
        assertTrue(view.credentialSortUsesFirstColumn());
        view.clearCredentialSortOrder();
    }

}
