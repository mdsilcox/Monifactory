package dev.monifork.forkres.client.render.starlifter;

/**
 * The cross-fade between the star lifter's dormant look (idle but formed) and its live star (running). Plain math,
 * so it is unit tested without the game. {@code run} is 0 when idle and 1 when running.
 */
final class StarLifterIdle {

    private StarLifterIdle() {}

    /** Moves {@code run} toward 1 while running and toward 0 while idle, the whole way in {@code fadeTicks}. */
    static float step(float run, boolean running, float dtTicks, float fadeTicks) {
        float next = run + (running ? dtTicks : -dtTicks) / fadeTicks;
        return Math.max(0, Math.min(1, next));
    }

    /**
     * Ticks of game time between two moments (whole ticks plus the partial tick), never negative. The blend steps by
     * this rather than by frames drawn, so a lifter that switched while out of sight shows its new state at once.
     */
    static float elapsed(double lastAt, double nowAt) {
        return (float) Math.max(0, nowAt - lastAt);
    }

    /** How strongly the dormant star shows. */
    static float dormant(float run) {
        return 1 - run;
    }

    /** How strongly the live star shows. Always {@code 1 - dormant(run)}, so the core never goes blank. */
    static float active(float run) {
        return run;
    }
}
