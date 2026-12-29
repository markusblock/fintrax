package org.fintrax.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

    @Test
    void demoStartsBeforeNormalSessionExits() throws IOException {
        List<String> events = new ArrayList<>();

        FintraxUI.handoffToDemo(() -> events.add("demo started"), () -> events.add("normal session exited"));

        assertEquals(List.of("demo started", "normal session exited"), events);
    }

    @Test
    void normalSessionStaysOpenIfDemoProcessCannotStart() {
        List<String> events = new ArrayList<>();

        assertThrows(IOException.class, () -> FintraxUI.handoffToDemo(
                () -> { throw new IOException("launch failed"); }, () -> events.add("normal session exited")));

        assertEquals(List.of(), events);
    }
}
