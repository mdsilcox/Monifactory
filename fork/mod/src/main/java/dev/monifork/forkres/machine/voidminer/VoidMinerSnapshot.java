package dev.monifork.forkres.machine.voidminer;

import net.minecraft.network.FriendlyByteBuf;

/**
 * What only the server knows and the controller screen shows. Built on the server once a second and sent only when it
 * changes; the rest (recipe, progress, formed) is synced by GregTech already.
 *
 * @param circuit         the programmed circuit in the input buses, 0 if none
 * @param drillHeads      void drill heads in the input buses
 * @param drillingFluidMb drilling fluid in the input hatches, mB
 * @param cryotheumMb     molten cryotheum in the input hatches, mB
 * @param voltage         the running recipe's voltage per amp, EU/t (0 when not running)
 * @param amperage        its amps
 * @param deposit         the deposit reading from the server script (logic.js, global hook), as JSON; "" without it
 */
public record VoidMinerSnapshot(int circuit, int drillHeads, long drillingFluidMb, long cryotheumMb, long voltage,
                                long amperage, String deposit) {

    public static final VoidMinerSnapshot EMPTY = new VoidMinerSnapshot(0, 0, 0, 0, 0, 0, "");

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(circuit);
        buf.writeVarInt(drillHeads);
        buf.writeVarLong(drillingFluidMb);
        buf.writeVarLong(cryotheumMb);
        buf.writeVarLong(voltage);
        buf.writeVarLong(amperage);
        buf.writeUtf(deposit);
    }

    public static VoidMinerSnapshot read(FriendlyByteBuf buf) {
        return new VoidMinerSnapshot(buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(),
                buf.readVarLong(), buf.readVarLong(), buf.readUtf());
    }
}
