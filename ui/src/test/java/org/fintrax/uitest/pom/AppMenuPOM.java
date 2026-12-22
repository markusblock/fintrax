package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.api.FxRobot;

/**
 * Typed control POM for the app's main sidebar navigation menu.
 * Exposes navigation actions and sidebar toggle state.
 */
public class AppMenuPOM extends AbstractPOM {

    private final VBox delegate;
    private final Parent appRoot;
    private final ViewReloader reloader;
    private final java.util.Map<String, Button> buttonsByFxId;

    protected AppMenuPOM(VBox delegate, FxRobot fxRobot, Parent appRoot, ViewReloader reloader) {
        super(delegate, fxRobot);
        this.delegate = delegate;
        this.appRoot = appRoot;
        this.reloader = reloader;
        this.buttonsByFxId = new java.util.LinkedHashMap<>();
        for (var child : delegate.getChildren()) {
            if (child instanceof Button btn && btn.getId() != null) {
                buttonsByFxId.put(btn.getId(), btn);
            }
        }
    }

    // ── Navigation actions ──────────────────────────────────────────────────

    /** Clicks the sidebar navigation button identified by its {@code fx:id}. */
    public void clickMenuItem(String fxId) {
        interact(() -> {
            Button btn = buttonsByFxId.get(fxId);
            if (btn == null) throw new ElementNotFoundException("Navigation button not found: #" + fxId);
            btn.fire();
        });
    }

    /** Clicks the Bank Accounts navigation item. */
    public void clickMenuItemBankAccounts() {
        clickMenuItem("bankAccountsButton");
    }

    /** Clicks the Transactions navigation item and returns the loaded view POM. */
    public TransactionViewPOM clickMenuItemTransactions() {
        clickMenuItem("transactionsButton");
        waitUntilViewIsLoaded();
        return getTransactionView();
    }

    /** Clicks the Classifications navigation item. */
    public void clickMenuItemClassifications() {
        clickMenuItem("classificationsButton");
    }

    public ClassificationsViewPOM openClassifications() {
        clickMenuItemClassifications();
        return new ClassificationsViewPOM(currentViewRoot(), fxRobot(), reloader);
    }

    /** Clicks the Rules navigation item. */
    public void clickMenuItemRules() {
        clickMenuItem("rulesButton");
    }

    public RulesViewPOM openRules() {
        clickMenuItemRules();
        return new RulesViewPOM(currentViewRoot(), fxRobot());
    }

    /** Clicks the Activity Log navigation item. */
    public void clickMenuItemActivityLog() {
        clickMenuItem("activityLogButton");
    }

    public ActivityLogViewPOM openActivityLog() {
        clickMenuItemActivityLog();
        return new ActivityLogViewPOM(currentViewRoot(), fxRobot(), reloader);
    }

    /** Clicks the Settings navigation item. */
    public void clickMenuItemSettings() {
        clickMenuItem("settingsButton");
    }

    public SettingsViewPOM openSettings() {
        clickMenuItemSettings();
        waitFor(() -> currentViewContains("#themeCombo"));
        return new SettingsViewPOM(currentViewRoot(), fxRobot());
    }

    public BankAccountsViewPOM openBankAccounts() {
        clickMenuItemBankAccounts();
        return new BankAccountsViewPOM(currentViewRoot(), fxRobot());
    }

    /** Returns whether the named navigation button is currently selected (active). */
    public boolean isActive(String fxId) {
        return read(() -> {
            Button btn = buttonsByFxId.get(fxId);
            return btn != null && btn.getStyleClass().contains("active");
        });
    }

    public String buttonText(String fxId) {
        return read(() -> button(fxId).getText());
    }

    public String accessibleText(String fxId) {
        return read(() -> button(fxId).getAccessibleText());
    }

    public String tooltipText(String fxId) {
        return read(() -> {
            Tooltip tooltip = button(fxId).getTooltip();
            return tooltip == null ? null : tooltip.getText();
        });
    }

    public boolean hasGraphic(String fxId) {
        return read(() -> button(fxId).getGraphic() != null);
    }

    public boolean hasIconGraphic(String fxId) {
        return read(() -> button(fxId).getGraphic() instanceof FontIcon);
    }

    // ── Sidebar state ───────────────────────────────────────────────────────

    /** Toggles the sidebar collapsed/expanded state via the toggle button. */
    public void toggleSidebar() {
        interact(() -> {
            Node node = delegate.lookup("#toggleSidebarButton");
            if (!(node instanceof Button toggleButton)) {
                throw new ElementNotFoundException("Sidebar toggle button not found");
            }
            toggleButton.fire();
        });
    }

    /** Returns the current expanded width of the sidebar. */
    public double getWidth() {
        return read(delegate::getPrefWidth);
    }

    /** Returns whether the sidebar is currently collapsed. */
    public boolean isCollapsed() {
        return read(() -> delegate.getStyleClass().contains("collapsed"));
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private void waitUntilViewIsLoaded() {
        waitFor(this::isTransactionsViewLoaded);
    }

    private boolean isTransactionsViewLoaded() {
        boolean[] loaded = {false};
        interact(() -> {
            Node contentAreaNode = appRoot.lookup("#contentArea");
            if (contentAreaNode instanceof StackPane contentArea
                    && !contentArea.getChildren().isEmpty()
                    && contentArea.getChildren().getFirst() instanceof Parent viewRoot) {
                loaded[0] = viewRoot.getStyleClass().contains("transactions-view");
            }
        });
        return loaded[0];
    }

    private TransactionViewPOM getTransactionView() {
        Parent viewRoot = currentViewRoot();
        return new TransactionViewPOM(viewRoot, fxRobot(), reloader);
    }

    private Parent currentViewRoot() {
        return read(() -> currentViewRootOnFx());
    }

    private boolean currentViewContains(String selector) {
        return read(() -> currentViewRootOnFx().lookup(selector) != null);
    }

    private Parent currentViewRootOnFx() {
        Node contentAreaNode = appRoot.lookup("#contentArea");
        if (!(contentAreaNode instanceof StackPane contentArea)) {
            throw new ElementNotFoundException("Content area not found: #contentArea");
        }
        if (contentArea.getChildren().isEmpty())
            throw new ElementNotFoundException("No view loaded in the content area");
        Node viewNode = contentArea.getChildren().getFirst();
        if (!(viewNode instanceof Parent viewRoot))
            throw new IllegalStateException("Loaded view is not a Parent: " + viewNode.getClass().getSimpleName());
        return viewRoot;
    }

    private Button button(String fxId) {
        Button button = buttonsByFxId.get(fxId);
        if (button == null) throw new ElementNotFoundException("Navigation button not found: #" + fxId);
        return button;
    }
}
