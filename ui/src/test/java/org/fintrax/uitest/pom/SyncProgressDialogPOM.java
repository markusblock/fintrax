package org.fintrax.uitest.pom;

import javafx.application.Platform;
import javafx.scene.Parent;
import org.testfx.api.FxRobot;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.fintrax.model.SyncStage;
import org.kordamp.ikonli.javafx.FontIcon;

/** POM for the sync progress and report dialog. */
public class SyncProgressDialogPOM extends ViewPOM {
    public SyncProgressDialogPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    public boolean isShowing() {
        return read(() -> {
            Window window = scope().getScene() == null ? null : scope().getScene().getWindow();
            return window != null && window.isShowing();
        });
    }

    public String overviewText() {
        return read(() -> typed("#syncProgressOverview", Label.class).getText());
    }

    public String accountDetailText(Long accountId) {
        return read(() -> typed("#syncProgressDetail_" + accountId, Label.class).getText());
    }

    public String accountResultText(Long accountId) {
        return read(() -> typed("#syncProgressAccountResult_" + accountId, Label.class).getText());
    }

    public boolean accountCardHasStyle(Long accountId, String styleClass) {
        return read(() -> typed("#syncProgressAccountCard_" + accountId, VBox.class)
                .getStyleClass().contains(styleClass));
    }

    public String stageText(Long accountId, SyncStage stage) {
        return read(() -> typed(stageId("syncProgressStage", accountId, stage), Label.class).getText());
    }

    public String stageIcon(Long accountId, SyncStage stage) {
        return read(() -> typed(stageId("syncProgressStatus", accountId, stage), FontIcon.class).getIconLiteral());
    }

    public boolean isStageSpinnerVisible(Long accountId, SyncStage stage) {
        return read(() -> lookup("#syncProgressSpinner_" + accountId + "_" + stage.name()).isVisible());
    }

    public String stageResultText(Long accountId, SyncStage stage) {
        return read(() -> typed("#syncProgressResult_" + accountId + "_" + stage.name(), Label.class).getText());
    }

    public String stageDetailText(Long accountId) {
        return accountDetailText(accountId);
    }

    public boolean isAccountBodyVisible(Long accountId) {
        return read(() -> lookup("#syncProgressAccountBody_" + accountId).isVisible());
    }

    public boolean isApplyRulesDisabled() {
        return read(() -> button("#applyRulesToNewTransactions").isDisabled());
    }

    public boolean isViewActivityLogDisabled() {
        return read(() -> button("#viewSyncActivityLogButton").isDisabled());
    }

    public void applyRules() {
        Platform.runLater(() -> button("#applyRulesToNewTransactions").fire());
    }

    public void close() {
        interact(() -> button("#syncReportCloseButton").fire());
    }

    private String stageId(String prefix, Long accountId, SyncStage stage) {
        return "#" + prefix + "_" + accountId + "_" + stage.name();
    }
}
