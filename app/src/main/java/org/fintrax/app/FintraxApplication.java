package org.fintrax.app;

import lombok.extern.slf4j.Slf4j;
import org.eclipse.store.storage.exceptions.StorageException;
import org.fintrax.config.I18n;
import org.springframework.context.ConfigurableApplicationContext;
import org.fintrax.store.FintraxProperties;
import org.fintrax.store.StorageAlreadyInUseException;
import org.fintrax.store.StoragePathResolver;
import org.fintrax.ui.FintraxUI;

import javax.swing.JOptionPane;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Slf4j
public final class FintraxApplication {
    public static void main(String[] args) {
        String[] launchArgs = resolveStartupArguments(args);
        if (launchArgs == null) {
            return;
        }
        ConfigurableApplicationContext context;
        try {
            context = FintraxSpringBootstrap.start(launchArgs);
        } catch (RuntimeException exception) {
            if (isDemoLaunch(launchArgs)) {
                log.error("Demo profile could not be initialized safely", exception);
                showStartupError(I18n.get("startup.profile.error.demo", exception.getMessage()));
                System.exit(1);
                return;
            }
            StorageAlreadyInUseException storageInUse = findStorageAlreadyInUseException(exception);
            if (storageInUse != null) {
                Path storagePath = storageInUse.getStoragePath();
                log.error("Fintrax cannot start because storage is already in use at {}", storagePath, exception);
                StartupErrorApplication.showStorageInUse(storagePath);
                System.exit(1);
                return;
            }

            StorageException storageFailure = findStorageException(exception);
            if (storageFailure == null) {
                throw exception;
            }

            FintraxProperties fintraxProperties = resolveFintraxProperties(launchArgs);
            Path storagePath = StoragePathResolver.resolve(fintraxProperties.storagePath().toString());
            log.error("Fintrax cannot open storage at {}", storagePath, exception);
            boolean restored = StartupErrorApplication.showStorageFailure(
                    storagePath, fintraxProperties, storageFailure, launchArgs);
            System.exit(restored ? 0 : 1);
            return;
        }

        try (context) {
            FintraxUI.launch(context, launchArgs);
        }
        System.exit(0);
    }

    private static boolean isDemoLaunch(String[] args) {
        return FintraxSpringBootstrap.isDemoRequested(args);
    }

    static String[] resolveStartupArguments(String[] args) {
        return resolveStartupArguments(args, FintraxApplication::showStartupError);
    }

    static String[] resolveStartupArguments(String[] args, Consumer<String> startupErrorHandler) {
        return resolveStartupArguments(args, startupErrorHandler, StartupProfileChoice::show);
    }

    static String[] resolveStartupArguments(String[] args, Consumer<String> startupErrorHandler,
                                            Supplier<StartupProfileChoice.Selection> choiceProvider) {
        Locale startupLocale = "de".equalsIgnoreCase(Locale.getDefault().getLanguage())
                ? Locale.GERMAN : Locale.ENGLISH;
        I18n.setLocale(startupLocale);
        String[] arguments = args == null ? new String[0] : args.clone();
        PersonalProfileFootprint.Footprint footprint;
        try {
            Path home = Path.of(System.getProperty("user.home"));
            footprint = PersonalProfileFootprint.find(
                    home, arguments, System.getProperties(), System.getenv());
        } catch (IOException | RuntimeException exception) {
            log.error("Cannot safely check for an existing personal profile", exception);
            startupErrorHandler.accept(I18n.get("startup.profile.error.footprint", exception.getMessage()));
            return null;
        }
        if (FintraxSpringBootstrap.isDemoRequested(arguments)) {
            return arguments;
        }
        if (footprint != null) {
            return routeStartupArguments(arguments, true, null);
        }
        try {
            return routeStartupArguments(arguments, false, choiceProvider.get());
        } catch (RuntimeException exception) {
            log.error("Cannot show first-run profile choice", exception);
            startupErrorHandler.accept(I18n.get("startup.profile.error.choice"));
            return null;
        }
    }

    static String[] routeStartupArguments(String[] args, boolean personalFootprint,
                                          StartupProfileChoice.Selection selection) {
        return personalFootprint ? args.clone() : applyStartupChoice(args, selection);
    }

    static String[] applyStartupChoice(String[] args, StartupProfileChoice.Selection selection) {
        if (selection == StartupProfileChoice.Selection.CANCEL) {
            return null;
        }
        if (selection == StartupProfileChoice.Selection.PERSONAL) {
            return args.clone();
        }
        String[] demoArgs = Arrays.copyOf(args, args.length + 1);
        demoArgs[args.length] = "--demo";
        return demoArgs;
    }

    private static void showStartupError(String message) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println(message);
            return;
        }
        JOptionPane.showMessageDialog(null, message, I18n.get("app.name"), JOptionPane.ERROR_MESSAGE);
    }

    static StorageAlreadyInUseException findStorageAlreadyInUseException(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof StorageAlreadyInUseException storageException) {
                return storageException;
            }
        }
        return null;
    }

    static StorageException findStorageException(Throwable exception) {
        StorageException storageFailure = null;
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof StorageException storageException) {
                storageFailure = storageException;
            }
        }
        return storageFailure;
    }

    private static FintraxProperties resolveFintraxProperties(String[] args) {
        String[] effectiveArgs = FintraxSpringBootstrap.prepareArguments(args);
        String configurationFile = optionValue(effectiveArgs, "fintrax.config.path", FintraxProperties.DEFAULT_FILE);
        String storageOverride = optionValue(effectiveArgs, "fintrax.storage.path", null);
        String backupOverride = optionValue(effectiveArgs, "fintrax.backup.path", null);
        boolean demoMode = optionValue(effectiveArgs, "fintrax.demo", "false").equalsIgnoreCase("true");
        return new FintraxProperties(Path.of(configurationFile), storageOverride, backupOverride, demoMode);
    }

    private static String optionValue(String[] args, String option, String defaultValue) {
        String prefix = "--" + option + "=";
        for (int index = 0; index < args.length; index++) {
            String argument = args[index];
            if (argument.startsWith(prefix)) {
                String value = argument.substring(prefix.length());
                if (!value.isBlank()) {
                    return value;
                }
            }
            if (argument.equals("--" + option) && index + 1 < args.length && !args[index + 1].isBlank()) {
                return args[index + 1];
            }
        }
        String systemProperty = System.getProperty(option);
        if (systemProperty != null && !systemProperty.isBlank()) {
            return systemProperty;
        }
        return defaultValue;
    }
}
