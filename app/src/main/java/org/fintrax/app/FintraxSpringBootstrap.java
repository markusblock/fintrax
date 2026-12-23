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
    private FintraxSpringBootstrap() {
    }

    public static ConfigurableApplicationContext start(String... args) {
        return start(FintraxSpringBootstrap.class, prepareArguments(args));
    }

    static String[] prepareArguments(String... args) {
        String[] arguments = args == null ? new String[0] : args;
        boolean demoMode = Arrays.stream(arguments)
                .anyMatch(argument -> "--demo".equals(argument) || "--demo=true".equals(argument));
        if (!demoMode) {
            if (hasOption(arguments, "fintrax.demo") || isTrue(System.getProperty("fintrax.demo"))
                    || isTrue(System.getenv("FINTRAX_DEMO"))) {
                throw new IllegalArgumentException("Use --demo to activate an isolated demo profile");
            }
            String[] normalArguments = Arrays.copyOf(arguments, arguments.length + 1);
            normalArguments[arguments.length] = "--fintrax.demo=false";
            return normalArguments;
        }

        for (String option : List.of("fintrax.config.path", "fintrax.storage.path", "fintrax.backup.path")) {
            if (hasOption(arguments, option) || System.getProperty(option) != null
                    || System.getenv(toEnvironmentKey(option)) != null) {
                throw new IllegalArgumentException("--demo cannot be combined with --" + option);
            }
        }

        Path demoRoot = Path.of(System.getProperty("user.home"), ".fintrax-demo");
        List<String> prepared = new ArrayList<>();
        for (int index = 0; index < arguments.length; index++) {
            String argument = arguments[index];
            if (!"--demo".equals(argument) && !"--demo=true".equals(argument)) {
                if (argument.equals("--fintrax.demo")) {
                    if (index + 1 < arguments.length && !arguments[index + 1].startsWith("--")) {
                        index++;
                    }
                    continue;
                }
                if (argument.startsWith("--fintrax.demo=")) {
                    continue;
                }
                prepared.add(argument);
            }
        }
        prepared.add("--fintrax.demo=true");
        prepared.add("--fintrax.config.path=" + demoRoot.resolve("fintrax.properties"));
        prepared.add("--fintrax.storage.path=" + demoRoot.resolve("data"));
        prepared.add("--fintrax.backup.path=" + demoRoot.resolve("backups"));
        return prepared.toArray(String[]::new);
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
