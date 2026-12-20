package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.Scene;

import java.io.IOException;
import java.util.Objects;

/**
 * View POM for the transactions view ({@code transactions.fxml}). The view hosts
 * the shared transaction workspace (headline, filter panel, transaction table),
 * so this POM composes reusable control POMs scoped to the view root.
 */
public class TransactionViewPOM extends ViewPOM {

    private final ViewReloader reloader;

    public TransactionViewPOM(Parent viewRoot) {
        this(viewRoot, null);
    }

    public TransactionViewPOM(Parent viewRoot, ViewReloader reloader) {
        super(viewRoot);
        this.reloader = reloader;
    }

    // ── Composed controls ───────────────────────────────────────────────────

    /** The transaction filter panel: search field, date/amount filters, account/category/label pickers. */
    public FilterPanelPOM search() {
        return new FilterPanelPOM(scope());
    }

    /** The transaction table and workspace summary. */
    public TransactionTablePOM table() {
        return new TransactionTablePOM(scope(), "transactionTable");
    }

    /** The transaction details panel. */
    public DetailPanelPOM details() {
        return new DetailPanelPOM(scope());
    }

    /** Reloads the transaction view from the fixture-provided loader. */
    public TransactionViewPOM refresh() {
        if (reloader == null) {
            throw new IllegalStateException("Transaction view was not created with a ViewReloader");
        }
        Scene scene = read(() -> {
            Scene current = scope().getScene();
            if (current == null) throw new IllegalStateException("Transaction view is not attached to a Scene");
            return current;
        });
        Parent reloaded;
        try {
            reloaded = Objects.requireNonNull(reloader.load(), "reloaded view root");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reload transaction view", e);
        }
        interact(() -> {
            scene.setRoot(reloaded);
            reloaded.applyCss();
        });
        return new TransactionViewPOM(reloaded, reloader);
    }
}
