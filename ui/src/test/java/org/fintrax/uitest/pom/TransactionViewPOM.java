package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import org.testfx.api.FxRobot;
import javafx.scene.Scene;

import java.io.IOException;
import java.util.Objects;
import javafx.application.Platform;
import javafx.stage.Window;
import org.fintrax.config.I18n;
import org.fintrax.model.Transaction;

/**
 * View POM for the transactions view ({@code transactions.fxml}). The view hosts
 * the shared transaction workspace (headline, filter panel, transaction table),
 * so this POM composes reusable control POMs scoped to the view root.
 */
public class TransactionViewPOM extends ViewPOM {

    private final ViewReloader reloader;

    public TransactionViewPOM(Parent viewRoot, FxRobot fxRobot) {
        this(viewRoot, fxRobot, null);
    }

    public TransactionViewPOM(Parent viewRoot, FxRobot fxRobot, ViewReloader reloader) {
        super(viewRoot, fxRobot);
        this.reloader = reloader;
    }

    // ── Composed controls ───────────────────────────────────────────────────

    /** The transaction filter panel: search field, date/amount filters, account/category/label pickers. */
    public FilterPanelPOM search() {
        return new FilterPanelPOM(scope(), fxRobot());
    }

    /** The transaction table and workspace summary. */
    public TransactionTablePOM table() {
        return new TransactionTablePOM(scope(), fxRobot(), "transactionTable");
    }

    /** The transaction details panel. */
    public DetailPanelPOM details() {
        return new DetailPanelPOM(scope(), fxRobot());
    }

    /** Opens the rule editor prefilled from the selected transaction. */
    public RuleEditorDialogPOM createRuleFrom(Transaction transaction) {
        int rowIndex = table().indexOf(transaction);
        if (rowIndex < 0) throw new ElementNotFoundException("Transaction not displayed: " + transaction.getId());
        table().scrollToRow(rowIndex);
        Platform.runLater(() -> table().fireRowContextMenuAction(rowIndex, I18n.get("contextMenu.createRule")));
        waitFor(() -> Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(Objects::nonNull)
                .map(Scene::getRoot)
                .anyMatch(root -> root.lookup("#ruleNameField") != null));
        return RuleEditorDialogPOM.resolve(fxRobot());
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
        return new TransactionViewPOM(reloaded, fxRobot(), reloader);
    }
}
