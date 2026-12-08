package dev.monifork.forkres.client;

import dev.monifork.forkres.client.render.elevator.SpaceElevatorRenders;
import dev.monifork.forkres.client.render.sample.SampleRenders;
import dev.monifork.forkres.client.render.starlifter.StarLifterRenders;
import dev.monifork.forkres.client.render.voidminer.VoidMinerRenders;

/** Client setup. Each system registers its own render types in its own package, so lanes never share a file. */
public final class ForkResClient {

    private ForkResClient() {}

    public static void init() {
        SampleRenders.register();
        VoidMinerRenders.register();
        SpaceElevatorRenders.register();
        StarLifterRenders.register();
    }
}
