package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import org.testfx.api.FxRobot;

/**
 * Typed control POM for a horizontal box of label chips (produced by
 * {@code LabelChipFactory.createAll(labels)}. Provides visibility and
 * truncation state for the strip, plus access to individual chips.
 */
public class LabelChipStripPOM extends AbstractPOM {

    private final HBox delegate;

    protected LabelChipStripPOM(HBox delegate, FxRobot fxRobot) {
        super(delegate, fxRobot);
        this.delegate = delegate;
    }

    /** Resolves a strip container from a scoped root by its fx:id. */
    static LabelChipStripPOM resolve(Parent scopeRoot, String fxId, FxRobot fxRobot) {
        return readOnFx(() -> {
            Node node = scopeRoot.lookup(fxId);
            if (node == null) throw new ElementNotFoundException("No node with fx:id='" + fxId + "' in scope");
            if (!(node instanceof HBox))
                throw new IllegalStateException(fxId + " resolved as " + node.getClass().getSimpleName());
            return new LabelChipStripPOM((HBox) node, fxRobot);
        });
    }

    /** Count of chip children (excludes overflow indicator). */
    public int getChipCount() {
        return read(() -> {
            long count = 0;
            for (var child : delegate.getChildren()) {
                if (child instanceof Label l && !"...".equals(l.getText())) count++;
            }
            return (int) count;
        });
    }

    /** Number of chips currently visible (not hidden by overflow). */
    public int getVisibleChipCount() {
        return read(() -> {
            long count = 0;
            for (var child : delegate.getChildren()) {
                if (child instanceof Label l && !"...".equals(l.getText()) && l.isVisible()) count++;
            }
            return (int) count;
        });
    }

    /** Whether an ellipsis overflow indicator is currently shown. */
    public boolean isTruncated() {
        return read(() -> {
            for (var child : delegate.getChildren()) {
                if (child instanceof Label l && "...".equals(l.getText()) && l.isVisible()) return true;
            }
            return false;
        });
    }

    /** Returns a LabelChipPOM for the first chip in this strip. */
    public LabelChipPOM firstChip() {
        return read(() -> {
            for (var child : delegate.getChildren()) {
                if (child instanceof Label l && !"...".equals(l.getText()))
                    return new LabelChipPOM(l, fxRobot());
            }
            throw new ElementNotFoundException("No chips in strip");
        });
    }

    /** Returns a LabelChipPOM for a specific chip by its display name. */
    public LabelChipPOM chip(String name) {
        return LabelChipPOM.resolve(delegate, name, fxRobot());
    }
}
