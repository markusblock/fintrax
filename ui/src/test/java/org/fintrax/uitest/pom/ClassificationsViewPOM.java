package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.testfx.api.FxRobot;

import java.io.IOException;
import java.util.Objects;

/**
 * View POM for the classifications view ({@code classifications.fxml}).
 * Composes typed region POMs scoped to the loaded view root and supports
 * reloading the view from its fixture-provided {@link ViewReloader}.
 */
public class ClassificationsViewPOM extends ViewPOM {

    private final ViewReloader reloader;

    public ClassificationsViewPOM(Parent viewRoot, FxRobot fxRobot, ViewReloader reloader) {
        super(viewRoot, fxRobot);
        this.reloader = Objects.requireNonNull(reloader, "reloader");
    }

    // ── Composed regions ────────────────────────────────────────────────────

    /** The category/label tree and its classification search field. */
    public CategoryTreePOM categoryTree() {
        return new CategoryTreePOM(scope(), fxRobot());
    }

    /** The transaction filter panel embedded in the shared workspace. */
    public FilterPanelPOM filters() {
        return new FilterPanelPOM(scope(), fxRobot());
    }

    /** The classifications transaction table and workspace summary. */
    public TransactionTablePOM table() {
        return new TransactionTablePOM(scope(), fxRobot(), "classificationTransactionsTable");
    }

    /** The transaction details panel embedded in the shared workspace. */
    public DetailPanelPOM details() {
        return new DetailPanelPOM(scope(), fxRobot());
    }

    /** Returns the open category editor dialog POM. */
    public CategoryEditorPOM categoryEditor() {
        return new CategoryEditorPOM(openDialogPane("#parentCategoryCombo"), fxRobot());
    }

    /** Returns the open label editor dialog POM. */
    public LabelEditorPOM labelEditor() {
        return new LabelEditorPOM(openDialogPane("#labelNameField"), fxRobot());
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
        return new ClassificationsViewPOM(reloaded, fxRobot(), reloader);
    }

    private Parent openDialogPane(String markerSelector) {
        Window owner = read(() -> {
            Scene scene = scope().getScene();
            if (scene == null || scene.getWindow() == null) {
                throw new IllegalStateException("Classifications view is not attached to a window");
            }
            return scene.getWindow();
        });
        waitFor(() -> findDialogPane(owner, markerSelector) != null);
        return read(() -> {
            DialogPane pane = findDialogPane(owner, markerSelector);
            if (pane == null) {
                throw new ElementNotFoundException("Dialog not found: " + markerSelector);
            }
            return pane;
        });
    }

    private DialogPane findDialogPane(Window owner, String markerSelector) {
        return Window.getWindows().stream()
                .filter(Window::isShowing)
                .filter(window -> window instanceof Stage stage && stage.getOwner() == owner)
                .map(Window::getScene)
                .filter(Objects::nonNull)
                .map(Scene::getRoot)
                .map(ClassificationsViewPOM::dialogPane)
                .filter(Objects::nonNull)
                .filter(pane -> pane.lookup(markerSelector) != null)
                .findFirst()
                .orElse(null);
    }

    private static DialogPane dialogPane(Parent root) {
        if (root instanceof DialogPane pane) return pane;
        Node dialog = root.lookup(".dialog-pane");
        return dialog instanceof DialogPane pane ? pane : null;
    }
}
