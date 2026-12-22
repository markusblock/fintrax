package org.fintrax.uitest.pom;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.geometry.Bounds;
import org.testfx.api.FxRobot;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.event.Event;
import org.fintrax.config.I18n;
import org.kordamp.ikonli.javafx.FontIcon;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Typed region POM for the {@code TransactionFilterPanel}. Composes the
 * {@link SearchFieldPOM} and {@link DropdownPickerPOM} controls and exposes
 * filter actions and state reads scoped to the loaded view root.
 */
public class FilterPanelPOM extends ViewPOM {

    private final SearchFieldPOM searchField;
    private final DropdownPickerPOM picker;

    public FilterPanelPOM(Parent scopeRoot, FxRobot fxRobot) {
        super(scopeRoot, fxRobot);
        this.searchField = SearchFieldPOM.resolve(scopeRoot, "#searchField", fxRobot);
        this.picker = new DropdownPickerPOM(scopeRoot, fxRobot);
    }

    // ── Search ──────────────────────────────────────────────────────────────

    /** Returns the embedded search field POM. */
    public SearchFieldPOM search() {
        return searchField;
    }

    /** Returns the dropdown picker popup POM used by category/label filters. */
    public DropdownPickerPOM picker() {
        return picker;
    }

    // ── Expand / collapse ───────────────────────────────────────────────────

    /** Expands the additional-filters section. */
    public FilterPanelPOM expand() {
        if (isCollapsed()) interact(() -> button("#toggleAdditionalFiltersButton").fire());
        return this;
    }

    /** Collapses the additional-filters section. */
    public FilterPanelPOM collapse() {
        if (isExpanded()) interact(() -> button("#toggleAdditionalFiltersButton").fire());
        return this;
    }

    /** Toggles the additional-filters section. */
    public FilterPanelPOM toggleAdditionalFilters() {
        interact(() -> button("#toggleAdditionalFiltersButton").fire());
        return this;
    }

    /** Returns whether the additional filters are currently visible. */
    public boolean isExpanded() {
        return read(() -> {
            Node gridPane = lookup("#additionalFilters");
            return gridPane.isVisible() && gridPane.isManaged();
        });
    }

    /** Returns whether the additional filters are currently hidden. */
    public boolean isCollapsed() {
        return !isExpanded();
    }

    /** Returns whether the collapsed additional-filter section is visible. */
    public boolean areAdditionalFiltersVisible() {
        return read(() -> lookup("#additionalFilters").isVisible());
    }

    /** Returns whether the main transaction search field is visible. */
    public boolean isSearchVisible() {
        return read(() -> textField("#searchField").isVisible());
    }

    /** Focuses the transaction search field, dismissing any open picker. */
    public FilterPanelPOM focusSearchField() {
        fxRobot().clickOn(textField("#searchField"));
        return this;
    }

    /** Sends an outside press to the search field so an open popup can dismiss. */
    public FilterPanelPOM pressSearchFieldOutsidePicker() {
        TextField search = textField("#searchField");
        MouseEvent pressed = new MouseEvent(MouseEvent.MOUSE_PRESSED,
                1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false,
                true, false, false, true, false, true,
                new PickResult(search, 1, 1));
        fxRobot().interact(() -> Event.fireEvent(search, pressed));
        return this;
    }

    /** Returns whether the date preset selector is visible. */
    public boolean isDatePresetVisible() {
        return read(() -> comboBox("#datePresetFilter").isVisible());
    }

    public boolean areDateFieldsVisible() {
        return read(() -> datePicker("#fromDateFilter").isVisible()
                && datePicker("#toDateFilter").isVisible());
    }

    public boolean isClearButtonVisible() {
        return read(() -> button("#clearFiltersButton").isVisible());
    }

    public String clearButtonText() {
        return read(() -> button("#clearFiltersButton").getText());
    }

    public String clearButtonAccessibleText() {
        return read(() -> button("#clearFiltersButton").getAccessibleText());
    }

    public String clearButtonIcon() {
        return read(() -> iconLiteral(button("#clearFiltersButton")));
    }

    public boolean isAdditionalFiltersToggleVisible() {
        return read(() -> button("#toggleAdditionalFiltersButton").isVisible());
    }

    public String additionalFiltersToggleText() {
        return read(() -> button("#toggleAdditionalFiltersButton").getText());
    }

    public String additionalFiltersToggleAccessibleText() {
        return read(() -> button("#toggleAdditionalFiltersButton").getAccessibleText());
    }

    public String additionalFiltersToggleIcon() {
        return read(() -> iconLiteral(button("#toggleAdditionalFiltersButton")));
    }

    public boolean filterActionsShareParent() {
        return read(() -> button("#clearFiltersButton").getParent()
                == button("#toggleAdditionalFiltersButton").getParent());
    }

    public FilterButtonLayout labelFilterButtonLayout() {
        return read(() -> {
            Button labelButton = button("#labelFilterButton");
            Button categoryButton = button("#categoryFilter");
            Node dropdownIcon = ((HBox) labelButton.getGraphic()).getChildren().getLast();
            Bounds buttonBounds = labelButton.localToScene(labelButton.getBoundsInLocal());
            Bounds iconBounds = dropdownIcon.localToScene(dropdownIcon.getBoundsInLocal());
            return new FilterButtonLayout(labelButton.getHeight(), categoryButton.getHeight(),
                    buttonBounds.getMaxX() - iconBounds.getMaxX());
        });
    }

    /** Returns the collapsed filter summary text. */
    public String collapsedSummaryText() {
        return read(() -> typed("#collapsedFilterSummary", TextField.class).getText());
    }

    /** Returns whether the collapsed filter summary row is visible. */
    public boolean isCollapsedSummaryVisible() {
        return read(() -> typed("#collapsedFilterSummary", TextField.class).isVisible());
    }

    /** Returns the minimum amount text. */
    public String minAmountText() {
        return read(() -> typed("#minAmountField", TextField.class).getText());
    }

    /** Returns the maximum amount text. */
    public String maxAmountText() {
        return read(() -> typed("#maxAmountField", TextField.class).getText());
    }

    /** Returns whether the clear-filters action is present. */
    public boolean hasClearAction() {
        return tryLookup("#clearFiltersButton").isPresent();
    }

    /** Returns whether the apply-filters action is present. */
    public boolean hasApplyAction() {
        return tryLookup("#applyFiltersButton").isPresent();
    }

    // ── Date filters ────────────────────────────────────────────────────────

    /** Sets the date preset via the combobox. Use preset names like "THIS_YEAR", "ALL_TIME". */
    public FilterPanelPOM setDatePreset(String presetName) {
        int index = read(() -> {
            ComboBox<?> combo = typed("#datePresetFilter", ComboBox.class);
            int i = 0;
            for (Object item : combo.getItems()) {
                if (item != null && item.toString().equals(presetName)) return i;
                i++;
            }
            return -1;
        });
        if (index < 0) throw new IllegalArgumentException("Unknown date preset: " + presetName);
        interact(() -> typed("#datePresetFilter", ComboBox.class).getSelectionModel().select(index));
        return this;
    }

    /** Returns the selected date preset name. */
    public String datePreset() {
        return read(() -> String.valueOf(typed("#datePresetFilter", ComboBox.class).getValue()));
    }

    /** Returns the selected from-date value. */
    public LocalDate fromDate() {
        return read(() -> typed("#fromDateFilter", DatePicker.class).getValue());
    }

    /** Returns the selected to-date value. */
    public LocalDate toDate() {
        return read(() -> typed("#toDateFilter", DatePicker.class).getValue());
    }

    /** Sets the from-date editor text using the current locale's short date format. */
    public FilterPanelPOM setFromDate(LocalDate date) {
        interact(() -> typed("#fromDateFilter", DatePicker.class).getEditor().setText(formatDate(date)));
        return this;
    }

    /** Sets the to-date editor text using the current locale's short date format. */
    public FilterPanelPOM setToDate(LocalDate date) {
        interact(() -> typed("#toDateFilter", DatePicker.class).getEditor().setText(formatDate(date)));
        return this;
    }

    /** Sets both date editor values in one UI interaction. */
    public FilterPanelPOM setDateRange(LocalDate fromDate, LocalDate toDate) {
        interact(() -> {
            typed("#fromDateFilter", DatePicker.class).getEditor().setText(formatDate(fromDate));
            typed("#toDateFilter", DatePicker.class).getEditor().setText(formatDate(toDate));
        });
        return this;
    }

    /** Sets raw editor text on the from-date picker. */
    public FilterPanelPOM setFromDateText(String text) {
        interact(() -> typed("#fromDateFilter", DatePicker.class).getEditor().setText(text));
        return this;
    }

    /** Sets raw editor text on the to-date picker. */
    public FilterPanelPOM setToDateText(String text) {
        interact(() -> typed("#toDateFilter", DatePicker.class).getEditor().setText(text));
        return this;
    }

    /** Returns whether the from-date editor has the invalid-date style. */
    public boolean isFromDateInvalid() {
        return read(() -> typed("#fromDateFilter", DatePicker.class)
                .getEditor().getStyleClass().contains("invalid-date"));
    }

    /** Returns whether the to-date editor has the invalid-date style. */
    public boolean isToDateInvalid() {
        return read(() -> typed("#toDateFilter", DatePicker.class)
                .getEditor().getStyleClass().contains("invalid-date"));
    }

    // ── Amount range ────────────────────────────────────────────────────────

    /** Sets the minimum amount text field. Pass {@code null} to clear. */
    public FilterPanelPOM setMinAmount(BigDecimal amount) {
        interact(() -> typed("#minAmountField", TextField.class)
                .setText(amount != null ? amount.toPlainString() : ""));
        return this;
    }

    /** Clears the minimum amount field. */
    public FilterPanelPOM clearMinAmount() {
        interact(() -> typed("#minAmountField", TextField.class).clear());
        return this;
    }

    /** Sets the maximum amount text field. Pass {@code null} to clear. */
    public FilterPanelPOM setMaxAmount(BigDecimal amount) {
        interact(() -> typed("#maxAmountField", TextField.class)
                .setText(amount != null ? amount.toPlainString() : ""));
        return this;
    }

    /** Clears the maximum amount field. */
    public FilterPanelPOM clearMaxAmount() {
        interact(() -> typed("#maxAmountField", TextField.class).clear());
        return this;
    }

    // ── Account filter ──────────────────────────────────────────────────────

    /** Selects an account by its display text (includes masked IBAN). */
    public FilterPanelPOM selectAccount(String accountText) {
        int index = read(() -> {
            ComboBox<?> combo = typed("#accountFilter", ComboBox.class);
            int i = 0;
            for (Object item : combo.getItems()) {
                if (item != null && item.toString().contains(accountText)) return i;
                i++;
            }
            return -1;
        });
        if (index < 0) throw new ElementNotFoundException("Account not found: " + accountText);
        interact(() -> typed("#accountFilter", ComboBox.class).getSelectionModel().select(index));
        return this;
    }

    // ── Category filter ─────────────────────────────────────────────────────

    /** Returns the current category filter button text. */
    public String categoryFilterText() {
        return read(() -> button("#categoryFilter").getText());
    }

    /** Opens the category picker dropdown. */
    public FilterPanelPOM openCategoryPicker() {
        interact(() -> button("#categoryFilter").fire());
        picker.waitUntilOpen();
        return this;
    }

    /** Opens the category picker, searches for a category name, and selects it with Enter. */
    public FilterPanelPOM selectCategory(String categoryName) {
        openCategoryPicker();
        picker.setSearchText(categoryName);
        picker.waitForOptions();
        picker.pressKeyOnSearch(KeyCode.ENTER);
        return this;
    }

    // ── Label filter ────────────────────────────────────────────────────────

    /** Returns the current label filter button accessible text. */
    public String labelFilterAccessibleText() {
        return read(() -> button("#labelFilterButton").getAccessibleText());
    }

    /** Returns the names of label chips currently displayed on the label filter button. */
    public List<String> selectedLabelNames() {
        return read(() -> {
            List<String> names = new ArrayList<>();
            for (Node child : button("#labelFilterButton").lookupAll(".label-chip")) {
                if (child instanceof Label label) names.add(label.getText());
            }
            return List.copyOf(names);
        });
    }

    /** Opens the label picker dropdown. */
    public FilterPanelPOM openLabelPicker() {
        picker.waitUntilClosed();
        interact(() -> button("#labelFilterButton").fire());
        picker.waitUntilOpen();
        picker.waitForOptions();
        return this;
    }

    /** Toggles the label picker and waits for the resulting popup state. */
    public FilterPanelPOM toggleLabelPicker() {
        boolean wasOpen = picker.isOpen();
        interact(() -> button("#labelFilterButton").fire());
        if (wasOpen) picker.waitUntilClosed();
        else picker.waitUntilOpen();
        return this;
    }

    /** Opens the label picker, checks each listed label, and saves the selection. */
    public FilterPanelPOM selectLabels(Set<String> labelNames) {
        openLabelPicker();
        for (String labelName : labelNames) {
            picker.setOptionChecked(labelName, true);
        }
        picker.save();
        return this;
    }

    // ── Clear all filters ───────────────────────────────────────────────────

    /** Clicks the reset/clear icon button to reset all filter fields. */
    public FilterPanelPOM clearAll() {
        interact(() -> button("#clearFiltersButton").fire());
        return this;
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private static String formatDate(LocalDate date) {
        if (date == null) return "";
        DateTimeFormatter formatter = DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT);
        return date.format(formatter.withLocale(I18n.getCurrentLocale()));
    }

    private static String iconLiteral(Button button) {
        return button.getGraphic() instanceof FontIcon icon ? icon.getIconLiteral() : null;
    }

    public record FilterButtonLayout(double labelHeight, double categoryHeight, double dropdownRightGap) { }
}
