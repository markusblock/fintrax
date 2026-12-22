package org.fintrax.ui;

import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.Parent;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.fintrax.service.SettingsService;
import org.fintrax.uitest.pom.WindowGeometryPOM;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WindowGeometryTest extends AbstractUITest {
    private Stage stage;
    private WindowGeometryPOM view;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Parent root = new StackPane();
        stage.setScene(new Scene(root, 1024, 768));
        view = new WindowGeometryPOM(root, this, stage);
        stage.show();
    }

    @Test
    void restoresSavedWindowBoundsAndPersistsCurrentBounds() {
        SettingsService settingsService = applicationContext.getBean(SettingsService.class);
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double savedX = screen.getMinX() + 50;
        double savedY = screen.getMinY() + 60;

        view.setNormalBounds(savedX, savedY, 1100, 800)
                .saveBounds(settingsService)
                .setNormalBounds(screen.getMinX() + 100, screen.getMinY() + 100, 1024, 768)
                .restoreSavedBounds(settingsService);

        assertEquals(savedX, view.x(), 1);
        assertEquals(savedY, view.y(), 1);
        assertEquals(1100, view.width(), 1);
        assertEquals(800, view.height(), 1);
    }

    @Test
    void ignoresSavedBoundsThatDoNotMeetMinimumWindowSize() {
        SettingsService settingsService = applicationContext.getBean(SettingsService.class);
        view.setNormalBounds(40, 45, 1024, 768);
        settingsService.saveSettingValue(WindowGeometry.SETTING_KEY, "10,20,800,600");
        view.restoreSavedBounds(settingsService);

        assertEquals(40, view.x(), 1);
        assertEquals(45, view.y(), 1);
        assertEquals(1024, view.width(), 1);
        assertEquals(768, view.height(), 1);
    }
}
