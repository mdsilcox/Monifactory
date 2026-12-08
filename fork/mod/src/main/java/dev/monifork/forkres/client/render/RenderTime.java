package dev.monifork.forkres.client.render;

/**
 * Animation time that stays exact in old worlds. Plain math with no Minecraft classes, so it is unit-tested.
 *
 * <p>A float holds a whole tick count exactly only up to 2^24 (about 16.7M ticks, under 10 real days), and past
 * about 8M ticks it already drops the partial tick, so {@code gameTime + partialTick} as a float stops changing
 * between ticks and {@code Mth.sin} of a large argument freezes. Both helpers here take the game time as a
 * {@code long}, reduce it with integer math first, and only then add the partial tick.
 */
public final class RenderTime {

    /**
     * {@link #time} wraps every this many ticks (one real hour). 72000 = 2^6 * 3^2 * 5^3, so any period that
     * divides it (20, 40, 60, 100, 120, 200, 400, 600, 1200, 2400, 3600 and so on) still loops with no jump. At
     * this size a float keeps the partial tick to about 0.008 ticks.
     */
    public static final long TIME_WRAP = 72_000L;

    private RenderTime() {}

    /** {@code gameTime} wrapped to [0, {@link #TIME_WRAP}) plus the partial tick. */
    public static float time(long gameTime, float partialTick) {
        return Math.floorMod(gameTime, TIME_WRAP) + partialTick;
    }

    /**
     * Where this frame is in a loop of {@code periodTicks} ticks, from 0 up to (not including) 1. Exact at any game
     * time: the reduction is integer math, and only a value under {@code periodTicks} meets the partial tick.
     * Multiply by {@code Mth.TWO_PI} for an angle; it comes back to 0 at the end of each loop with no jump.
     *
     * @throws IllegalArgumentException if {@code periodTicks} is not positive
     */
    public static float phase(long gameTime, float partialTick, long periodTicks) {
        if (periodTicks <= 0) throw new IllegalArgumentException("periodTicks must be positive: " + periodTicks);
        float p = (float) ((Math.floorMod(gameTime, periodTicks) + (double) partialTick) / periodTicks);
        // A partial tick just under 1 on the last tick can round up to exactly 1; that is the next loop's 0.
        return p >= 1f ? 0f : p;
    }
}
