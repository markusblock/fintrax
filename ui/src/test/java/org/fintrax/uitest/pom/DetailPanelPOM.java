package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.FlowPane;

import java.util.ArrayList;
import java.util.List;

/**
 * Typed region POM for the transaction details panel
 * ({@code transactionDetailsPanel.fxml}).
 */
public class DetailPanelPOM extends ViewPOM {

    public DetailPanelPOM(Parent scopeRoot) {
        super(scopeRoot);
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

    // ── Labels ──────────────────────────────────────────────────────────────

    /** Returns the label chips displayed in the details panel. */
    public List<LabelChipPOM> labelChips() {
        return read(() -> {
            List<LabelChipPOM> chips = new ArrayList<>();
            for (Node child : typed("#labelsValue", FlowPane.class).getChildren()) {
                if (child instanceof Label label) chips.add(new LabelChipPOM(label));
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
}
