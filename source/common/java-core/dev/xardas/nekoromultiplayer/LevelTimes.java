package dev.xardas.nekoromultiplayer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Average tick time of each dimension over the last 100 ticks, measured by ServerLevelMixin. */
public final class LevelTimes {
    private static final int SAMPLES = 100;
    private static final Map<ResourceKey<Level>, long[]> TIMES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Integer> NEXT = new ConcurrentHashMap<>();

    private LevelTimes() { }

    public static void record(ResourceKey<Level> level, long nanos) {
        long[] times = TIMES.computeIfAbsent(level, k -> new long[SAMPLES]);
        int i = NEXT.getOrDefault(level, 0);
        times[i] = nanos;
        NEXT.put(level, (i + 1) % SAMPLES);
    }

    public static double averageMs(ResourceKey<Level> level) {
        long[] times = TIMES.get(level);
        if (times == null) return 0;
        long sum = 0;
        int count = 0;
        for (long t : times) {
            if (t > 0) {
                sum += t;
                count++;
            }
        }
        return count == 0 ? 0 : sum / (double) count / 1_000_000.0;
    }
}
