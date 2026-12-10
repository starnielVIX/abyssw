package fr.abysse.worldgen;

import java.util.concurrent.atomic.AtomicLong;

/** Time spent shaping Abyss chunks, for the {@code /abysse genstats} benchmark command. */
public final class AbyssGenStats {
    private static final AtomicLong CHUNKS = new AtomicLong();
    private static final AtomicLong NANOS = new AtomicLong();
    private static final AtomicLong MAX_NANOS = new AtomicLong();
    private static final AtomicLong CITY_CHUNKS = new AtomicLong();
    private static final AtomicLong CITY_NANOS = new AtomicLong();
    private static final AtomicLong CITY_MAX_NANOS = new AtomicLong();

    private AbyssGenStats() {
    }

    static void record(long nanos) {
        CHUNKS.incrementAndGet();
        NANOS.addAndGet(nanos);
        MAX_NANOS.accumulateAndGet(nanos, Math::max);
    }

    /** Time spent planning and writing the town into one chunk that holds some of it. */
    static void recordCity(long nanos) {
        CITY_CHUNKS.incrementAndGet();
        CITY_NANOS.addAndGet(nanos);
        CITY_MAX_NANOS.accumulateAndGet(nanos, Math::max);
    }

    public static long cityChunks() {
        return CITY_CHUNKS.get();
    }

    public static double cityAverageMillis() {
        long chunks = CITY_CHUNKS.get();
        return chunks == 0 ? 0 : CITY_NANOS.get() / 1e6 / chunks;
    }

    public static double cityMaxMillis() {
        return CITY_MAX_NANOS.get() / 1e6;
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
        CITY_CHUNKS.set(0);
        CITY_NANOS.set(0);
        CITY_MAX_NANOS.set(0);
    }
}
