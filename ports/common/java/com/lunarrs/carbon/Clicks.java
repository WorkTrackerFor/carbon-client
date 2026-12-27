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

    /** Walks newest to oldest and stops at the first expired click. */
    public int perSecond(long now) {
        int n = 0;
        while (n < count && now - times[(head - 1 - n + SIZE) % SIZE] < 1_000_000_000L) n++;
        return n;
    }
}
