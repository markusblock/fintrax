package org.fintrax.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FintraxUIRelaunchTest {
    @Test
    void demoRelaunchDropsNormalProfileOverridesAndAddsOneShotFlag() {
        List<String> arguments = FintraxUI.demoRelaunchArguments(new String[]{
                "-Dfintrax.storage.path=/personal/data",
                "org.fintrax.app.FintraxApplication",
                "--spring.main.banner-mode=off",
                "--fintrax.config.path", "/personal/config.properties",
                "--fintrax.backup.path=/personal/backups",
        });

        assertEquals(List.of("org.fintrax.app.FintraxApplication", "--spring.main.banner-mode=off", "--demo"),
                arguments);
    }

    @Test
    void demoWindowTitleIsUnmistakable() {
        assertEquals("Fintrax — DEMO", FintraxUI.windowTitle(true));
        assertEquals("Fintrax", FintraxUI.windowTitle(false));
    }

    @Test
    void demoRelaunchRemovesProfilePathsInjectedThroughJvmOptionVariables() {
        assertEquals("-Xmx1g -Duser.home=/home/demo",
                FintraxUI.removeProfilePathJvmOptions(
                        "-Xmx1g -Dfintrax.storage.path=\"/personal profile/data\" -Duser.home=/home/demo"));
    }
}
