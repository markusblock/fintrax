package org.fintrax.ui;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.stage.Stage;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.fintrax.service.CategoryService;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.SettingsService;
import org.fintrax.service.TransactionService;
import org.fintrax.uitest.pom.ViewReloader;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.fintrax.fintx.FintxConfiguration;
import org.fintrax.store.StoreConfiguration;
import org.fintrax.uitest.UiTestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.testfx.framework.junit5.ApplicationTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.function.BiFunction;

@Getter(AccessLevel.PROTECTED)
@Accessors(fluent = true)
public abstract class AbstractUITest extends ApplicationTest {
    private static final double TEST_SCENE_WIDTH = 1024;
    private static final double TEST_SCENE_HEIGHT = 768;
    private Stage stage;
    private ViewLoader viewLoader;
    private Parent initialRoot;
    private ViewReloader viewReloader;

    @RegisterExtension
    protected static final UiTestFailureScreenshotExtension screenshotOnFailure =
            new UiTestFailureScreenshotExtension();
    @RegisterExtension
    protected static final SessionViewStateResetExtension resetSessionViewState =
            new SessionViewStateResetExtension();

    private static Path tempDir;
    protected static AnnotationConfigApplicationContext applicationContext;

    @BeforeAll
    static void beforeAll() throws Exception {
        tempDir = Files.createTempDirectory("fintrax-ui-test");
        applicationContext = new AnnotationConfigApplicationContext();
        applicationContext.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("test-properties", Map.of(
                        "fintrax.storage.path", tempDir.resolve("data").toString(),
                        "fintrax.backup.path", tempDir.resolve("backups").toString(),
                        "fintrax.config.path", tempDir.resolve("fintrax.properties").toString())));
        applicationContext.register(StoreConfiguration.class, FintxConfiguration.class,
                UiTestConfiguration.class, UiModule.class);
        applicationContext.refresh();
    }

    @AfterAll
    static void afterAll() throws Exception {
        applicationContext.close();
        if (tempDir != null) {
            Files.walk(tempDir)
                    .sorted(Comparator.reverseOrder())
                    .forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (Exception e) {
                        }
                    });
        }
    }

    protected void loadView(Stage stage, String viewName) throws IOException {
        this.stage = stage;
        this.viewLoader = applicationContext.getBean(ViewLoader.class);
        this.viewReloader = () -> viewLoader().load(viewName);
        this.initialRoot = viewReloader().load();
    }

    protected Parent showView(Stage stage, String viewName) throws IOException {
        loadView(stage, viewName);
        createTestScene(stage, initialRoot());
        return initialRoot();
    }

    protected <T> T showView(Stage stage, String viewName,
                             BiFunction<Parent, ViewReloader, T> pomFactory) throws IOException {
        loadView(stage, viewName);
        T view = pomFactory.apply(initialRoot(), viewReloader());
        createTestScene(stage, initialRoot());
        return view;
    }

    protected Scene createTestScene(Parent root) {
        Scene scene = new Scene(root, TEST_SCENE_WIDTH, TEST_SCENE_HEIGHT);
        FintraxUI.configureScene(scene);
        FintraxUI.applyTheme(scene, applicationContext.getBean(SettingsService.class).getTheme());
        return scene;
    }

    protected void createTestScene(Stage stage, Parent root) {
        stage.setScene(createTestScene(root));
        stage.show();
    }

    protected void useAllTimeDatePreset(Parent root) {
        root.applyCss();
        ComboBox<?> datePresetFilter = (ComboBox<?>) root.lookup("#datePresetFilter");
        int allTimeIndex = datePresetFilter.getItems().stream()
                .filter(preset -> "ALL_TIME".equals(preset.toString()))
                .mapToInt(datePresetFilter.getItems()::indexOf)
                .findFirst().orElseThrow();
        datePresetFilter.getSelectionModel().select(allTimeIndex);
    }

    protected CategoryService categoryService() {
        return applicationContext.getBean(CategoryService.class);
    }

    protected TransactionService transactionService() {
        return applicationContext.getBean(TransactionService.class);
    }

    protected PersistenceService persistenceService() {
        return applicationContext.getBean(PersistenceService.class);
    }

}
