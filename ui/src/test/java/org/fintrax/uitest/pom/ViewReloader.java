package org.fintrax.uitest.pom;

import javafx.scene.Parent;

import java.io.IOException;

/**
 * Loads a fresh JavaFX root for a screen. Supplied by the test or fixture so
 * screen POMs can refresh their view without depending on application wiring
 * such as Spring or {@code ViewLoader}.
 */
@FunctionalInterface
public interface ViewReloader {

    /** Loads and returns a fresh view root. */
    Parent load() throws IOException;
}
