package org.fintrax.uitest.pom;

import javafx.scene.Parent;
import javafx.stage.Stage;
import org.fintrax.service.SettingsService;
import org.fintrax.ui.WindowGeometry;
import org.testfx.api.FxRobot;

/** POM for the standalone window-geometry test scene. */
public final class WindowGeometryPOM extends ViewPOM {
    private final Stage stage;

    public WindowGeometryPOM(Parent sceneRoot, FxRobot fxRobot, Stage stage) {
        super(sceneRoot, fxRobot);
        this.stage = stage;
    }

    public WindowGeometryPOM setNormalBounds(double x, double y, double width, double height) {
        interact(() -> {
            stage.setMaximized(false);
            stage.setFullScreen(false);
            stage.setX(x);
            stage.setY(y);
            stage.setWidth(width);
            stage.setHeight(height);
        });
        return this;
    }

    public WindowGeometryPOM saveBounds(SettingsService settingsService) {
        interact(() -> WindowGeometry.save(stage, settingsService));
        return this;
    }

    public WindowGeometryPOM restoreSavedBounds(SettingsService settingsService) {
        interact(() -> WindowGeometry.restore(stage, settingsService));
        return this;
    }

    public double x() {
        return read(stage::getX);
    }

    public double y() {
        return read(stage::getY);
    }

    public double width() {
        return read(stage::getWidth);
    }

    public double height() {
        return read(stage::getHeight);
    }
}
