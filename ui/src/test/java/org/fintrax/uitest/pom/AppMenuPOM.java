package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Typed control POM for the app's main sidebar navigation menu.
 * Exposes navigation actions and sidebar toggle state.
 */
public class AppMenuPOM extends AbstractPOM {

    private final VBox delegate;
    private final Parent appRoot;
    private final java.util.Map<String, Button> buttonsByFxId;

    protected AppMenuPOM(VBox delegate, Parent appRoot) {
        this.delegate = delegate;
        this.appRoot = appRoot;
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

    /** Clicks the Rules navigation item. */
    public void clickMenuItemRules() {
        clickMenuItem("rulesButton");
    }

    /** Clicks the Activity Log navigation item. */
    public void clickMenuItemActivityLog() {
        clickMenuItem("activityLogButton");
    }

    /** Clicks the Settings navigation item. */
    public void clickMenuItemSettings() {
        clickMenuItem("settingsButton");
    }

    /** Returns whether the named navigation button is currently selected (active). */
    public boolean isActive(String fxId) {
        Button btn = buttonsByFxId.get(fxId);
        return btn != null && btn.getStyleClass().contains("active");
    }

    // ── Sidebar state ───────────────────────────────────────────────────────

    /** Toggles the sidebar collapsed/expanded state via the toggle button. */
    public void toggleSidebar() {
        @SuppressWarnings("unchecked")
        Button toggleButton = (Button) delegate.lookup("#toggleSidebarButton");
        interact(toggleButton::fire);
    }

    /** Returns the current expanded width of the sidebar. */
    public double getWidth() {
        return delegate.getPrefWidth();
    }

    /** Returns whether the sidebar is currently collapsed. */
    public boolean isCollapsed() {
        return delegate.getStyleClass().contains("collapsed");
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
        Node contentAreaNode = appRoot.lookup("#contentArea");
        if (!(contentAreaNode instanceof StackPane contentArea))
            throw new ElementNotFoundException("Content area not found: #contentArea");
        if (contentArea.getChildren().isEmpty())
            throw new ElementNotFoundException("No view loaded in the content area");
        Node viewNode = contentArea.getChildren().getFirst();
        if (!(viewNode instanceof Parent viewRoot))
            throw new IllegalStateException("Loaded view is not a Parent: " + viewNode.getClass().getSimpleName());
        return new TransactionViewPOM(viewRoot);
    }
}
