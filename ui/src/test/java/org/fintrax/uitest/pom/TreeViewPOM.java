package org.fintrax.uitest.pom;

import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.testfx.api.FxRobot;

import java.util.List;

/**
 * Typed control POM for {@link TreeView}. Provides selection, navigation,
 * and cell extraction operations. Extends {@code AbstractPOM} for FX-thread
 * dispatch and bounded waits.
 */
public class TreeViewPOM<T> extends AbstractPOM {

    private final TreeView<T> delegate;

    protected TreeViewPOM(TreeView<T> delegate, FxRobot fxRobot) {
        super(delegate, fxRobot);
        this.delegate = delegate;
    }

    /** Selects the tree item whose value's toString matches the given display string. */
    public void select(String displayName) {
        interact(() -> {
            TreeItem<T> target = findTarget(delegate.getRoot(), displayName);
            if (target == null) throw new ElementNotFoundException("Tree item not found: " + displayName);
            expandToRoot(target);
            delegate.getSelectionModel().select(target);
        });
    }

    /** Selects by exact domain value. */
    public void select(T value) {
        select(value.toString());
    }

    /** Selects a concrete tree item. */
    public void selectItem(TreeItem<T> item) {
        interact(() -> {
            if (item == null) throw new ElementNotFoundException("Tree item is null");
            expandToRoot(item);
            delegate.getSelectionModel().select(item);
        });
    }

    /** Returns the root tree item, or {@code null} when none is set. */
    public TreeItem<T> root() {
        return read(delegate::getRoot);
    }

    /** Returns the currently selected tree item. */
    public TreeItem<T> getSelectedItem() {
        return read(() -> delegate.getSelectionModel().getSelectedItem());
    }

    /** Returns whether a child item exists under parent with the given display name. */
    public boolean hasChild(TreeItem<T> parent, String childDisplayName) {
        return read(() -> parent.getChildren().stream()
                .anyMatch(item -> childDisplayName.equals(getDisplay(item.getValue()))));
    }

    /** Returns a snapshot of the immediate children of an item. */
    public List<TreeItem<T>> children(TreeItem<T> parent) {
        return read(() -> List.copyOf(parent.getChildren()));
    }

    /** Returns whether an item is expanded. */
    public boolean isExpanded(TreeItem<T> item) {
        return read(item::isExpanded);
    }

    /** Expands or collapses an item. */
    public void setExpanded(TreeItem<T> item, boolean expanded) {
        interact(() -> item.setExpanded(expanded));
    }

    /** Expands an item. */
    public void expand(TreeItem<T> item) {
        setExpanded(item, true);
    }

    /** Collapses an item. */
    public void collapse(TreeItem<T> item) {
        setExpanded(item, false);
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private static <T> T getDisplay(Object value) {
        return (T) (value != null ? value.toString() : "");
    }

    /**
     * Depth-first search for the first item whose value toString equals expected.
     */
    private TreeItem<T> findTarget(TreeItem<T> root, String expected) {
        if (root == null) return null;
        var stack = new java.util.ArrayDeque<TreeItem<T>>();
        stack.push(root);
        while (!stack.isEmpty()) {
            var current = stack.pop();
            if (expected.equals(current.getValue() != null ? current.getValue().toString() : "")) {
                return current;
            }
            for (var child : current.getChildren()) {
                stack.push(child);
            }
        }
        return null;
    }

    private static void expandToRoot(TreeItem<?> target) {
        TreeItem<?> current = target.getParent();
        while (current != null) {
            current.setExpanded(true);
            current = current.getParent();
        }
    }

    /** Returns the visible row index for a tree item (0-based, or -1 if not in viewport). */
    public int getRowFor(TreeItem<T> item) {
        return read(() -> delegate.getRow(item));
    }

    /** Scrolls the tree to make an item visible. */
    public void scrollTo(TreeItem<T> item) {
        interact(() -> {
            int row = delegate.getRow(item);
            if (row >= 0) delegate.scrollTo(row);
        });
    }

    /** Extracts the visible cell node for a tree item, waiting for it to be rendered. */
    public TreeCell<T> cellFor(TreeItem<T> item) {
        interact(() -> {
            int row = delegate.getRow(item);
            if (row >= 0) delegate.scrollTo(row);
        });
        waitFor(() -> findCell(item) != null);
        return read(() -> findCell(item));
    }

    private TreeCell<T> findCell(TreeItem<T> item) {
        return delegate.lookupAll(".tree-cell").stream()
                .filter(TreeCell.class::isInstance)
                .map(node -> (TreeCell<T>) node)
                .filter(cell -> !cell.isEmpty() && cell.getTreeItem() == item)
                .findFirst()
                .orElse(null);
    }

    /** Locates a child {@link TreeItem} under a parent by its display value. */
    public TreeItem<T> child(TreeItem<T> parent, String displayName) {
        return read(() -> parent.getChildren().stream()
                .filter(item -> displayName.equals(getDisplay(item.getValue())))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException(
                        "Child '" + displayName + "' not found under " + getDisplay(parent.getValue()))));
    }
}
