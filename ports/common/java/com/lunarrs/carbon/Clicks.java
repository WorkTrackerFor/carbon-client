package com.lunarrs.carbon;

/** Clicks in the last second, per mouse button. */
public final class Clicks {
    private static final int SIZE = 128;
    private final long[] times = new long[SIZE];
    private int head, count;

    public static final Clicks LEFT = new Clicks();
    public static final Clicks RIGHT = new Clicks();

    public void record(long now) {
        times[head] = now;
        head = (head + 1) % SIZE;
        if (count < SIZE) count++;
    }

    public int perSecond(long now) {
        return perSecond(now, 1.0);
    }

    /**
     * Clicks in the last `window` seconds, scaled to a per-second rate.
     * Walks newest to oldest and stops at the first expired click.
     */
    public int perSecond(long now, double window) {
        double w = Math.max(0.1, Math.min(5.0, window));
        long span = (long) (w * 1_000_000_000L);
        int n = 0;
        while (n < count && now - times[(head - 1 - n + SIZE) % SIZE] < span) n++;
        return w == 1.0 ? n : (int) Math.round(n / w);
    }
}
