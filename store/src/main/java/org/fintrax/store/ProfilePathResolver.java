package org.fintrax.store;

import java.nio.file.Path;

/** Resolves profile paths using Fintrax's home-directory shorthand. */
public final class ProfilePathResolver {
    private ProfilePathResolver() {
    }

    public static Path resolve(Path home, String value) {
        Path normalizedHome = home.toAbsolutePath().normalize();
        if (value.equals("~")) {
            return normalizedHome;
        }
        if (value.startsWith("~/") || value.startsWith("~\\")) {
            return normalizedHome.resolve(value.substring(2)).toAbsolutePath().normalize();
        }
        return Path.of(value).toAbsolutePath().normalize();
    }
}
