package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DatePicker;
import org.testfx.api.FxRobot;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Objects;

/** View POM for the activity log screen. */
public class ActivityLogViewPOM extends ViewPOM {
    private final ViewReloader reloader;

    public ActivityLogViewPOM(Parent viewRoot, FxRobot fxRobot) {
        this(viewRoot, fxRobot, null);
    }

    public ActivityLogViewPOM(Parent viewRoot, FxRobot fxRobot, ViewReloader reloader) {
        super(viewRoot, fxRobot);
        this.reloader = reloader;
    }

    public ActivityLogTablePOM table() {
        return new ActivityLogTablePOM(scope(), fxRobot());
    }

    public ActivityLogViewPOM setDateRange(LocalDate from, LocalDate to) {
        interact(() -> {
            typed("#fromDateFilter", DatePicker.class).setValue(from);
            typed("#toDateFilter", DatePicker.class).setValue(to);
        });
        return this;
    }

    public ActivityLogViewPOM refresh() {
        if (reloader == null) {
            throw new IllegalStateException("Activity log view was not created with a ViewReloader");
        }
        Scene scene = read(() -> {
            Scene current = scope().getScene();
            if (current == null) throw new IllegalStateException("Activity log view is not attached to a Scene");
            return current;
        });
        Parent reloaded;
        try {
            reloaded = Objects.requireNonNull(reloader.load(), "reloaded view root");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reload activity log view", e);
        }
        interact(() -> {
            scene.setRoot(reloaded);
            reloaded.applyCss();
        });
        return new ActivityLogViewPOM(reloaded, fxRobot(), reloader);
    }
}
