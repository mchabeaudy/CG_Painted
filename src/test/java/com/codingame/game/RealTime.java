package com.codingame.game;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The tests that depend on the speed of the machine: games between bots running in their own JVM, which
 * have 50 ms per turn, and speed measures. They only run with {@code -Dpainted.perf=true} (the GitHub CI does
 * it): on a slow or loaded build machine, such as CodinGame's own build, the bots time out and the build
 * would fail although the game is fine.
 */
public final class RealTime {

    private RealTime() {
    }

    /** Skips the calling test (or class, from a {@code @BeforeAll}) unless real time tests are asked for. */
    public static void assumeEnabled() {
        assumeTrue(Boolean.getBoolean("painted.perf"), "real time test skipped (run with -Dpainted.perf=true)");
    }
}
