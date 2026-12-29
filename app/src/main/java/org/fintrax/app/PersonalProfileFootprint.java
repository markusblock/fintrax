package org.fintrax.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Checks for personal data without creating or opening either profile. */
final class PersonalProfileFootprint {
    private static final String CONFIG_OPTION = "fintrax.config.path";
    private static final String STORAGE_OPTION = "fintrax.storage.path";
    private static final String BACKUP_OPTION = "fintrax.backup.path";

    private PersonalProfileFootprint() {
    }

    static Footprint find(Path userHome, String[] args, Map<?, ?> systemProperties,
                          Map<String, String> environment) throws IOException {
        Path home = userHome.toAbsolutePath().normalize();
        Path defaultConfig = home.resolve(".fintrax/fintrax.properties");
        Path legacyConfig = home.resolve(".fintrax/backup.properties");
        Path config = configuredPath(CONFIG_OPTION, args, systemProperties, environment)
                .map(path -> resolve(home, path)).orElse(defaultConfig);
        Path storage = configuredPath(STORAGE_OPTION, args, systemProperties, environment)
                .map(path -> resolve(home, path)).orElse(home.resolve(".fintrax/data"));
        Path backup = configuredPath(BACKUP_OPTION, args, systemProperties, environment)
                .map(path -> resolve(home, path)).orElse(home.resolve(".fintrax/backups"));

        List<Path> candidates = new ArrayList<>(List.of(defaultConfig, legacyConfig, config,
                home.resolve(".fintrax/data"), storage, home.resolve(".fintrax/backups"), backup));
        if ("fintrax.properties".equals(config.getFileName().toString())) {
            candidates.add(config.resolveSibling("backup.properties"));
        }
        for (Path candidate : candidates) {
            if (exists(candidate)) {
                return new Footprint(candidate);
            }
        }
        return null;
    }

    private static java.util.Optional<String> configuredPath(String option, String[] args,
                                                               Map<?, ?> systemProperties,
                                                               Map<String, String> environment) {
        String commandLine = optionValue(args, option);
        if (commandLine != null) {
            return java.util.Optional.of(commandLine);
        }
        Object rawSystemProperty = systemProperties.get(option);
        String systemProperty = rawSystemProperty == null ? null : rawSystemProperty.toString();
        if (systemProperty != null && !systemProperty.isBlank()) {
            return java.util.Optional.of(systemProperty);
        }
        String environmentValue = environment.get(option.replace('.', '_').toUpperCase(java.util.Locale.ROOT));
        return environmentValue == null || environmentValue.isBlank()
                ? java.util.Optional.empty() : java.util.Optional.of(environmentValue);
    }

    private static String optionValue(String[] args, String option) {
        if (args == null) {
            return null;
        }
        for (int index = 0; index < args.length; index++) {
            String prefix = "--" + option;
            if (args[index].startsWith(prefix + "=")) {
                return args[index].substring(prefix.length() + 1);
            }
            if (args[index].equals(prefix) && index + 1 < args.length) {
                return args[index + 1];
            }
        }
        return null;
    }

    private static Path resolve(Path home, String value) {
        if (value.equals("~")) {
            return home;
        }
        if (value.startsWith("~/") || value.startsWith("~\\")) {
            return home.resolve(value.substring(2)).normalize();
        }
        return Path.of(value).toAbsolutePath().normalize();
    }

    private static boolean exists(Path path) throws IOException {
        try {
            Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return true;
        } catch (NoSuchFileException exception) {
            return false;
        } catch (SecurityException exception) {
            throw new IOException("Cannot safely check personal profile path: " + path, exception);
        }
    }

    record Footprint(Path path) {
    }
}
