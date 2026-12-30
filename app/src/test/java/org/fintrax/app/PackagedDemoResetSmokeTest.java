package org.fintrax.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

class PackagedDemoResetSmokeTest {
    @TempDir
    Path home;

    @Test
    void resetThenNextDemoLaunchRestoresSampleData() {
        String previousUserHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try {
            PackagedDemoResetSmoke.main(new String[0]);
        } finally {
            if (previousUserHome == null) {
                System.clearProperty("user.home");
            } else {
                System.setProperty("user.home", previousUserHome);
            }
        }
    }
}
