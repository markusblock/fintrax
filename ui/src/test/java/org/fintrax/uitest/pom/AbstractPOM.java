package org.fintrax.uitest.pom;

import javafx.application.Platform;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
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

    /** Executes a write action on the FX Application Thread, blocking until completion or timeout. */
    protected void interact(Runnable action) {
        interact(action, defaultTimeout());
    }

    protected void interact(Runnable action, Duration timeout) {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        awaitLatch(latch, timeout);
        rethrow(failure.get());
    }

    /**
     * Reads a value from JavaFX state on the FX Application Thread, blocking until completion
     * or timeout. Use for any read that touches live JavaFX nodes or properties.
     */
    protected <T> T read(Supplier<T> supplier) {
        return read(supplier, defaultTimeout());
    }

    protected <T> T read(Supplier<T> supplier, Duration timeout) {
        return readOnFx(supplier, timeout);
    }

    /** FX-thread read usable from static resolvers before a POM instance exists. */
    static <T> T readOnFx(Supplier<T> supplier) {
        return readOnFx(supplier, DEFAULT_WAIT_TIMEOUT);
    }

    static <T> T readOnFx(Supplier<T> supplier, Duration timeout) {
        if (Platform.isFxApplicationThread()) {
            return supplier.get();
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                value.set(supplier.get());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        awaitLatchStatic(latch, timeout);
        rethrow(failure.get());
        return value.get();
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

    /** Waits until the predicate evaluates true on the FX thread, polling within a bounded deadline. */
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
        try {
            return Boolean.TRUE.equals(read(() -> supplier.getAsBoolean()));
        } catch (Exception ignored) {
            return false;
        }
    }

    private void sleep(long millis) {
        try { Thread.sleep(millis); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Wait interrupted", e);
        }
    }

    private void awaitLatch(CountDownLatch latch, Duration timeout) {
        awaitLatchStatic(latch, timeout);
    }

    private static void awaitLatchStatic(CountDownLatch latch, Duration timeout) {
        try {
            if (!latch.await(timeout.toMillis(), TimeUnit.MILLISECONDS))
                throw new TimeoutException("Interaction timed out after " + timeout);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interaction interrupted", e);
        }
    }

    private static void rethrow(Throwable failure) {
        if (failure == null) return;
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        throw new RuntimeException(failure);
    }

    // ── Custom exceptions ───────────────────────────────────────────────────

    public static class TimeoutException      extends RuntimeException { TimeoutException(String m) { super(m); } }
    public static class ElementNotFoundException extends RuntimeException { ElementNotFoundException(String m) { super(m); } }
}
