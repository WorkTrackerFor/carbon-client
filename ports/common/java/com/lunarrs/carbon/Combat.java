package com.lunarrs.carbon;

/** Consecutive-hit tracker for the Combo HUD module. Shared by every port. */
public final class Combat {
    private static final long WINDOW_NANOS = 2_500_000_000L;
    private static int combo;
    private static long lastHit;

    public static synchronized void recordHit() {
        long now = System.nanoTime();
        combo = now - lastHit > WINDOW_NANOS ? 1 : combo + 1;
        lastHit = now;
    }

    public static synchronized int combo(long now) {
        if (now - lastHit > WINDOW_NANOS) return 0;
        return combo;
    }

    private Combat() {}
}
