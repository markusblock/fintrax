package org.fintrax.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/** Refuses demo locations that can alias the conventional personal profile. */
final class DemoProfilePaths {
    private DemoProfilePaths() {
    }

    static void validate(Path userHome) {
        Path home = userHome.toAbsolutePath().normalize();
        Path demoRoot = home.resolve(".fintrax-demo");
        Path personalRoot = home.resolve(".fintrax");
        Path[] demoPaths = {demoRoot, demoRoot.resolve("fintrax.properties"),
                demoRoot.resolve("data"), demoRoot.resolve("backups")};
        Path[] personalPaths = {personalRoot.resolve("fintrax.properties"),
                personalRoot.resolve("backup.properties"), personalRoot.resolve("data"),
                personalRoot.resolve("backups")};
        try {
            if (Files.isSymbolicLink(personalRoot)) {
                throw new IllegalStateException("Personal profile root cannot be a symbolic link in demo mode: "
                        + personalRoot);
            }
            for (Path personalPath : personalPaths) {
                if (Files.isSymbolicLink(personalPath)) {
                    throw new IllegalStateException("Personal profile path cannot be a symbolic link in demo mode: "
                            + personalPath);
                }
            }
            for (Path demoPath : demoPaths) {
                if (Files.isSymbolicLink(demoPath)) {
                    throw new IllegalStateException("Demo profile path cannot be a symbolic link: " + demoPath);
                }
                for (Path personalPath : personalPaths) {
                    if (Files.exists(demoPath, LinkOption.NOFOLLOW_LINKS)
                            && Files.exists(personalPath, LinkOption.NOFOLLOW_LINKS)
                            && Files.isSameFile(demoPath, personalPath)) {
                        throw new IllegalStateException("Demo profile path aliases personal data: " + demoPath);
                    }
                }
            }
        } catch (IOException | SecurityException exception) {
            throw new IllegalStateException("Cannot verify demo profile isolation", exception);
        }
    }
}
