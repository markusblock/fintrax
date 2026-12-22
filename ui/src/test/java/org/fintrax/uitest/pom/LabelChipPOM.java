package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;
import org.testfx.api.FxRobot;

/**
 * Typed control POM for a single label chip (the {@link Label} created by
 * {@code LabelChipFactory.create(label)}).
 */
public class LabelChipPOM extends AbstractPOM {

    private final Label delegate;

    protected LabelChipPOM(Label delegate, FxRobot fxRobot) {
        super(delegate, fxRobot);
        this.delegate = delegate;
    }

    /** Resolves a chip from any parent scope using the node's text content as identifier. */
    static LabelChipPOM resolve(Parent scopeRoot, String labelName, FxRobot fxRobot) {
        return readOnFx(() -> {
            var found = scopeRoot.lookupAll(".label-chip").stream()
                    .filter(Label.class::isInstance)
                    .map(n -> (Label) n)
                    .filter(l -> !l.getText().isEmpty() && l.getText().equals(labelName))
                    .findFirst();
            if (found.isEmpty()) throw new ElementNotFoundException("No label chip named: " + labelName);
            return new LabelChipPOM(found.get(), fxRobot);
        });
    }

    // ── Chip info ───────────────────────────────────────────────────────────

    /** Returns the label name displayed on the chip. */
    public String getName() {
        return read(delegate::getText);
    }

    /** Returns the background color of the chip. */
    public Color getColor() {
        return read(() -> {
            var fills = delegate.getBackground().getFills();
            if (fills.isEmpty()) return null;
            var fill = fills.get(0).getFill();
            if (fill instanceof Color c) return c;
            try { return Color.web(fill.toString()); }
            catch (Exception ignored) { return null; }
        });
    }

    // ── Visual state ────────────────────────────────────────────────────────

    /** Returns whether the chip is currently visible and managed. */
    public boolean isVisible() {
        return read(() -> delegate.isVisible() && delegate.isManaged());
    }

    /** Returns true if the chip is truncated (hidden due to overflow). */
    public boolean isTruncated() {
        return !isVisible();
    }
}
