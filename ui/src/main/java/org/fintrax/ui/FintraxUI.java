package org.fintrax.ui;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.fintrax.config.I18n;
import org.fintrax.service.BackupService;
import org.fintrax.service.SettingsService;
import org.fintrax.store.FintraxProperties;
import org.fintrax.ui.control.HoverTooltips;
import org.fintrax.ui.controller.SessionViewState;
import org.springframework.context.ApplicationContext;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

@Slf4j
public class FintraxUI extends Application {
    private static ApplicationContext applicationContext;
    private static final String TITLE = "Fintrax";
    private static final Pattern PROFILE_PATH_JVM_OPTION = Pattern.compile(
            "(?<!\\S)-Dfintrax\\.(?:config|storage|backup)\\.path(?:=(?:\"[^\"]*\"|'[^']*'|\\S+))?\\s*");
    private static final double MIN_WIDTH = 1024;
    private static final double MIN_HEIGHT = 768;
    private static final String DARK_THEME_STYLE_CLASS = "theme-dark";
    private static final String BACKUP_FAILURE_TITLE_KEY = "settings.backup.failed.title";
    private static final String FINTRAX_STYLESHEET = FintraxUI.class.getResource("/css/fintrax.css").toExternalForm();
    private static final String PRIMER_LIGHT_STYLESHEET = new PrimerLight().getUserAgentStylesheet();
    private static final String PRIMER_DARK_STYLESHEET = new PrimerDark().getUserAgentStylesheet();
    private static boolean darkThemeEnabled;

    @Override
    public void start(Stage primaryStage) throws Exception {
        showOnStage(primaryStage, getApplicationContext());
    }

    public static void showOnStage(Stage primaryStage, ApplicationContext context) throws Exception {
        configureContext(context);
        log.info("Starting Fintrax UI");

        SettingsService settingsService = getApplicationContext().getBean(SettingsService.class);
        getApplicationContext().getBean(SessionViewState.class).clear();
        I18n.setLocale(settingsService.getLocale());

        Parent root = getApplicationContext().getBean(ViewLoader.class).load("main");

        Scene scene = new Scene(root, MIN_WIDTH, MIN_HEIGHT);
        configureScene(scene);
        applyTheme(scene, settingsService.getTheme());

        primaryStage.setTitle(windowTitle(settingsService.isDemoMode()));
        ApplicationIcon.applyTo(primaryStage);
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(MIN_WIDTH);
        primaryStage.setMinHeight(MIN_HEIGHT);
        WindowGeometry.restore(primaryStage, settingsService);
        primaryStage.setOnCloseRequest(event -> WindowGeometry.save(primaryStage, settingsService));
        primaryStage.show();

        getApplicationContext().getBean(BackupService.class).start(
                failure -> Platform.runLater(() -> promptBackupRecovery(primaryStage, failure)));

        log.info("Fintrax UI started");
    }

    private static void promptBackupRecovery(Stage owner, Throwable failure) {
        FintraxProperties backupConfiguration = getApplicationContext().getBean(FintraxProperties.class);
        if (backupConfiguration.isDemoMode()) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            configureDialog(alert);
            alert.initOwner(owner);
            alert.setTitle(I18n.get(BACKUP_FAILURE_TITLE_KEY));
            alert.setHeaderText(I18n.get(BACKUP_FAILURE_TITLE_KEY));
            alert.setContentText(I18n.get("settings.demo.backup.failed", failure.getMessage()));
            alert.getButtonTypes().setAll(ButtonType.OK);
            alert.showAndWait();
            owner.close();
            Platform.exit();
            return;
        }
        while (owner.isShowing()) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            configureDialog(alert);
            alert.initOwner(owner);
            alert.setTitle(I18n.get(BACKUP_FAILURE_TITLE_KEY));
            alert.setHeaderText(I18n.get(BACKUP_FAILURE_TITLE_KEY));
            alert.setContentText(I18n.get("settings.backup.failed", failure.getMessage()));
            ButtonType chooseFolder = new ButtonType(I18n.get("settings.backup.choose"));
            ButtonType exitFintrax = new ButtonType(I18n.get("settings.backup.exit"));
            alert.getButtonTypes().setAll(chooseFolder, exitFintrax);
            Optional<ButtonType> choice = alert.showAndWait();
            if (choice.isEmpty() || choice.get() == exitFintrax) {
                owner.close();
                Platform.exit();
                return;
            }

            try {
                Path currentDestination = backupConfiguration.destination();
                DirectoryChooser chooser = new DirectoryChooser();
                chooser.setTitle(I18n.get("settings.backup.choose.title"));
                if (currentDestination.toFile().isDirectory()) {
                    chooser.setInitialDirectory(currentDestination.toFile());
                }
                File selectedFolder = chooser.showDialog(owner);
                if (selectedFolder == null) {
                    continue;
                }
                backupConfiguration.saveDestination(selectedFolder.toPath());
                Alert restart = new Alert(Alert.AlertType.INFORMATION,
                        I18n.get("settings.backup.restartToResume"));
                configureDialog(restart);
                restart.initOwner(owner);
                restart.setTitle(I18n.get(BACKUP_FAILURE_TITLE_KEY));
                restart.setHeaderText(I18n.get(BACKUP_FAILURE_TITLE_KEY));
                restart.showAndWait();
                owner.close();
                Platform.exit();
                return;
            } catch (RuntimeException exception) {
                failure = exception;
            }
        }
    }

    @Override
    public void stop() {
        log.info("Fintrax UI stopping");
        javafx.application.Platform.exit();
    }

    public static void launch(ApplicationContext context, String... args) {
        configureContext(context);
        Application.launch(FintraxUI.class, args);
    }

    /** Starts an isolated demo process, then lets this normal session close. */
    public static void restartInDemoMode() throws IOException {
        ProcessHandle.Info processInfo = ProcessHandle.current().info();
        String executable = processInfo.command().orElseThrow(
                () -> new IOException("Cannot determine the Fintrax launcher path"));
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.addAll(demoRelaunchArguments(processInfo.arguments().orElse(new String[0])));
        ProcessBuilder demoProcess = new ProcessBuilder(command);
        sanitizeDemoEnvironment(demoProcess.environment());
        Path demoProfileRoot = Path.of(System.getProperty("user.home"), ".fintrax-demo");
        handoffToDemo(getApplicationContext().getBean(FintraxProperties.class), demoProfileRoot,
                demoProcess::start, Platform::exit);
    }

    static void sanitizeDemoEnvironment(Map<String, String> environment) {
        environment.remove("FINTRAX_CONFIG_PATH");
        environment.remove("FINTRAX_STORAGE_PATH");
        environment.remove("FINTRAX_BACKUP_PATH");
        for (String optionVariable : List.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS")) {
            String options = environment.get(optionVariable);
            if (options != null) {
                String filtered = removeProfilePathJvmOptions(options);
                if (filtered.isBlank()) {
                    environment.remove(optionVariable);
                } else {
                    environment.put(optionVariable, filtered);
                }
            }
        }
    }

    static void handoffToDemo(FintraxProperties personalProfile, Path demoProfileRoot,
                              DemoProcessStarter demoStarter, Runnable exitNormalSession) throws IOException {
        try {
            personalProfile.ensurePathsIsolatedFrom(demoProfileRoot);
        } catch (RuntimeException exception) {
            throw new IOException("Personal profile paths overlap the isolated demo profile", exception);
        }
        demoStarter.start();
        exitNormalSession.run();
    }

    @FunctionalInterface
    interface DemoProcessStarter {
        void start() throws IOException;
    }

    static List<String> demoRelaunchArguments(String[] arguments) {
        List<String> demoArguments = new ArrayList<>();
        for (int index = 0; index < arguments.length; index++) {
            String argument = arguments[index];
            if (isProfilePathArgument(argument)) {
                if (!argument.contains("=") && index + 1 < arguments.length) {
                    index++;
                }
                continue;
            }
            if (argument.startsWith("-Dfintrax.config.path=")
                    || argument.startsWith("-Dfintrax.storage.path=")
                    || argument.startsWith("-Dfintrax.backup.path=")
                    || argument.startsWith("-Dfintrax.demo=")) {
                continue;
            }
            demoArguments.add(argument);
        }
        demoArguments.add("--demo");
        return List.copyOf(demoArguments);
    }

    static String windowTitle(boolean demoMode) {
        return demoMode ? TITLE + " — DEMO" : TITLE;
    }

    static String removeProfilePathJvmOptions(String options) {
        return PROFILE_PATH_JVM_OPTION.matcher(options).replaceAll("").trim();
    }

    private static boolean isProfilePathArgument(String argument) {
        return argument.equals("--fintrax.config.path") || argument.startsWith("--fintrax.config.path=")
                || argument.equals("--fintrax.storage.path") || argument.startsWith("--fintrax.storage.path=")
                || argument.equals("--fintrax.backup.path") || argument.startsWith("--fintrax.backup.path=")
                || argument.equals("--fintrax.demo") || argument.startsWith("--fintrax.demo=")
                || argument.equals("--demo") || argument.startsWith("--demo=");
    }

    private static void configureContext(ApplicationContext context) {
        applicationContext = context;
    }

    private static ApplicationContext getApplicationContext() {
        if (applicationContext == null) {
            throw new IllegalStateException("FintraxUI application context is not configured");
        }
        return applicationContext;
    }

    public static void applyTheme(Scene scene, String theme) {
        darkThemeEnabled = "dark".equals(theme);
        Thread currentThread = Thread.currentThread();
        ClassLoader previousClassLoader = currentThread.getContextClassLoader();
        try {
            // JavaFX resolves user-agent stylesheets via the thread context classloader.
            // On macOS, UI events can arrive on AppKit Thread with no context loader.
            currentThread.setContextClassLoader(FintraxUI.class.getClassLoader());
            Application.setUserAgentStylesheet(darkThemeEnabled
                    ? PRIMER_DARK_STYLESHEET
                    : PRIMER_LIGHT_STYLESHEET);
        } finally {
            currentThread.setContextClassLoader(previousClassLoader);
        }
        applyThemeClass(scene.getRoot());
    }

    public static void configureScene(Scene scene) {
        if (!scene.getStylesheets().contains(FINTRAX_STYLESHEET)) {
            scene.getStylesheets().add(FINTRAX_STYLESHEET);
        }
        applyThemeClass(scene.getRoot());
        HoverTooltips.install(scene);
    }

    public static void configureDialog(Dialog<?> dialog) {
        configureDialogPane(dialog.getDialogPane());
    }

    public static void configureDialogPane(DialogPane dialogPane) {
        if (!dialogPane.getStylesheets().contains(FINTRAX_STYLESHEET)) {
            dialogPane.getStylesheets().add(FINTRAX_STYLESHEET);
        }
        applyThemeClass(dialogPane);
        HoverTooltips.install(dialogPane.getScene());
        dialogPane.sceneProperty().addListener((observable, oldScene, newScene) ->
                HoverTooltips.install(newScene));
    }

    private static void applyThemeClass(Parent root) {
        root.getStyleClass().remove(DARK_THEME_STYLE_CLASS);
        if (darkThemeEnabled) {
            root.getStyleClass().add(DARK_THEME_STYLE_CLASS);
        }
    }
}
