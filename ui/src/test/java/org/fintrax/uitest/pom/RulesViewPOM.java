package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.TableView;
import org.fintrax.model.Rule;

/** View POM for rules and its transaction filters. */
public class RulesViewPOM extends ViewPOM {
    private final SearchFieldPOM ruleSearch;

    public RulesViewPOM(Parent viewRoot) {
        super(viewRoot);
        this.ruleSearch = SearchFieldPOM.resolve(viewRoot, "#ruleSearchField");
    }

    public FilterPanelPOM filters() {
        return new FilterPanelPOM(scope());
    }

    public SearchFieldPOM ruleSearch() {
        return ruleSearch;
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
}
