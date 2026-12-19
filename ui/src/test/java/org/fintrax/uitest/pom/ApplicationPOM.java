package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Root POM for the application's main window ({@code main.fxml}). Wraps the
 * loaded scene root and composes POMs for app-level regions. Tests that load
 * a single view directly, without the main window, do not use this POM.
 */
public class ApplicationPOM extends ViewPOM {

    public ApplicationPOM(Parent appRoot) {
        super(appRoot);
    }

    // ── App-level regions ───────────────────────────────────────────────────

    /** The sidebar navigation menu. */
    public AppMenuPOM menu() {
        return new AppMenuPOM(typed("sidebar", VBox.class), scope());
    }

    /**
     * The transactions view hosted in the content area. Navigate there first
     * via {@link #menu()}; fails when no view is loaded.
     */
    public TransactionViewPOM transactions() {
        StackPane contentArea = typed("contentArea", StackPane.class);
        if (contentArea.getChildren().isEmpty())
            throw new ElementNotFoundException("No view loaded in the content area");
        Node viewNode = contentArea.getChildren().getFirst();
        if (!(viewNode instanceof Parent viewRoot))
            throw new IllegalStateException("Loaded view is not a Parent: " + viewNode.getClass().getSimpleName());
        return new TransactionViewPOM(viewRoot);
    }
}
