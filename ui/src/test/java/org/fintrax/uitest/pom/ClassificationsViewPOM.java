package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.Scene;

import java.io.IOException;
import java.util.Objects;

/**
 * View POM for the classifications view ({@code classifications.fxml}).
 * Composes typed region POMs scoped to the loaded view root and supports
 * reloading the view from its fixture-provided {@link ViewReloader}.
 */
public class ClassificationsViewPOM extends ViewPOM {

    private final ViewReloader reloader;

    public ClassificationsViewPOM(Parent viewRoot, ViewReloader reloader) {
        super(viewRoot);
        this.reloader = Objects.requireNonNull(reloader, "reloader");
    }

    // ── Composed regions ────────────────────────────────────────────────────

    /** The category/label tree and its classification search field. */
    public CategoryTreePOM categoryTree() {
        return new CategoryTreePOM(scope());
    }

    /** The transaction filter panel embedded in the shared workspace. */
    public FilterPanelPOM filters() {
        return new FilterPanelPOM(scope());
    }

    /** The classifications transaction table and workspace summary. */
    public TransactionTablePOM table() {
        return new TransactionTablePOM(scope(), "classificationTransactionsTable");
    }

    /** The transaction details panel embedded in the shared workspace. */
    public DetailPanelPOM details() {
        return new DetailPanelPOM(scope());
    }

    // ── Refresh ─────────────────────────────────────────────────────────────

    /**
     * Loads a fresh view root, replaces the current view root in its scene,
     * and returns a new view POM scoped to the reloaded root. Existing child
     * POMs remain bound to the detached root and should not be reused.
     */
    public ClassificationsViewPOM refresh() {
        Scene scene = read(() -> {
            Scene current = scope().getScene();
            if (current == null)
                throw new IllegalStateException("Classifications view is not attached to a Scene");
            return current;
        });
        Parent reloaded;
        try {
            reloaded = Objects.requireNonNull(reloader.load(), "reloaded view root");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reload classifications view", e);
        }
        interact(() -> {
            scene.setRoot(reloaded);
            // Controls create their skins lazily during CSS processing; scoped lookup
            // must resolve controls nested in skins (e.g. SplitPane items) immediately.
            reloaded.applyCss();
        });
        return new ClassificationsViewPOM(reloaded, reloader);
    }
}
