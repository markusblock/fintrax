package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeView;
import javafx.scene.control.TextField;
import org.testfx.api.FxRobot;

/**
 * Subclass of {@link AbstractPOM} that adds scoped element lookup against a loaded
 * JavaFX root. View and region POMs extend this class (not {@code AbstractPOM}
 * directly), giving each its own fx:id-scoped method namespace without polluting
 * control POM classes like {@code TreeViewPOM}.
 */
public abstract class ViewPOM extends AbstractPOM {

    private final Parent scopeRoot;

    protected ViewPOM(Parent scopeRoot, FxRobot fxRobot) {
        super(scopeRoot, fxRobot);
        this.scopeRoot = scopeRoot;
    }

    /** Returns the JavaFX root node that scopes element lookups for this POM. */
    protected Parent scope() {
        return scopeRoot;
    }

    /** Returns the width of the window containing this view. */
    public double windowWidth() {
        return read(() -> scene().getWindow().getWidth());
    }

    /** Sets the width of the window containing this view. */
    public void setWindowWidth(double width) {
        interact(() -> scene().getWindow().setWidth(width));
    }

    private Scene scene() {
        Scene scene = scopeRoot.getScene();
        if (scene == null || scene.getWindow() == null) {
            throw new IllegalStateException("View is not attached to a window");
        }
        return scene;
    }

    // ── Scoped lookup ───────────────────────────────────────────────────────

    /** Looks up a node by its {@code fx:id} within the scoped root. Fails fast if missing. */
    protected Node lookup(String fxId) {
        String selector = selector(fxId);
        Node node = read(() -> scopeRoot.lookup(selector));
        if (node == null) throw new ElementNotFoundException("No node with fx:id='" + selector + "' in scope");
        return node;
    }

    /** Tries to look up a node by its {@code fx:id}. Returns empty when absent. */
    protected java.util.Optional<Node> tryLookup(String fxId) {
        String selector = selector(fxId);
        return read(() -> java.util.Optional.ofNullable(scopeRoot.lookup(selector)));
    }

    private static String selector(String fxId) {
        return fxId.startsWith("#") ? fxId : "#" + fxId;
    }

    /** Looks up a node by its {@code fx:id} and casts it to the expected type. */
    protected <T extends Node> T typed(String fxId, Class<T> type) {
        return cast(lookup(fxId), type.getSimpleName(), type);
    }

    /** Convenience overloads for common control types returned from scoped lookup. */
    protected Button          button(String fxId)      { return cast(lookup(fxId), "Button", Button.class); }
    protected TextField       textField(String fxId)   { return cast(lookup(fxId), "TextField", TextField.class); }
    protected ComboBox<?>     comboBox(String fxId)    { return cast(lookup(fxId), "ComboBox", ComboBox.class); }
    protected DatePicker      datePicker(String fxId)  { return cast(lookup(fxId), "DatePicker", DatePicker.class); }
    protected Label           label(String fxId)       { return cast(lookup(fxId), "Label", Label.class); }
    protected TableView<?>    tableView(String fxId)   { return cast(lookup(fxId), "TableView", TableView.class); }
    protected TreeView<?>     treeView(String fxId)    { return cast(lookup(fxId), "TreeView", TreeView.class); }
    protected ListView<?>     listView(String fxId)    { return cast(lookup(fxId), "ListView", ListView.class); }
    protected MenuButton      menuButton(String fxId)  { return cast(lookup(fxId), "MenuButton", MenuButton.class); }

    @SuppressWarnings("unchecked")
    private <T> T cast(Node node, String expectedType, Class<T> clazz) {
        if (!clazz.isInstance(node))
            throw new IllegalArgumentException("'" + expectedType + "' lookup returned " + node.getClass().getSimpleName());
        return (T) node;
    }
}
