package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.testfx.api.FxRobot;
import org.fintrax.model.AccountType;

/** POM for the edit bank account dialog. */
public class AccountEditorPOM extends ViewPOM {
    public AccountEditorPOM(Parent dialogRoot, FxRobot fxRobot) {
        super(dialogRoot, fxRobot);
    }

    public boolean syncExcluded() {
        return read(() -> typed("#syncExcludedCheckBox", CheckBox.class).isSelected());
    }

    public boolean isIbanEditable() {
        return read(() -> typed("#ibanField", TextField.class).isEditable());
    }

    public boolean isCurrencyEditable() {
        return read(() -> typed("#currencyField", TextField.class).isEditable());
    }

    public AccountEditorPOM setBankName(String value) {
        interact(() -> typed("#bankNameField", TextField.class).setText(value));
        return this;
    }

    public AccountEditorPOM setBic(String value) {
        interact(() -> typed("#bicField", TextField.class).setText(value));
        return this;
    }

    public AccountEditorPOM setAccountName(String value) {
        interact(() -> typed("#accountNameField", TextField.class).setText(value));
        return this;
    }

    public AccountEditorPOM setAccountHolder(String value) {
        interact(() -> typed("#accountHolderField", TextField.class).setText(value));
        return this;
    }

    public AccountEditorPOM setAccountType(AccountType value) {
        interact(() -> typed("#accountTypeCombo", ComboBox.class).setValue(value));
        return this;
    }

    public AccountEditorPOM setComment(String value) {
        interact(() -> typed("#accountCommentField", TextArea.class).setText(value));
        return this;
    }

    public AccountEditorPOM setSyncExcluded(boolean value) {
        interact(() -> typed("#syncExcludedCheckBox", CheckBox.class).setSelected(value));
        return this;
    }

    public void save() {
        interact(() -> button("#saveAccountButton").fire());
    }
}
