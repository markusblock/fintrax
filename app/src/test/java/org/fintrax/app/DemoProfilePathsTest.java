package org.fintrax.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DemoProfilePathsTest {
    @TempDir
    Path home;

    @Test
    void rejectsDanglingPersonalRootSymlinkToDemoRoot() throws IOException {
        Path personalRoot = home.resolve(".fintrax");
        Path demoRoot = home.resolve(".fintrax-demo");
        createSymbolicLink(personalRoot, demoRoot);

        assertThrows(IllegalStateException.class, () -> DemoProfilePaths.validate(home));
    }

    @Test
    void rejectsDanglingPersonalDataSymlinkToDemoData() throws IOException {
        Path personalData = home.resolve(".fintrax/data");
        Files.createDirectories(personalData.getParent());
        createSymbolicLink(personalData, home.resolve(".fintrax-demo/data"));

        assertThrows(IllegalStateException.class, () -> DemoProfilePaths.validate(home));
    }

    private static void createSymbolicLink(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | SecurityException exception) {
            assumeTrue(false, "Symbolic links are not supported: " + exception.getMessage());
        } catch (IOException exception) {
            assumeTrue(false, "Cannot create symbolic links: " + exception.getMessage());
        }
    }
}
