package org.fintrax.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PackagedDemoResetSmokeTest {
    @TempDir
    Path home;

    @Test
    void resetThenNextDemoLaunchRestoresSampleData() {
        String previousUserHome = System.getProperty("user.home");
        String[] options = {"fintrax.config.path", "fintrax.storage.path", "fintrax.backup.path"};
        String[] previousOverrides = new String[options.length];
        System.setProperty("user.home", home.toString());
        for (int index = 0; index < options.length; index++) {
            previousOverrides[index] = System.getProperty(options[index]);
            System.setProperty(options[index], home.resolve("personal-" + index).toString());
        }
        try {
            PackagedDemoResetSmoke.main(new String[0]);
            for (int index = 0; index < options.length; index++) {
                assertEquals(home.resolve("personal-" + index).toString(), System.getProperty(options[index]));
            }
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
            for (int index = 0; index < options.length; index++) {
                if (previousOverrides[index] == null) {
                    System.clearProperty(options[index]);
                } else {
                    System.setProperty(options[index], previousOverrides[index]);
                }
            }
        }
    }
}
