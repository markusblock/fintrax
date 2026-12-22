package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import org.testfx.api.FxRobot;

/**
 * Typed control POM for a search field with an optional clear button overlay.
 * Used by search fields such as {@code #classificationSearchField} and {@code #ruleSearchField}.
 */
public class SearchFieldPOM extends AbstractPOM {

    private final TextField delegate;
    private final Button clearButton;

    protected SearchFieldPOM(TextField delegate, FxRobot fxRobot, Button clearButton) {
        super(delegate, fxRobot);
        this.delegate = delegate;
        this.clearButton = clearButton;
    }

    /** Resolves a search field and its associated clear button from a scoped root. */
    static SearchFieldPOM resolve(Parent scopeRoot, String fxId, FxRobot fxRobot) {
        return readOnFx(() -> {
            Node node = scopeRoot.lookup(fxId);
            if (node == null) throw new ElementNotFoundException("No node with fx:id='" + fxId + "' in scope");
            if (!(node instanceof TextField))
                throw new IllegalStateException(fxId + " resolved as " + node.getClass().getSimpleName());

            TextField textField = (TextField) node;
            String clearFxId = clearButtonForSearchField(fxId);
            Node clearNode = clearFxId != null ? scopeRoot.lookup(clearFxId) : null;
            Button clearButton = clearNode instanceof Button button ? button : null;
            return new SearchFieldPOM(textField, fxRobot, clearButton);
        });
    }

    private static String clearButtonForSearchField(String searchFxId) {
        // Removes trailing "Field" and appends "ClearButton".
        // Examples: #classificationSearchField → #classificationSearchClearButton
        String stripped = searchFxId.endsWith("Field") ? searchFxId.substring(0, searchFxId.length() - 5) : searchFxId;
        if (stripped.equals(searchFxId)) return null; // no transformation possible
        return stripped + "ClearButton";
    }

    /** Returns whether this field has an associated clear button visible. */
    public boolean hasClearButton() {
        return read(() -> clearButton != null && clearButton.isVisible());
    }

    // ── Text operations ─────────────────────────────────────────────────────

    /** Sets the text in the search field. */
    public SearchFieldPOM setText(String text) {
        interact(() -> delegate.setText(text));
        return this;
    }

    /** Returns the current text in the search field. */
    public String getText() {
        return read(delegate::getText);
    }

    // ── Clear operation ─────────────────────────────────────────────────────

    /** Clears the field by clicking its clear button if present, otherwise delegates directly. */
    public SearchFieldPOM clear() {
        if (clearButton != null) {
            interact(clearButton::fire);
        } else {
            interact(delegate::clear);
        }
        return this;
    }

    /** Clears without interacting with the clear button — useful when no clear button exists. */
    public SearchFieldPOM clearDirect() {
        interact(delegate::clear);
        return this;
    }
}
