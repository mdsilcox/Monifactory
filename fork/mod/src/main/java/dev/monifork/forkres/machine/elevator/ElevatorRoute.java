package dev.monifork.forkres.machine.elevator;

import org.jetbrains.annotations.Nullable;

/**
 * Which space elevator route a recipe is, read from its id (the recipes are built in
 * kubejs/server_scripts/fork_resources/space_elevator/recipes.js as {@code freight_<planet>}, {@code pump_<set>} and
 * {@code siphon_<planet>}), plus the controller page's small pure helpers. No Minecraft types, so it is unit tested.
 */
public record ElevatorRoute(Kind kind, String key) {

    public enum Kind {
        /** Freight module and a planet's sample: raw ores. */
        FREIGHT("freight_", 0),
        /** Pump module alone: gases from orbit. */
        PUMP("pump_", 1),
        /** Pump module and a planet's sample: that planet's fluids. */
        SIPHON("siphon_", 1);

        final String prefix;
        /** The module the route runs on: 0 freight, 1 pump (the recipe's "forkres_module" data). */
        public final int module;

        Kind(String prefix, int module) {
            this.prefix = prefix;
            this.module = module;
        }
    }

    /** The route of a recipe id path, or null when it isn't one of the elevator's routes. */
    public static @Nullable ElevatorRoute parse(@Nullable String path) {
        if (path == null) return null;
        String name = path.substring(path.lastIndexOf('/') + 1);
        for (Kind kind : Kind.values()) {
            if (name.startsWith(kind.prefix) && name.length() > kind.prefix.length()) {
                return new ElevatorRoute(kind, name.substring(kind.prefix.length()));
            }
        }
        return null;
    }

    /** Whether the route needs a planet's survey sample in the input bus. */
    public boolean needsSample() {
        return kind != Kind.PUMP;
    }

    /** Ad Astra's own sky texture of the destination planet, or null for the orbit pump. */
    public @Nullable String planetTexture() {
        return needsSample() ? "ad_astra:textures/environment/" + key + ".png" : null;
    }

    /** That texture's size in pixels: Ad Astra draws the Moon at 8x8, the planets at 16x16. */
    public int planetTextureSize() {
        return "moon".equals(key) ? 8 : 16;
    }

    /** How far up the tether the climber pod is, 0 to 1: up for the first half of the trip, back down after. */
    public static float podClimb(float progress) {
        if (!(progress > 0f) || progress >= 1f) return 0f;
        return progress < 0.5f ? progress * 2f : 2f - progress * 2f;
    }

    private static final String[] UNITS = { "k", "M", "B", "T" };

    /** A count in at most four characters, for a slot: 192, 1.5k, 19k, 192k, 1.2M. Rounds down. */
    public static String compact(long n) {
        if (n < 1000) return Long.toString(Math.max(0, n));
        double v = n;
        int unit = -1;
        while (v >= 1000 && unit < UNITS.length - 1) {
            v /= 1000;
            unit++;
        }
        if (v < 10) {
            long tenths = (long) Math.floor(v * 10);
            return (tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10) + UNITS[unit];
        }
        return (long) Math.floor(v) + UNITS[unit];
    }
}
