package org.fintrax.ui;

import javafx.scene.Parent;
import javafx.stage.Stage;

import java.util.concurrent.atomic.AtomicReference;
import org.fintrax.model.Category;
import org.fintrax.service.CategoryService;
import org.fintrax.uitest.pom.ClassificationsViewPOM;
import org.fintrax.uitest.pom.ViewReloader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassificationsViewTest extends AbstractUITest {

    private Stage stage;
    private Parent initialRoot;
    private ClassificationsViewPOM view;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        ViewLoader viewLoader = applicationContext.getBean(ViewLoader.class);
        ViewReloader reloader = () -> viewLoader.load("classifications");
        initialRoot = reloader.load();
        view = new ClassificationsViewPOM(initialRoot, reloader);
        stage.setScene(createTestScene(initialRoot));
        stage.show();
        useAllTimeDatePreset(initialRoot);
    }

    @Test
    void composesRegionsAndRefreshesFromReloader() {
        Category category = applicationContext.getBean(CategoryService.class)
                .createCategory("Refreshed screen " + System.nanoTime(), null, null);

        ClassificationsViewPOM refreshed = view.refresh();

        AtomicReference<Parent> currentRoot = new AtomicReference<>();
        interact(() -> currentRoot.set(stage.getScene().getRoot()));
        assertNotSame(initialRoot, currentRoot.get());
        assertEquals(category.getName(),
                refreshed.categoryTree().categoryItem(category.getName()).getValue());
        assertTrue(refreshed.filters().isCollapsed());
        assertEquals(0, refreshed.table().rowCount());
        assertTrue(refreshed.details().isHidden());
        assertNotSame(view, refreshed);
    }
}
