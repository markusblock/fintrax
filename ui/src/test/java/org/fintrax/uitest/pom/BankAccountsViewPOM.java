package org.fintrax.uitest.pom;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.testfx.api.FxRobot;
import org.fintrax.ui.FintraxUI;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.List;

/** View POM for bank account cards and their edit flow. */
public class BankAccountsViewPOM extends ViewPOM {
    public BankAccountsViewPOM(Parent viewRoot, FxRobot fxRobot) {
        super(viewRoot, fxRobot);
    }

    public void applyTheme(String theme) {
        interact(() -> {
            FintraxUI.applyTheme(scope().getScene(), theme);
            scope().getScene().getRoot().applyCss();
        });
    }

    public Color accountCardBackground(Long accountId) {
        return read(() -> accountCard(accountId).getBackground().getFills().getFirst().getFill() instanceof Color color
                ? color : null);
    }

    public Color accountNameTextColor(Long accountId) {
        return read(() -> accountCard(accountId).lookupAll(".account-holder").stream()
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Account name label not found: " + accountId))
                .getTextFill() instanceof Color color ? color : null);
    }

    public int actionButtonCount(Long accountId) {
        return read(() -> actionButtons(accountId).size());
    }

    public boolean actionButtonsAreIconOnlyAndAccessible(Long accountId) {
        return read(() -> !actionButtons(accountId).isEmpty() && actionButtons(accountId).stream().allMatch(button -> {
            Tooltip tooltip = button.getTooltip();
            return button.getText().isBlank()
                    && button.getGraphic() instanceof FontIcon
                    && tooltip != null
                    && !button.getAccessibleText().isBlank()
                    && button.getAccessibleText().equals(tooltip.getText());
        }));
    }

    public boolean isSyncDisabled(Long accountId) {
        return read(() -> accountCard(accountId).lookup(".sync-button") instanceof Button button
                && button.isDisabled());
    }

    public AccountEditorPOM editAccount(Long accountId) {
        Platform.runLater(() -> button("#editAccountButton-" + accountId).fire());
        waitFor(() -> findOwnedDialogRoot("#saveAccountButton") != null);
        return read(() -> new AccountEditorPOM(findOwnedDialogRoot("#saveAccountButton"), fxRobot()));
    }

    public Window ownerWindow() {
        return read(() -> scope().getScene().getWindow());
    }

    public SyncProgressDialogPOM syncProgressDialog() {
        waitFor(() -> findOwnedDialogRoot("#syncProgressOverview") != null);
        return read(() -> new SyncProgressDialogPOM(findOwnedDialogRoot("#syncProgressOverview"), fxRobot()));
    }

    public RuleReviewDialogPOM ruleReviewDialog() {
        waitFor(() -> findOwnedDialogRoot("#ruleReviewTable") != null);
        return read(() -> new RuleReviewDialogPOM(findOwnedDialogRoot("#ruleReviewTable"), fxRobot()));
    }

    private VBox accountCard(Long accountId) {
        Node editButton = lookup("#editAccountButton-" + accountId);
        Node candidate = editButton;
        while (candidate != null && !candidate.getStyleClass().contains("account-card")) {
            candidate = candidate.getParent();
        }
        if (!(candidate instanceof VBox card)) {
            throw new ElementNotFoundException("Account card not found: " + accountId);
        }
        return card;
    }

    private List<Button> actionButtons(Long accountId) {
        return accountCard(accountId).lookupAll(".account-action-button").stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .toList();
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
