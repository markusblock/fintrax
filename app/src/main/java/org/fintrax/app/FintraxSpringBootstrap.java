package org.fintrax.app;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.fintrax.fintx.FintxConfiguration;
import org.fintrax.service.ServiceConfiguration;
import org.fintrax.store.StoreConfiguration;
import org.fintrax.ui.UiModule;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Starts the embedded Spring context without taking ownership of the desktop lifecycle. */
@SpringBootConfiguration
@Import({StoreConfiguration.class, FintxConfiguration.class, ServiceConfiguration.class, UiModule.class})
public class FintraxSpringBootstrap {
    private static final String DEMO_MODE_OPTION = "fintrax.demo";
    private static final List<String> DEMO_PATH_OPTIONS = List.of(
            "fintrax.config.path", "fintrax.storage.path", "fintrax.backup.path");

    private FintraxSpringBootstrap() {
    }

    public static ConfigurableApplicationContext start(String... args) {
        return start(FintraxSpringBootstrap.class, prepareArguments(args));
    }

    static String[] prepareArguments(String... args) {
        String[] arguments = args == null ? new String[0] : args;
        if (isDemoRequested(arguments)) {
            return prepareDemoArguments(arguments);
        }
        ensureDemoNotImplicitlyEnabled(arguments);
        return appendDemoDisabled(arguments);
    }

    private static boolean isDemoRequested(String[] arguments) {
        return Arrays.stream(arguments)
                .anyMatch(argument -> "--demo".equals(argument) || "--demo=true".equals(argument));
    }

    private static void ensureDemoNotImplicitlyEnabled(String[] arguments) {
        if (hasOption(arguments, DEMO_MODE_OPTION) || isTrue(System.getProperty(DEMO_MODE_OPTION))
                || isTrue(System.getenv("FINTRAX_DEMO"))) {
            throw new IllegalArgumentException("Use --demo to activate an isolated demo profile");
        }
    }

    private static String[] appendDemoDisabled(String[] arguments) {
        String[] normalArguments = Arrays.copyOf(arguments, arguments.length + 1);
        normalArguments[arguments.length] = "--" + DEMO_MODE_OPTION + "=false";
        return normalArguments;
    }

    private static String[] prepareDemoArguments(String[] arguments) {
        ensureDemoPathsAreNotOverridden(arguments);
        DemoProfilePaths.validate(Path.of(System.getProperty("user.home")));
        if (hasOption(arguments, DEMO_MODE_OPTION)) {
            throw new IllegalArgumentException("--demo controls --" + DEMO_MODE_OPTION);
        }
        Path demoRoot = Path.of(System.getProperty("user.home"), ".fintrax-demo");
        List<String> prepared = Arrays.stream(arguments)
                .filter(argument -> !"--demo".equals(argument) && !"--demo=true".equals(argument))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        prepared.add("--" + DEMO_MODE_OPTION + "=true");
        prepared.add("--fintrax.config.path=" + demoRoot.resolve("fintrax.properties"));
        prepared.add("--fintrax.storage.path=" + demoRoot.resolve("data"));
        prepared.add("--fintrax.backup.path=" + demoRoot.resolve("backups"));
        return prepared.toArray(String[]::new);
    }

    private static void ensureDemoPathsAreNotOverridden(String[] arguments) {
        for (String option : DEMO_PATH_OPTIONS) {
            if (hasOption(arguments, option) || System.getProperty(option) != null
                    || System.getenv(toEnvironmentKey(option)) != null) {
                throw new IllegalArgumentException("--demo cannot be combined with --" + option);
            }
        }
    }

    private static boolean hasOption(String[] args, String option) {
        String prefix = "--" + option;
        return Arrays.stream(args).anyMatch(argument -> argument.equals(prefix) || argument.startsWith(prefix + "="));
    }

    private static String toEnvironmentKey(String option) {
        return option.replace('.', '_').toUpperCase(java.util.Locale.ROOT);
    }

    private static boolean isTrue(String value) {
        return value != null && Boolean.parseBoolean(value);
    }

    static ConfigurableApplicationContext start(Class<?> source, String... args) {
        return new SpringApplicationBuilder(source)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}
