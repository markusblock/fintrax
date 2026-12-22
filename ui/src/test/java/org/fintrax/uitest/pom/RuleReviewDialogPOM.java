package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import org.fintrax.service.TransactionRulePreview;

import java.util.List;

/** POM for the rule review dialog opened after a bank sync. */
public class RuleReviewDialogPOM extends ViewPOM {
    public RuleReviewDialogPOM(Parent dialogRoot) {
        super(dialogRoot);
    }

    public List<Long> transactionIds() {
        return read(() -> ((TableView<?>) typed("#ruleReviewTable", TableView.class)).getItems().stream()
                .map(TransactionRulePreview.class::cast)
                .map(TransactionRulePreview::transactionId)
                .toList());
    }

    public void cancel() {
        interact(() -> button("#cancelRuleReviewButton").fire());
    }
}
