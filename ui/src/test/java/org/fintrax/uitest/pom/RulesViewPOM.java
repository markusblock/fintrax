package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import org.testfx.api.FxRobot;
import javafx.scene.control.TableView;
import org.fintrax.model.Rule;
import org.fintrax.model.Transaction;
import javafx.stage.Window;
import javafx.application.Platform;
import java.util.List;

/** View POM for rules and its transaction filters. */
public class RulesViewPOM extends ViewPOM {
    private final SearchFieldPOM ruleSearch;

    public RulesViewPOM(Parent viewRoot, FxRobot fxRobot) {
        super(viewRoot, fxRobot);
        this.ruleSearch = SearchFieldPOM.resolve(viewRoot, "#ruleSearchField", fxRobot);
    }

    public FilterPanelPOM filters() {
        return new FilterPanelPOM(scope(), fxRobot());
    }

    public SearchFieldPOM ruleSearch() {
        return ruleSearch;
    }

    public RuleTablePOM rules() {
        return new RuleTablePOM(scope(), fxRobot());
    }

    public TransactionTablePOM transactions() {
        return new TransactionTablePOM(scope(), fxRobot(), "ruleTransactionsTable");
    }

    public boolean isDetailPanelVisible() {
        return read(() -> typed("#detailPanel", javafx.scene.Node.class).isVisible());
    }

    public List<String> toolbarActionTexts() {
        return read(() -> scope().lookupAll(".view-header .button").stream()
                .filter(javafx.scene.control.Button.class::isInstance)
                .map(javafx.scene.control.Button.class::cast)
                .map(javafx.scene.control.Button::getText)
                .toList());
    }

    public RulesViewPOM scrollToTransaction(Transaction transaction) {
        interact(() -> {
            @SuppressWarnings("unchecked")
            TableView<Transaction> table = (TableView<Transaction>) typed("#ruleTransactionsTable", TableView.class);
            int index = table.getItems().stream()
                    .map(Transaction::getId)
                    .toList()
                    .indexOf(transaction.getId());
            if (index < 0) throw new ElementNotFoundException("Transaction not displayed: " + transaction.getId());
            table.scrollTo(index);
        });
        return this;
    }

    @SuppressWarnings("unchecked")
    public RulesViewPOM selectRule(Long ruleId) {
        interact(() -> {
            TableView<Rule> table = (TableView<Rule>) typed("#ruleTable", TableView.class);
            Rule rule = table.getItems().stream()
                    .filter(candidate -> ruleId.equals(candidate.getId()))
                    .findFirst()
                    .orElseThrow(() -> new ElementNotFoundException("Rule not displayed: " + ruleId));
            table.getSelectionModel().select(rule);
        });
        return this;
    }

    public Long selectedRuleId() {
        return read(() -> {
            Object selected = typed("#ruleTable", TableView.class).getSelectionModel().getSelectedItem();
            return selected instanceof Rule rule ? rule.getId() : null;
        });
    }

    public String ruleNameSummary() {
        return read(() -> typed("#ruleNameSummary", javafx.scene.control.Labeled.class).getText());
    }

    public String ruleConditionsSummary() {
        return read(() -> typed("#ruleConditionsSummary", javafx.scene.control.Labeled.class).getText());
    }

    public String ruleActionsSummary() {
        return read(() -> typed("#ruleActionsSummary", javafx.scene.control.Labeled.class).getText());
    }

    public String ruleMatchSummary() {
        return read(() -> typed("#ruleMatchSummary", javafx.scene.control.Labeled.class).getText());
    }

    public String ruleConflictSummary() {
        return read(() -> typed("#ruleConflictSummary", javafx.scene.control.Labeled.class).getText());
    }

    public boolean isRuleConflictSummaryVisible() {
        return read(() -> typed("#ruleConflictSummary", javafx.scene.Node.class).isVisible());
    }

    public RuleEditorDialogPOM openEditRuleDialog(Long ruleId) {
        Rule rule = findRule(ruleId);
        fxRobot().doubleClickOn(ruleRow(rule));
        waitForRuleEditor();
        return RuleEditorDialogPOM.resolve(fxRobot());
    }

    public RuleEditorDialogPOM openEditRuleDialogFromContextMenu(Long ruleId) {
        Rule rule = findRule(ruleId);
        var row = ruleRow(rule);
        Platform.runLater(() -> row.getContextMenu().getItems().stream()
                .filter(item -> org.fintrax.config.I18n.get("button.edit").equals(item.getText()))
                .findFirst()
                .orElseThrow(() -> new ElementNotFoundException("Edit action not found for rule: " + ruleId))
                .fire());
        waitForRuleEditor();
        return RuleEditorDialogPOM.resolve(fxRobot());
    }

    private Rule findRule(Long ruleId) {
        return read(() -> {
            @SuppressWarnings("unchecked")
            TableView<Rule> table = (TableView<Rule>) typed("#ruleTable", TableView.class);
            return table.getItems().stream()
                    .filter(candidate -> ruleId.equals(candidate.getId()))
                    .findFirst()
                    .orElseThrow(() -> new ElementNotFoundException("Rule not displayed: " + ruleId));
        });
    }

    private javafx.scene.control.TableRow<Rule> ruleRow(Rule rule) {
        @SuppressWarnings("unchecked")
        TableView<Rule> table = (TableView<Rule>) typed("#ruleTable", TableView.class);
        interact(() -> table.scrollTo(rule));
        waitFor(() -> table.lookupAll(".table-row-cell").stream()
                .filter(javafx.scene.control.TableRow.class::isInstance)
                .map(javafx.scene.control.TableRow.class::cast)
                .anyMatch(row -> !row.isEmpty() && row.getItem() == rule));
        return read(() -> (javafx.scene.control.TableRow<Rule>) table.lookupAll(".table-row-cell").stream()
                .filter(javafx.scene.control.TableRow.class::isInstance)
                .map(javafx.scene.control.TableRow.class::cast)
                .filter(row -> !row.isEmpty() && row.getItem() == rule)
                .findFirst().orElseThrow());
    }

    private void waitForRuleEditor() {
        waitFor(() -> Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(java.util.Objects::nonNull)
                .map(javafx.scene.Scene::getRoot)
                .anyMatch(root -> root.lookup("#ruleNameField") != null));
    }

    /** Opens the rule-review dialog and waits until its table is available. */
    public RuleReviewDialogPOM openReviewDialog() {
        Platform.runLater(() -> button("#applyAllButton").fire());
        waitFor(() -> reviewDialogRoot() != null);
        return reviewDialog();
    }

    /** Returns the currently open rule-review dialog. */
    public RuleReviewDialogPOM reviewDialog() {
        Parent dialogRoot = read(this::reviewDialogRoot);
        if (dialogRoot == null) throw new ElementNotFoundException("Rule review dialog is not open");
        return new RuleReviewDialogPOM(dialogRoot, fxRobot());
    }

    private Parent reviewDialogRoot() {
        return Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(java.util.Objects::nonNull)
                .map(javafx.scene.Scene::getRoot)
                .filter(Parent.class::isInstance)
                .map(Parent.class::cast)
                .filter(root -> root.lookup("#ruleReviewTable") != null)
                .findFirst()
                .orElse(null);
    }
}
