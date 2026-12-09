package dev.monifork.forkres.machine.elevator;

import dev.monifork.forkres.client.render.RecipeColors;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeHandler;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the space elevator's controller page shows, gathered on the server from the machine (its recipe logic and
 * its input buses) and sent to the client as one small packet whenever it changes. The client draws only this, so
 * nothing on the page depends on what else the client happens to know.
 */
public final class ElevatorPageState {

    public static final String FREIGHT_MODULE = "kubejs:space_elevator_freight_module";
    public static final String PUMP_MODULE = "kubejs:space_elevator_pump_module";
    public static final String SAMPLE_PREFIX = "kubejs:space_elevator_sample_";
    static final int MAX_CARGO = 12;

    public boolean formed;
    public RecipeLogic.Status status = RecipeLogic.Status.IDLE;
    /** Why it waits, or why it sits idle with a route loaded (GT's words), or null. */
    public Component reason;
    public int progress, duration, parallels, circuit = -1;
    public long euPerTick;
    /** The running or last recipe's id path, or "" if it never ran. */
    public String recipe = "";
    public int[] colors = new int[0];
    public final List<Cargo> cargo = new ArrayList<>();
    public int freightModules, pumpModules;
    /** Whether the route's planet sample is in the input bus (true when the route needs none). */
    public boolean sampleLoaded;

    /** One output of a trip: an item or a fluid, with the amount the whole trip brings back. */
    public record Cargo(ItemStack item, FluidStack fluid, long amount) {}

    public ElevatorRoute route() {
        return ElevatorRoute.parse(recipe);
    }

    /** Server side: reads the machine as it is now. */
    public static ElevatorPageState capture(SpaceElevatorMachine machine) {
        ElevatorPageState s = new ElevatorPageState();
        s.formed = machine.isFormed();
        RecipeLogic logic = machine.getRecipeLogic();
        s.status = logic.getStatus();
        s.reason = logic.isWaiting() ? logic.getWaitingReason() : null;
        s.progress = logic.getProgress();
        s.duration = logic.getDuration();
        SpaceElevatorMachine.Trip trip = machine.lastTrip();
        if (trip != null) {
            GTRecipe r = trip.recipe();
            s.recipe = r.id == null ? "" : r.id.getPath();
            s.parallels = trip.parallels();
            s.colors = RecipeColors.fromData(r.data);
            if (logic.isWorking()) s.euPerTick = r.getInputEUt().getTotalEU();
            addCargo(s, r, ItemRecipeCapability.CAP, trip.scale());
            addCargo(s, r, FluidRecipeCapability.CAP, trip.scale());
        }
        if (s.formed) readBuses(s, machine);
        // Idle with a route loaded: GT's own words for why the last try failed (outputs full, the modifier's refusal).
        if (s.formed && s.status == RecipeLogic.Status.IDLE && !logic.getFailureReasons().isEmpty()) {
            s.reason = logic.getFailureReasons().get(0);
        }
        return s;
    }

    private static void addCargo(ElevatorPageState s, GTRecipe r, RecipeCapability<?> cap, int scale) {
        List<Content> contents = r.getOutputContents(cap);
        if (contents == null) return;
        for (Content c : contents) {
            if (s.cargo.size() >= MAX_CARGO) return;
            Object o = c.content;
            if (o instanceof SizedIngredient sized) {
                ItemStack[] items = sized.getInner().getItems();
                if (items.length > 0) {
                    s.cargo.add(new Cargo(items[0].copyWithCount(1), FluidStack.EMPTY, (long) sized.getAmount() * scale));
                }
            } else if (o instanceof Ingredient ing) {
                ItemStack[] items = ing.getItems();
                if (items.length > 0) {
                    s.cargo.add(new Cargo(items[0].copyWithCount(1), FluidStack.EMPTY, (long) items[0].getCount() * scale));
                }
            } else if (o instanceof FluidIngredient fluid) {
                FluidStack[] stacks = fluid.getStacks();
                if (stacks.length > 0) {
                    FluidStack one = stacks[0].copy();
                    one.setAmount(1);
                    s.cargo.add(new Cargo(ItemStack.EMPTY, one, (long) fluid.getAmount() * scale));
                }
            }
        }
    }

    /** Module counts, the programmed circuit and the route's sample, from every item input bus. */
    private static void readBuses(ElevatorPageState s, SpaceElevatorMachine machine) {
        ElevatorRoute route = s.route();
        String sample = route != null && route.needsSample() ? SAMPLE_PREFIX + route.key() : null;
        s.sampleLoaded = sample == null;
        Map<RecipeCapability<?>, List<IRecipeHandler<?>>> inputs = machine.getCapabilitiesFlat().get(IO.IN);
        if (inputs == null) return;
        List<IRecipeHandler<?>> handlers = inputs.get(ItemRecipeCapability.CAP);
        if (handlers == null) return;
        for (IRecipeHandler<?> handler : handlers) {
            for (Object o : handler.getContents()) {
                if (!(o instanceof ItemStack stack) || stack.isEmpty()) continue;
                if (IntCircuitBehaviour.isIntegratedCircuit(stack)) {
                    s.circuit = IntCircuitBehaviour.getCircuitConfiguration(stack);
                    continue;
                }
                var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
                String id = key == null ? "" : key.toString();
                if (id.equals(FREIGHT_MODULE)) s.freightModules += stack.getCount();
                else if (id.equals(PUMP_MODULE)) s.pumpModules += stack.getCount();
                else if (id.equals(sample)) s.sampleLoaded = true;
            }
        }
    }

    public byte[] toBytes() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(formed);
        buf.writeEnum(status);
        buf.writeBoolean(reason != null);
        if (reason != null) buf.writeComponent(reason);
        buf.writeVarInt(progress);
        buf.writeVarInt(duration);
        buf.writeVarInt(parallels);
        buf.writeVarInt(circuit + 1);
        buf.writeVarLong(euPerTick);
        buf.writeUtf(recipe);
        buf.writeVarIntArray(colors);
        buf.writeVarInt(cargo.size());
        for (Cargo c : cargo) {
            buf.writeBoolean(c.fluid().isEmpty());
            if (c.fluid().isEmpty()) buf.writeItem(c.item());
            else buf.writeFluidStack(c.fluid());
            buf.writeVarLong(c.amount());
        }
        buf.writeVarInt(freightModules);
        buf.writeVarInt(pumpModules);
        buf.writeBoolean(sampleLoaded);
        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        buf.release();
        return out;
    }

    public static ElevatorPageState fromBytes(byte[] bytes) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        ElevatorPageState s = new ElevatorPageState();
        s.formed = buf.readBoolean();
        s.status = buf.readEnum(RecipeLogic.Status.class);
        s.reason = buf.readBoolean() ? buf.readComponent() : null;
        s.progress = buf.readVarInt();
        s.duration = buf.readVarInt();
        s.parallels = buf.readVarInt();
        s.circuit = buf.readVarInt() - 1;
        s.euPerTick = buf.readVarLong();
        s.recipe = buf.readUtf();
        s.colors = buf.readVarIntArray();
        int n = Math.min(buf.readVarInt(), MAX_CARGO);
        for (int i = 0; i < n; i++) {
            boolean item = buf.readBoolean();
            ItemStack stack = item ? buf.readItem() : ItemStack.EMPTY;
            FluidStack fluid = item ? FluidStack.EMPTY : buf.readFluidStack();
            s.cargo.add(new Cargo(stack, fluid, buf.readVarLong()));
        }
        s.freightModules = buf.readVarInt();
        s.pumpModules = buf.readVarInt();
        s.sampleLoaded = buf.readBoolean();
        return s;
    }
}
