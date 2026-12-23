package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.testfx.api.FxRobot;

import java.util.ArrayList;
import java.util.List;

/**
 * Typed region POM for the transaction details panel
 * ({@code transactionDetailsPanel.fxml}).
 */
public class DetailPanelPOM extends ViewPOM {

    public DetailPanelPOM(Parent scopeRoot, FxRobot fxRobot) {
        super(scopeRoot, fxRobot);
    }

    // ── Open / close state ──────────────────────────────────────────────────

    /** Returns whether the details panel is visible and managed. */
    public boolean isVisible() {
        return read(() -> {
            Node panel = lookup("#detailPanel");
            return panel.isVisible() && panel.isManaged();
        });
    }

    /** Returns whether the details panel is hidden. */
    public boolean isHidden() {
        return !isVisible();
    }

    /** Waits until the details panel becomes visible. */
    public DetailPanelPOM waitUntilVisible() {
        waitFor(this::isVisible);
        return this;
    }

    /** Waits until the details panel is hidden. */
    public DetailPanelPOM waitUntilHidden() {
        waitFor(this::isHidden);
        return this;
    }

    /** Clicks the close button in the panel header. */
    public DetailPanelPOM close() {
        interact(() -> typed("#detailCloseButton", Button.class).fire());
        return this;
    }

    public DetailPanelPOM toggle() {
        interact(() -> typed("#detailToggleButton", Button.class).fire());
        return this;
    }

    // ── Property values ─────────────────────────────────────────────────────

    public String amount()                    { return labelText("#amountValue"); }
    public String balance()                   { return labelText("#balanceValue"); }
    public String category()                  { return labelText("#categoryValue"); }
    public String note()                      { return labelText("#noteValue"); }
    public String bookingDate()               { return labelText("#bookingDateValue"); }
    public String valueDate()                 { return labelText("#valueDateValue"); }
    public String account()                   { return labelText("#accountValue"); }
    public String transactionType()           { return labelText("#transactionTypeValue"); }
    public String payee()                     { return labelText("#payeeValue"); }
    public String originalPayee()             { return labelText("#originalPayeeValue"); }
    public String purpose()                   { return labelText("#purposeValue"); }
    public String bookingStatus()             { return labelText("#bookingStatusValue"); }
    public String endToEndId()                { return labelText("#endToEndIdValue"); }
    public String mandateId()                 { return labelText("#mandateIdValue"); }
    public String creditorId()                { return labelText("#creditorIdValue"); }
    public String customerReference()         { return labelText("#customerReferenceValue"); }
    public String primanota()                 { return labelText("#primanotaValue"); }
    public String gvCode()                    { return labelText("#gvCodeValue"); }

    /** Returns whether the booking status badge shows the booked style. */
    public boolean isBooked() {
        return read(() -> typed("#bookingStatusValue", Label.class).getStyleClass().contains("booked"));
    }

    /** Returns whether the booking status badge shows the pending style. */
    public boolean isPending() {
        return read(() -> typed("#bookingStatusValue", Label.class).getStyleClass().contains("pending"));
    }

    public boolean hasNoEditableFieldsOrSaveAction() {
        return read(() -> List.of("#payeeField", "#noteArea", "#detailCategoryButton",
                        "#detailLabelsButton", "#detailSaveButton").stream()
                .noneMatch(selector -> scope().lookup(selector) != null));
    }

    public boolean propertyIsVisible(String property) {
        return read(() -> {
            Node key = lookup(propertyId(property, "Key"));
            Node value = lookup(propertyId(property, "Value"));
            return key.isVisible() && key.isManaged() && value.isVisible() && value.isManaged();
        });
    }

    public boolean propertyIsEmpty(String property) {
        return read(() -> {
            Node value = lookup(propertyId(property, "Value"));
            if (value instanceof Labeled labeled) return labeled.getText().isEmpty();
            if (value instanceof FlowPane flowPane) return flowPane.getChildren().isEmpty();
            throw new IllegalArgumentException("Unsupported detail property: " + property);
        });
    }

    public int propertyLabelColumn(String property) {
        return read(() -> GridPane.getColumnIndex(typed(propertyId(property, "Key"), Node.class)));
    }

    public int propertyValueColumn(String property) {
        return read(() -> GridPane.getColumnIndex(typed(propertyId(property, "Value"), Node.class)));
    }

    public boolean propertyLabelWraps(String property) {
        return read(() -> typed(propertyId(property, "Key"), Label.class).isWrapText());
    }

    public String propertyLabelText(String property) {
        return read(() -> typed(propertyId(property, "Key"), Label.class).getText());
    }

    public boolean viewportFitsContent() {
        return read(() -> {
            ScrollPane viewport = typed("#detailScrollPane", ScrollPane.class);
            GridPane form = typed("#detailForm", GridPane.class);
            double width = viewport.getViewportBounds().getWidth();
            return width > 0 && viewport.getViewportBounds().getHeight() + 1 >= form.prefHeight(width);
        });
    }

    public double panelHeight() {
        return read(() -> lookup("#detailPanel").getBoundsInParent().getHeight());
    }

    public String sizingMetrics() {
        return read(() -> {
            ScrollPane viewport = typed("#detailScrollPane", ScrollPane.class);
            GridPane form = typed("#detailForm", GridPane.class);
            SplitPane splitPane = typed("#transactionSplitPane", SplitPane.class);
            VBox panel = typed("#detailPanel", VBox.class);
            double width = viewport.getViewportBounds().getWidth();
            double[] dividers = splitPane.getDividerPositions();
            String divider = dividers.length == 0 ? "none" : Double.toString(dividers[0]);
            return "splitPane=" + splitPane.getWidth() + "x" + splitPane.getHeight()
                    + ", divider=" + divider
                    + ", viewport=" + width + "x" + viewport.getViewportBounds().getHeight()
                    + ", contentPrefHeight=" + form.prefHeight(width)
                    + ", viewportPrefHeight=" + viewport.getPrefViewportHeight()
                    + ", panelHeight=" + panel.getBoundsInParent().getHeight()
                    + ", panelPrefHeight=" + panel.prefHeight(-1);
        });
    }

    // ── Labels ──────────────────────────────────────────────────────────────

    /** Returns the label chips displayed in the details panel. */
    public List<LabelChipPOM> labelChips() {
        return read(() -> {
            List<LabelChipPOM> chips = new ArrayList<>();
            for (Node child : typed("#labelsValue", FlowPane.class).getChildren()) {
                if (child instanceof Label label) chips.add(new LabelChipPOM(label, fxRobot()));
            }
            return List.copyOf(chips);
        });
    }

    /** Returns the displayed label names in order. */
    public List<String> labelNames() {
        return labelChips().stream().map(LabelChipPOM::getName).toList();
    }

    // ── Additional information ──────────────────────────────────────────────

    /** Returns whether the additional-information section is expanded. */
    public boolean isAdditionalInformationExpanded() {
        return read(() -> typed("#additionalInformationPane", TitledPane.class).isExpanded());
    }

    /** Expands or collapses the additional-information section. */
    public DetailPanelPOM setAdditionalInformationExpanded(boolean expanded) {
        interact(() -> typed("#additionalInformationPane", TitledPane.class).setExpanded(expanded));
        return this;
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private String labelText(String fxId) {
        return read(() -> typed(fxId, Label.class).getText());
    }

    private static String propertyId(String property, String suffix) {
        return "#" + property + suffix;
    }
}
