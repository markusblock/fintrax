package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TableRow;
import javafx.application.Platform;
import javafx.stage.Window;
import org.fintrax.model.Rule;
import org.testfx.api.FxRobot;

import java.util.List;
import java.util.Arrays;

/** POM for rule ordering, selection, search results, and row actions. */
public final class RuleTablePOM extends ViewPOM {
    public RuleTablePOM(Parent viewRoot, FxRobot fxRobot) {
        super(viewRoot, fxRobot);
    }

    public List<String> names() {
        return read(() -> table().getItems().stream().map(Rule::getName).toList());
    }

    public List<Integer> priorities() {
        return read(() -> table().getItems().stream().map(Rule::getPriority).toList());
    }

    public int count() {
        return read(() -> table().getItems().size());
    }

    public Long idForName(String name) {
        return read(() -> rule(name).getId());
    }

    public List<String> columnHeadings() {
        return read(() -> table().getColumns().stream().map(TableColumn::getText).toList());
    }

    public boolean allColumnsSortable() {
        return read(() -> table().getColumns().stream().allMatch(TableColumn::isSortable));
    }

    public double firstColumnMinWidth() {
        return read(() -> table().getColumns().getFirst().getMinWidth());
    }

    public double firstColumnPreferredWidth() {
        return read(() -> table().getColumns().getFirst().getPrefWidth());
    }

    public double firstColumnMaxWidth() {
        return read(() -> table().getColumns().getFirst().getMaxWidth());
    }

    public boolean isClearSearchVisible() {
        return read(() -> typed("#ruleSearchClearButton", javafx.scene.Node.class).isVisible());
    }

    public boolean isSortedByPriorityAscending() {
        return read(() -> !table().getSortOrder().isEmpty()
                && table().getSortOrder().getFirst() == table().getColumns().getFirst()
                && priorities().equals(priorities().stream().sorted().toList()));
    }

    public boolean isSortedByNameAscending() {
        return read(() -> names().equals(names().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()));
    }

    public RuleTablePOM sortByColumn(int columnIndex, TableColumn.SortType sortType) {
        interact(() -> {
            TableColumn<Rule, ?> column = table().getColumns().get(columnIndex);
            column.setSortType(sortType);
            table().getSortOrder().setAll(column);
            table().sort();
        });
        return this;
    }

    public RuleTablePOM sortByNameAscending() {
        return sortByColumn(1, TableColumn.SortType.ASCENDING);
    }

    public boolean isRuleEnabled(String name) {
        TableRow<Rule> row = row(name);
        return read(() -> !row.getStyleClass().contains("disabled-rule-row"));
    }

    public String rowStyle(String ruleName) {
        TableRow<Rule> row = row(ruleName);
        return read(row::getStyle);
    }

    public boolean rowHasStyleClass(String ruleName, String styleClass) {
        TableRow<Rule> row = row(ruleName);
        return read(() -> row.getStyleClass().contains(styleClass));
    }

    public List<String> contextMenuActions(String ruleName) {
        ContextMenu menu = contextMenu(ruleName);
        return read(() -> menu.getItems().stream().map(MenuItem::getText)
                .filter(java.util.Objects::nonNull)
                .toList());
    }

    public boolean isContextMenuActionDisabled(String ruleName, String actionText) {
        ContextMenu menu = contextMenu(ruleName);
        return read(() -> menuItem(menu, actionText).isDisable());
    }

    public RuleTablePOM fireContextMenuAction(String ruleName, String actionText) {
        ContextMenu menu = contextMenu(ruleName);
        fxRobot().interact(() -> menuItem(menu, actionText).fire());
        return this;
    }

    public RuleTablePOM select(String ruleName) {
        interact(() -> table().getSelectionModel().select(rule(ruleName)));
        return this;
    }

    public RuleMergeDialogPOM openMergeDialog(String... sourceNames) {
        if (sourceNames.length == 0) throw new IllegalArgumentException("At least one source rule is required");
        interact(() -> {
            table().getSelectionModel().clearSelection();
            Arrays.stream(sourceNames).map(this::rule).forEach(table().getSelectionModel()::select);
        });
        ContextMenu menu = contextMenu(sourceNames[0]);
        Platform.runLater(() -> menuItem(menu, org.fintrax.config.I18n.get("rules.mergeSelected")).fire());
        waitFor(() -> Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(java.util.Objects::nonNull)
                .map(javafx.scene.Scene::getRoot)
                .anyMatch(root -> root.lookup("#mergeRulesContinue") != null));
        return RuleMergeDialogPOM.resolve(fxRobot());
    }

    public Long selectedRuleId() {
        return read(() -> {
            Rule selected = table().getSelectionModel().getSelectedItem();
            return selected == null ? null : selected.getId();
        });
    }

    private TableView<Rule> table() {
        return typed("#ruleTable", TableView.class);
    }

    private Rule rule(String name) {
        return table().getItems().stream()
                .filter(candidate -> name.equals(candidate.getName()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Rule not displayed: " + name));
    }

    private TableRow<Rule> row(String name) {
        Rule rule = read(() -> rule(name));
        interact(() -> table().scrollTo(rule));
        waitFor(() -> read(() -> findRow(rule) != null));
        return read(() -> findRow(rule));
    }

    private ContextMenu contextMenu(String name) {
        TableRow<Rule> row = row(name);
        ContextMenu menu = read(row::getContextMenu);
        if (menu == null) throw new ElementNotFoundException("Rule row has no context menu: " + name);
        return menu;
    }

    @SuppressWarnings("unchecked")
    private TableRow<Rule> findRow(Rule rule) {
        return (TableRow<Rule>) table().lookupAll(".table-row-cell").stream()
                .filter(TableRow.class::isInstance)
                .map(TableRow.class::cast)
                .filter(candidate -> !candidate.isEmpty() && candidate.getItem() == rule)
                .findFirst()
                .orElse(null);
    }

    private static MenuItem menuItem(ContextMenu menu, String text) {
        return menu.getItems().stream()
                .filter(item -> text.equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Rule action not found: " + text));
    }
}
