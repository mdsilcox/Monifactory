package dev.monifork.forkres.machine.voidminer;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeHandler;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.List;
import java.util.function.Function;

/**
 * The void miner controllers (gtceu:void_miner_mk1 to mk4), picked from KubeJS with
 * {@code .machine(holder => new VoidMinerMachine(holder, mk, tier))} in void_miner/void_miner.js. Everything else
 * about the machine (recipes, modifier, pattern, render) stays on its KubeJS definition; this class only gives the
 * controller its own screen ({@link VoidMinerPanelWidget}, owner feedback round 1, item 4), with GregTech's text
 * panel kept on a second tab. It adds no saved or synced fields.
 *
 * <p>The deposit under the controller is read by the server script (logic.js), so a /reload still retunes it: the
 * script hands {@link #setScreenSource} a function that returns the reading as JSON.
 */
public class VoidMinerMachine extends WorkableElectricMultiblockMachine {

    private static final Logger LOG = LogUtils.getLogger();
    /** Keep in step with void_miner/constants.js (DRILL_HEAD, COOLANT) and recipes.js (drilling fluid). */
    public static final ResourceLocation DRILL_HEAD = new ResourceLocation("kubejs", "void_drill_head");
    public static final ResourceLocation COOLANT = new ResourceLocation("kubejs", "molten_cryotheum");
    public static final ResourceLocation DRILLING_FLUID = new ResourceLocation("gtceu", "drilling_fluid");
    /** The page: GT's standard width, a little taller for the energy line under the panel (as the star lifter's). */
    static final int PAGE_W = 190, PAGE_H = 137;

    private static volatile Function<VoidMinerMachine, String> screenSource;
    private static boolean warned;

    private final int mk;
    private final int tier;

    /**
     * One fixed signature, so Rhino has no overload to choose. {@code mk}: 1 to 4; {@code tier}: the GT voltage
     * index the Mk is built at (HV 3, EV 4, LuV 6, ZPM 7), for the badge's color.
     */
    public VoidMinerMachine(IMachineBlockEntity holder, int mk, int tier) {
        super(holder);
        this.mk = mk;
        this.tier = tier;
    }

    /** Called by the server script on every load: the function that reads the deposit for the screen. */
    public static void setScreenSource(Function<VoidMinerMachine, String> source) {
        screenSource = source;
        warned = false;
    }

    public int mk() {
        return mk;
    }

    public int tier() {
        return tier;
    }

    @Override
    public Widget createUIWidget() {
        WidgetGroup group = new WidgetGroup(0, 0, PAGE_W, PAGE_H);
        group.setBackground(GuiTextures.BACKGROUND_INVERSE);
        group.addWidget(new VoidMinerPanelWidget(4, 4, PAGE_W - 8, PAGE_H - 8, this));
        return group;
    }

    /** GregTech's own text page (energy, maintenance, problems, the KubeJS display lines), for the second tab. */
    Widget createTextPage() {
        return super.createUIWidget();
    }

    @Override
    public void attachSideTabs(TabsWidget sideTabs) {
        super.attachSideTabs(sideTabs);
        sideTabs.attachSubTab(new DetailsTab(this));
    }

    /** Server only: the programmed circuit in the input buses, 0 if none. The server script reads it too. */
    public int circuitInBuses() {
        int circuit = 0;
        for (IRecipeHandler<?> handler : getCapabilitiesFlat(IO.IN, ItemRecipeCapability.CAP)) {
            for (Object o : handler.getContents()) {
                if (o instanceof ItemStack stack && IntCircuitBehaviour.isIntegratedCircuit(stack)) {
                    circuit = IntCircuitBehaviour.getCircuitConfiguration(stack);
                }
            }
        }
        return circuit;
    }

    /**
     * Server only: what the screen needs that GregTech does not sync. The hatches and the energy container exist on
     * the server alone (they are gathered when the structure forms there).
     */
    VoidMinerSnapshot snapshot() {
        if (!isFormed()) return VoidMinerSnapshot.EMPTY;
        int heads = 0;
        for (IRecipeHandler<?> handler : getCapabilitiesFlat(IO.IN, ItemRecipeCapability.CAP)) {
            for (Object o : handler.getContents()) {
                if (o instanceof ItemStack stack && DRILL_HEAD.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))) {
                    heads += stack.getCount();
                }
            }
        }
        long drilling = 0, coolant = 0;
        for (IRecipeHandler<?> handler : getCapabilitiesFlat(IO.IN, FluidRecipeCapability.CAP)) {
            for (Object o : handler.getContents()) {
                if (o instanceof FluidStack fluid && !fluid.isEmpty()) {
                    ResourceLocation id = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
                    if (DRILLING_FLUID.equals(id)) drilling += fluid.getAmount();
                    if (COOLANT.equals(id)) coolant += fluid.getAmount();
                }
            }
        }
        long voltage = 0, amperage = 0;
        GTRecipe recipe = getRecipeLogic().getLastRecipe();
        if (recipe != null && getRecipeLogic().isWorking()) {
            EnergyStack eu = RecipeHelper.getRealEUt(recipe);
            voltage = eu.voltage();
            amperage = eu.amperage();
        }
        return new VoidMinerSnapshot(circuitInBuses(), heads, drilling, coolant, voltage, amperage, deposit());
    }

    /** The server script's reading, or "" before it has loaded or if it fails (logged once until the next load). */
    private String deposit() {
        Function<VoidMinerMachine, String> source = screenSource;
        if (source == null) return "";
        try {
            String json = source.apply(this);
            return json == null ? "" : json;
        } catch (RuntimeException e) {
            if (!warned) LOG.error("void miner screen: the server script's reading failed", e);
            warned = true;
            return "";
        }
    }

    /** The second tab: GregTech's text panel as it was. */
    private record DetailsTab(VoidMinerMachine machine) implements IFancyUIProvider {

        @Override
        public Widget createMainPage(FancyMachineUIWidget widget) {
            return machine.createTextPage();
        }

        @Override
        public IGuiTexture getTabIcon() {
            return GuiTextures.INFO_ICON;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("forkres.void_miner.gui.details");
        }

        @Override
        public List<Component> getTabTooltips() {
            return List.of(getTitle());
        }
    }
}
