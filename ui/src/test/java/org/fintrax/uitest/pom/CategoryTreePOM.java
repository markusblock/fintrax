package org.fintrax.uitest.pom;

import javafx.event.Event;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import org.fintrax.config.I18n;
import org.testfx.api.FxRobot;

import java.util.List;

/**
 * Typed region POM for the classifications category/label tree, including the
 * classification search field and tree-cell interactions.
 */
public class CategoryTreePOM extends ViewPOM {

    private final SearchFieldPOM search;
    private final TreeViewPOM<String> tree;

    public CategoryTreePOM(Parent scopeRoot, FxRobot fxRobot) {
        super(scopeRoot, fxRobot);
        this.search = SearchFieldPOM.resolve(scopeRoot, "#classificationSearchField", fxRobot);
        this.tree = new TreeViewPOM<>(typed("#classificationTree", javafx.scene.control.TreeView.class), fxRobot);
    }

    // ── Composed controls ───────────────────────────────────────────────────

    /** Returns the classification search field embedded above the tree. */
    public SearchFieldPOM search() {
        return search;
    }

    // ── Tree structure ──────────────────────────────────────────────────────

    /** Returns the synthetic tree root. */
    public TreeItem<String> rootItem() {
        return tree.root();
    }

    /** Returns the "Categories" root node. */
    public TreeItem<String> categoriesRoot() {
        return childItem(rootItem(), I18n.get("classifications.categoriesRoot"));
    }

    /** Returns the "Labels" root node. */
    public TreeItem<String> labelsRoot() {
        return childItem(rootItem(), I18n.get("classifications.labelsRoot"));
    }

    /** Returns a child item by exact display value. */
    public TreeItem<String> childItem(TreeItem<String> parent, String displayName) {
        return tree.child(parent, displayName);
    }

    /** Returns a category item under the "Categories" root. */
    public TreeItem<String> categoryItem(String categoryName) {
        return childItem(categoriesRoot(), categoryName);
    }

    /** Returns a label item under the "Labels" root. */
    public TreeItem<String> labelItem(String labelName) {
        return childItem(labelsRoot(), labelName);
    }

    /** Returns the display values of an item's children in order. */
    public List<String> childValues(TreeItem<String> parent) {
        return read(() -> parent.getChildren().stream().map(TreeItem::getValue).toList());
    }

    /** Returns whether an item is expanded. */
    public boolean isExpanded(TreeItem<String> item) {
        return tree.isExpanded(item);
    }

    /** Expands an item. */
    public CategoryTreePOM expand(TreeItem<String> item) {
        tree.expand(item);
        return this;
    }

    /** Collapses an item. */
    public CategoryTreePOM collapse(TreeItem<String> item) {
        tree.collapse(item);
        return this;
    }

    // ── Selection ───────────────────────────────────────────────────────────

    /** Selects a concrete tree item. */
    public CategoryTreePOM selectItem(TreeItem<String> item) {
        tree.selectItem(item);
        return this;
    }

    /** Selects a category under the "Categories" root. */
    public CategoryTreePOM selectCategory(String categoryName) {
        return selectItem(categoryItem(categoryName));
    }

    /** Selects a label under the "Labels" root. */
    public CategoryTreePOM selectLabel(String labelName) {
        return selectItem(labelItem(labelName));
    }

    /** Selects the "Categories" root node. */
    public CategoryTreePOM selectCategoriesRoot() {
        return selectItem(categoriesRoot());
    }

    /** Selects the "Labels" root node. */
    public CategoryTreePOM selectLabelsRoot() {
        return selectItem(labelsRoot());
    }

    /** Returns the currently selected tree item. */
    public TreeItem<String> selectedItem() {
        return tree.getSelectedItem();
    }

    // ── Tree cells and interactions ─────────────────────────────────────────

    /** Returns the rendered tree cell for an item, waiting for it to appear. */
    public TreeCell<String> cellFor(TreeItem<String> item) {
        return tree.cellFor(item);
    }

    /** Double-clicks a tree item's cell. */
    public CategoryTreePOM doubleClickItem(TreeItem<String> item) {
        TreeCell<String> cell = cellFor(item);
        fireDoubleClick(cell);
        return this;
    }

    /** Double-clicks a category cell to open its editor. */
    public CategoryTreePOM doubleClickCategory(String categoryName) {
        return doubleClickItem(categoryItem(categoryName));
    }

    /** Double-clicks a label cell to open its editor. */
    public CategoryTreePOM doubleClickLabel(String labelName) {
        return doubleClickItem(labelItem(labelName));
    }

    /** Requests the context menu on a tree item's cell. */
    public CategoryTreePOM rightClickItem(TreeItem<String> item) {
        TreeCell<String> cell = cellFor(item);
        interact(() -> Event.fireEvent(cell, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 0, 0, false,
                new PickResult(cell, 1, 1))));
        return this;
    }

    /** Returns the context menu attached to an item's cell. */
    public ContextMenu contextMenu(TreeItem<String> item) {
        TreeCell<String> cell = cellFor(item);
        return read(cell::getContextMenu);
    }

    /** Finds a context menu item by its node id, e.g. {@code editNodeMenuItem}. */
    public MenuItem contextMenuItem(TreeItem<String> item, String menuItemId) {
        return read(() -> contextMenu(item).getItems().stream()
                .filter(entry -> menuItemId.equals(entry.getId()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException(
                        "Context menu item not found: #" + menuItemId)));
    }

    /** Returns whether a context menu item is disabled. */
    public boolean isContextMenuItemDisabled(TreeItem<String> item, String menuItemId) {
        return read(() -> contextMenuItem(item, menuItemId).isDisable());
    }

    /** Fires a context menu item by its node id. */
    public CategoryTreePOM fireContextMenuAction(TreeItem<String> item, String menuItemId) {
        MenuItem menuItem = contextMenuItem(item, menuItemId);
        interact(menuItem::fire);
        return this;
    }

    /** Returns the label chip rendered in a label item's cell. */
    public LabelChipPOM labelChip(TreeItem<String> item) {
        TreeCell<String> cell = cellFor(item);
        Label label = read(() -> cell.getGraphic() instanceof Label labelGraphic ? labelGraphic : null);
        if (label == null) throw new ElementNotFoundException("No label chip for item: " + item.getValue());
        return new LabelChipPOM(label, fxRobot());
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private void fireDoubleClick(TreeCell<String> cell) {
        interact(() -> Event.fireEvent(cell, new MouseEvent(MouseEvent.MOUSE_CLICKED,
                1, 1, 1, 1, MouseButton.PRIMARY, 2,
                false, false, false, false,
                false, false, false, true, false, true,
                new PickResult(cell, 1, 1))));
    }
}
