package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import org.testfx.api.FxRobot;

/**
 * Root POM for the application's main window ({@code main.fxml}). Wraps the
 * loaded scene root and composes POMs for app-level regions. Tests that load
 * a single view directly, without the main window, do not use this POM.
 */
public class ApplicationPOM extends ViewPOM {
    private final ViewReloader reloader;

    public ApplicationPOM(Parent appRoot, FxRobot fxRobot) {
        this(appRoot, fxRobot, null);
    }

    public ApplicationPOM(Parent appRoot, FxRobot fxRobot, ViewReloader reloader) {
        super(appRoot, fxRobot);
        this.reloader = reloader;
    }

    // ── App-level regions ───────────────────────────────────────────────────

    /** The sidebar navigation menu. */
    public AppMenuPOM menu() {
        return new AppMenuPOM(typed("sidebar", VBox.class), fxRobot(), scope(), reloader);
    }

    /**
     * The transactions view hosted in the content area. Navigate there first
     * via {@link #menu()}; fails when no view is loaded.
     */
    public TransactionViewPOM transactions() {
        return new TransactionViewPOM(currentViewRoot(), fxRobot(), reloader);
    }

    public ClassificationsViewPOM classifications() {
        return new ClassificationsViewPOM(currentViewRoot(), fxRobot(), reloader);
    }

    public RulesViewPOM rules() {
        return new RulesViewPOM(currentViewRoot(), fxRobot());
    }

    public BankAccountsViewPOM bankAccounts() {
        return new BankAccountsViewPOM(currentViewRoot(), fxRobot());
    }

    public ActivityLogViewPOM activityLog() {
        return new ActivityLogViewPOM(currentViewRoot(), fxRobot(), reloader);
    }

    /** Navigates to the settings view and returns its composed POM. */
    public SettingsViewPOM settings() {
        if (read(() -> currentViewRoot().lookup("#themeCombo") != null)) {
            return new SettingsViewPOM(currentViewRoot(), fxRobot());
        }
        return menu().openSettings();
    }

    public Parent currentViewRoot() {
        StackPane contentArea = typed("contentArea", StackPane.class);
        if (contentArea.getChildren().isEmpty()) {
            throw new ElementNotFoundException("No view loaded in the content area");
        }
        Node viewNode = contentArea.getChildren().getFirst();
        if (!(viewNode instanceof Parent viewRoot)) {
            throw new IllegalStateException("Loaded view is not a Parent: " + viewNode.getClass().getSimpleName());
        }
        return viewRoot;
    }

    public boolean isControllerLoaded(String controllerClassName) {
        return read(() -> currentViewRoot().getProperties().containsKey(controllerClassName));
    }

    public Paint contentBackground() {
        waitFor(() -> {
            Region contentArea = typed("contentArea", StackPane.class);
            return contentArea.getBackground() != null
                    && !contentArea.getBackground().getFills().isEmpty();
        });
        return read(() -> ((Region) typed("contentArea", StackPane.class))
                .getBackground().getFills().getFirst().getFill());
    }

    public boolean isDarkTheme() {
        return read(() -> scope().getStyleClass().contains("theme-dark"));
    }
}
