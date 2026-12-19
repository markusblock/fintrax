package org.fintrax.uitest.pom;

import javafx.application.Platform;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Base class for all Page Objects. Owns JavaFX-thread dispatching and bounded
 * explicit waits. Does <em>not</em> provide scoped element lookup — that belongs
 * in {@link ViewPOM} where a loaded JavaFX root actually exists.
 */
public abstract class AbstractPOM {

    protected AbstractPOM() { }

    /** Default timeout for bounded waits. Overridden via {@link #defaultTimeout()} per subclass. */
    public static final Duration DEFAULT_WAIT_TIMEOUT = Duration.ofSeconds(5);

    // ── JavaFX-thread access ────────────────────────────────────────────────

    /** Executes on FX Application Thread, blocking until completion or timeout. */
    protected void interact(Runnable action) {
        interact(action, defaultTimeout());
    }

    protected void interact(Runnable action, Duration timeout) {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try { action.run(); } finally { latch.countDown(); }
        });
        awaitLatch(latch, timeout);
    }

    // ── Bounded explicit waits ──────────────────────────────────────────────

    /** Override to customise per-POM timeout defaults. */
    protected Duration defaultTimeout() {
        return DEFAULT_WAIT_TIMEOUT;
    }

    /** Polls until every node matched by {@code nodeStream} becomes visible. */
    protected void waitForVisible(Supplier<Stream<? extends javafx.scene.Node>> nodeStream) {
        waitForVisible(nodeStream, defaultTimeout());
    }

    protected void waitForVisible(Supplier<Stream<? extends javafx.scene.Node>> nodeStream, Duration timeout) {
        waitFor(() -> nodeStream.get().allMatch(n -> n.isVisible()), timeout);
    }

    /** Waits until the predicate evaluates true, polling internally. Times out after {@code timeout}. */
    protected void waitFor(BooleanSupplier predicate) {
        waitFor(predicate, defaultTimeout());
    }

    protected void waitFor(BooleanSupplier predicate, Duration timeout) {
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        while (!getAsBooleanSafe(predicate)) {
            long remaining = deadlineNanos - System.nanoTime();
            if (remaining <= 0) throw new TimeoutException("Condition not met within " + timeout);
            sleep(Math.min(50, TimeUnit.MILLISECONDS.convert(remaining, TimeUnit.NANOSECONDS)));
        }
    }

    private boolean getAsBooleanSafe(BooleanSupplier supplier) {
        try { return supplier.getAsBoolean(); } catch (Exception ignored) { return false; }
    }

    private void sleep(long millis) {
        try { Thread.sleep(millis); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Wait interrupted", e);
        }
    }

    private void awaitLatch(CountDownLatch latch, Duration timeout) {
        try {
            if (!latch.await(timeout.toMillis(), TimeUnit.MILLISECONDS))
                throw new TimeoutException("Interaction timed out after " + timeout);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interaction interrupted", e);
        }
    }



    // ── Custom exceptions ───────────────────────────────────────────────────

    public static class TimeoutException      extends RuntimeException { TimeoutException(String m) { super(m); } }
    public static class ElementNotFoundException extends RuntimeException { ElementNotFoundException(String m) { super(m); } }
}
