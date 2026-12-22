package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import org.fintrax.ui.FintraxUI;

/**
 * Root POM for the application's main window ({@code main.fxml}). Wraps the
 * loaded scene root and composes POMs for app-level regions. Tests that load
 * a single view directly, without the main window, do not use this POM.
 */
public class ApplicationPOM extends ViewPOM {
    private final ViewReloader reloader;

    public ApplicationPOM(Parent appRoot) {
        this(appRoot, null);
    }

    public ApplicationPOM(Parent appRoot, ViewReloader reloader) {
        super(appRoot);
        this.reloader = reloader;
    }

    // ── App-level regions ───────────────────────────────────────────────────

    /** The sidebar navigation menu. */
    public AppMenuPOM menu() {
        return new AppMenuPOM(typed("sidebar", VBox.class), scope(), reloader);
    }

    /**
     * The transactions view hosted in the content area. Navigate there first
     * via {@link #menu()}; fails when no view is loaded.
     */
    public TransactionViewPOM transactions() {
        return new TransactionViewPOM(currentViewRoot(), reloader);
    }

    public ClassificationsViewPOM classifications() {
        return new ClassificationsViewPOM(currentViewRoot(), reloader);
    }

    public RulesViewPOM rules() {
        return new RulesViewPOM(currentViewRoot());
    }

    public BankAccountsViewPOM bankAccounts() {
        return new BankAccountsViewPOM(currentViewRoot());
    }

    public ActivityLogViewPOM activityLog() {
        return new ActivityLogViewPOM(currentViewRoot(), reloader);
    }

    public SettingsViewPOM settings() {
        return new SettingsViewPOM(currentViewRoot());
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

    public Scene scene() {
        return read(() -> scope().getScene());
    }

    public void applyTheme(String theme) {
        interact(() -> FintraxUI.applyTheme(scope().getScene(), theme));
    }

    public Paint contentBackground() {
        return read(() -> ((Region) typed("contentArea", StackPane.class))
                .getBackground().getFills().getFirst().getFill());
    }

    public boolean isDarkTheme() {
        return read(() -> scope().getStyleClass().contains("theme-dark"));
    }
}
