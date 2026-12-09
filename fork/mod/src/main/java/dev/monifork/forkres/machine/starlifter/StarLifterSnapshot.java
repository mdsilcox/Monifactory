package dev.monifork.forkres.machine.starlifter;

import net.minecraft.network.FriendlyByteBuf;

/**
 * What only the server knows and the controller screen shows: the programmed circuit in the input buses, the
 * containment fluid in the input hatches, and the power the running recipe really draws. Built on the server once a
 * second and sent only when it changes. The rest (recipe, progress, formed) is synced by GregTech already.
 *
 * @param circuit       the programmed circuit, 0 if none
 * @param containmentMb stellar containment fluid in the input hatches, mB
 * @param voltage       the running recipe's voltage for one parallel, EU/t (0 when not running)
 * @param amperage      its amps times the parallels, so voltage x amperage is the real draw
 */
public record StarLifterSnapshot(int circuit, long containmentMb, long voltage, long amperage) {

    public static final StarLifterSnapshot EMPTY = new StarLifterSnapshot(0, 0, 0, 0);

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(circuit);
        buf.writeVarLong(containmentMb);
        buf.writeVarLong(voltage);
        buf.writeVarLong(amperage);
    }

    public static StarLifterSnapshot read(FriendlyByteBuf buf) {
        return new StarLifterSnapshot(buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong());
    }
}
