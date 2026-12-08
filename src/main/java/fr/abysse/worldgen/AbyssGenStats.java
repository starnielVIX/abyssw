package fr.abysse.worldgen;

import java.util.concurrent.atomic.AtomicLong;

/** Time spent shaping Abyss chunks, for the {@code /abysse genstats} benchmark command. */
public final class AbyssGenStats {
    private static final AtomicLong CHUNKS = new AtomicLong();
    private static final AtomicLong NANOS = new AtomicLong();
    private static final AtomicLong MAX_NANOS = new AtomicLong();

    private AbyssGenStats() {
    }

    static void record(long nanos) {
        CHUNKS.incrementAndGet();
        NANOS.addAndGet(nanos);
        MAX_NANOS.accumulateAndGet(nanos, Math::max);
    }

    public static long chunks() {
        return CHUNKS.get();
    }

    /** Average extra time per Abyss chunk, in milliseconds (vanilla terrain excluded). */
    public static double averageMillis() {
        long chunks = CHUNKS.get();
        return chunks == 0 ? 0 : NANOS.get() / 1e6 / chunks;
    }

    public static double maxMillis() {
        return MAX_NANOS.get() / 1e6;
    }

    public static void reset() {
        CHUNKS.set(0);
        NANOS.set(0);
        MAX_NANOS.set(0);
    }
}
