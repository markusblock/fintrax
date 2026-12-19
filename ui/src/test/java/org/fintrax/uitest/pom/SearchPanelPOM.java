package org.fintrax.uitest.pom;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Typed control POM for the {@code TransactionFilterPanel}. Composes
 * reusable child POMs (e.g. {@link SearchFieldPOM}) and delegates all
 * search operations through them. All other filter controls are accessed
 * directly via scoped lookup.
 */
public class SearchPanelPOM extends AbstractPOM {

    private final Parent scopeRoot;
    private final SearchFieldPOM searchField;

    // ── Constructors ────────────────────────────────────────────────────────

    /** Wraps any node containing the standard filter panel fx:id hierarchy. */
    protected SearchPanelPOM(Parent scopeRoot) {
        this.scopeRoot = scopeRoot;
        this.searchField = SearchFieldPOM.resolve(scopeRoot, "#searchField");
    }

    // ── Search delegation ───────────────────────────────────────────────────

    /** Returns the embedded {@link SearchFieldPOM} for direct interaction. */
    public SearchFieldPOM search() {
        return searchField;
    }

    // ── Expand / collapse ───────────────────────────────────────────────────

    /** Expands the additional-filters section by clicking the toggle button. */
    public void expand() {
        interact(() -> {
            resolve("#toggleAdditionalFiltersButton", Button.class).fire();
            sleep(50);
        });
    }

    /** Collapses the additional-filters section by clicking the toggle button. */
    public void collapse() {
        interact(() -> {
            resolve("#toggleAdditionalFiltersButton", Button.class).fire();
            sleep(50);
        });
    }

    /** Returns whether the additional filters are currently visible. */
    public boolean isExpanded() {
        Node gridPane = scopeRoot.lookup("#additionalFilters");
        if (gridPane == null) return false;
        return gridPane.isVisible() && gridPane.isManaged();
    }

    /** Returns whether the additional filters are currently hidden. */
    public boolean isCollapsed() {
        return !isExpanded();
    }

    // ── Date filters ────────────────────────────────────────────────────────

    /** Sets the date preset via the combobox. Use presets like "THIS_YEAR", "ALL_TIME", etc. */
    public void setDatePreset(String presetName) {
        ComboBox<?> combo = resolve("#datePresetFilter", ComboBox.class);
        int index = findItemIndex(combo, presetName);
        if (index < 0) throw new IllegalArgumentException("Unknown date preset: " + presetName);
        interact(() -> combo.getSelectionModel().select(index));
    }

    /** Sets the from-date picker value. */
    public void setFromDate(LocalDate date) {
        DatePicker picker = resolve("#fromDateFilter", DatePicker.class);
        interact(() -> {
            picker.setValue(date);
            picker.getEditor().setText(formatDate(date));
        });
    }

    /** Sets the to-date picker value. */
    public void setToDate(LocalDate date) {
        DatePicker picker = resolve("#toDateFilter", DatePicker.class);
        interact(() -> {
            picker.setValue(date);
            picker.getEditor().setText(formatDate(date));
        });
    }

    // ── Amount range ────────────────────────────────────────────────────────

    /** Sets the minimum amount text field. Pass {@code null} to clear. */
    public void setMinAmount(BigDecimal amount) {
        TextField field = resolve("#minAmountField", TextField.class);
        interact(() -> field.setText(amount != null ? amount.toPlainString() : ""));
    }

    /** Clears the minimum amount field. */
    public void clearMinAmount() {
        interact(() -> resolve("#minAmountField", TextField.class).clear());
    }

    /** Sets the maximum amount text field. Pass {@code null} to clear. */
    public void setMaxAmount(BigDecimal amount) {
        TextField field = resolve("#maxAmountField", TextField.class);
        interact(() -> field.setText(amount != null ? amount.toPlainString() : ""));
    }

    /** Clears the maximum amount field. */
    public void clearMaxAmount() {
        interact(() -> resolve("#maxAmountField", TextField.class).clear());
    }

    // ── Account filter ──────────────────────────────────────────────────────

    /** Selects an account by its display text (includes masked IBAN). */
    public void selectAccount(String accountText) {
        ComboBox<?> combo = resolve("#accountFilter", ComboBox.class);
        int index = findItemIndex(combo, accountText);
        if (index < 0) throw new ElementNotFoundException("Account not found: " + accountText);
        interact(() -> combo.getSelectionModel().select(index));
    }

    // ── Category filter ─────────────────────────────────────────────────────

    /** Opens the category picker dropdown and selects a category by name. */
    public void selectCategory(String categoryName) {
        interact(() -> {
            Button catButton = resolve("#categoryFilter", Button.class);
            catButton.fire();
            WaitForPickerVisible();

            TextField search = resolve("#pickerSearch", TextField.class);
            ListView<?> options = resolve("#pickerList", ListView.class);
            search.setText(categoryName);

            waitFor(() -> options.getItems().size() >= 1, defaultTimeout());
            Event.fireEvent(search, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false));
        });
    }

    // ── Label filter ────────────────────────────────────────────────────────

    /** Opens the label picker, checks each listed label by name, and closes the dropdown. */
    public void selectLabels(Set<String> labelNames) {
        interact(() -> {
            Button labelButton = resolve("#labelFilterButton", Button.class);
            labelButton.fire();
            WaitForPickerVisible();

            TextField search = resolve("#pickerSearch", TextField.class);
            ListView<?> options = resolve("#pickerList", ListView.class);
            search.setText("");
            waitFor(() -> options.getItems().size() > 0, defaultTimeout());

            for (String labelName : labelNames) {
                checkLabelInList(options, labelName);
            }
            // Close the picker by firing the same button again
            labelButton.fire();
        });
    }

    // ── Clear all filters ───────────────────────────────────────────────────

    /** Clicks the reset/clear icon button to reset all filter fields. */
    public void clearAll() {
        interact(() -> resolve("#clearFiltersButton", Button.class).fire());
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private int findItemIndex(ComboBox<?> combo, String text) {
        int idx = 0;
        for (Object item : combo.getItems()) {
            if (item != null && item.toString().contains(text)) return idx;
            idx++;
        }
        return -1;
    }

    @SuppressWarnings("unchecked")
    private <T> T resolve(String fxId, Class<T> type) {
        Node node = scopeRoot.lookup(fxId);
        if (node == null) throw new ElementNotFoundException("No node with fx:id='" + fxId + "' in scope");
        if (!type.isInstance(node))
            throw new IllegalStateException(fxId + " resolved as " + node.getClass().getSimpleName());
        return type.cast(node);
    }

    private void sleep(int ms) {
        try { Thread.sleep(ms); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private void WaitForPickerVisible() {
        waitFor(() -> Optional.ofNullable(scopeRoot.lookup("#pickerSearch")).isPresent(), defaultTimeout());
    }

    private void checkLabelInList(ListView<?> options, String labelName) {
        var cell = options.lookupAll(".list-cell").stream()
                .filter(javafx.scene.control.ListCell.class::isInstance)
                .map(n -> (javafx.scene.control.ListCell<?>) n)
                .filter(c -> !c.isEmpty())
                .filter(c -> c.getItem() != null && c.getItem().toString().contains(labelName))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Label not found: " + labelName));

        javafx.scene.Node graphic = cell.getGraphic();
        if (graphic instanceof HBox hbox) {
            var checkbox = hbox.getChildren().stream()
                    .filter(javafx.scene.control.CheckBox.class::isInstance)
                    .map(n -> (javafx.scene.control.CheckBox) n)
                    .findFirst();
            checkbox.ifPresent(cb -> cb.setSelected(true));
        }
    }

    private static String formatDate(LocalDate date) {
        if (date == null) return "";
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofLocalizedDate(
                java.time.format.FormatStyle.SHORT);
        return date.format(f.withLocale(java.util.Locale.getDefault()));
    }
}
