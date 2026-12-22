package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.control.ComboBox;

/** View POM for application settings exposed in the main shell. */
public class SettingsViewPOM extends ViewPOM {
    public SettingsViewPOM(Parent viewRoot) {
        super(viewRoot);
    }

    public String theme() {
        return read(() -> String.valueOf(typed("#themeCombo", ComboBox.class).getValue()));
    }

    public SettingsViewPOM setTheme(String theme) {
        interact(() -> typed("#themeCombo", ComboBox.class).setValue(theme));
        return this;
    }
}
