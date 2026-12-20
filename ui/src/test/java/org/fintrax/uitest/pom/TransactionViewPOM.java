package org.fintrax.uitest.pom;

import javafx.scene.Parent;

/**
 * Screen POM for the transactions view ({@code transactions.fxml}). The view hosts
 * the shared transaction workspace (headline, filter panel, transaction table),
 * so this POM composes reusable control POMs scoped to the view root.
 */
public class TransactionViewPOM extends ViewPOM {

    public TransactionViewPOM(Parent viewRoot) {
        super(viewRoot);
    }

    // ── Composed controls ───────────────────────────────────────────────────

    /** The transaction filter panel: search field, date/amount filters, account/category/label pickers. */
    public FilterPanelPOM search() {
        return new FilterPanelPOM(scope());
    }
}
