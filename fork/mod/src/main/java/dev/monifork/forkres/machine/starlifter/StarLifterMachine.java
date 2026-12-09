package dev.monifork.forkres.machine.starlifter;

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
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * The star lifter controllers (gtceu:star_lifter and gtceu:star_lifter_mk2), picked from KubeJS with
 * {@code .machine(holder => new StarLifterMachine(holder, tier))} in star_lifter/machines.js. Everything else about
 * the machine (recipes, modifier, pattern, render) stays on its KubeJS definition; this class only gives the
 * controller its own screen: the live star and depth gauge page ({@link StarLifterPanelWidget}), with GregTech's
 * text panel kept on a second tab. It adds no saved or synced fields.
 */
public class StarLifterMachine extends WorkableElectricMultiblockMachine {

    public static final ResourceLocation MERCURY_ORBIT = new ResourceLocation("ad_astra", "mercury_orbit");
    public static final ResourceLocation CONTAINMENT = new ResourceLocation("kubejs", "stellar_containment_fluid");
    /** The page: GT's standard width, a little taller for the energy line under the panel. */
    static final int PAGE_W = 190, PAGE_H = 137;

    private final int liftTier;

    /** One fixed signature, so Rhino has no overload to choose. {@code liftTier}: 1 for the Mk I, 2 for the Mk II. */
    public StarLifterMachine(IMachineBlockEntity holder, int liftTier) {
        super(holder);
        this.liftTier = liftTier;
    }

    public int liftTier() {
        return liftTier;
    }

    public boolean inOrbit() {
        Level level = getLevel();
        return level != null && level.dimension().location().equals(MERCURY_ORBIT);
    }

    @Override
    public Widget createUIWidget() {
        WidgetGroup group = new WidgetGroup(0, 0, PAGE_W, PAGE_H);
        group.setBackground(GuiTextures.BACKGROUND_INVERSE);
        group.addWidget(new StarLifterPanelWidget(4, 4, PAGE_W - 8, PAGE_H - 8, this));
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

    /**
     * Server only: what the screen needs that GregTech does not sync. The hatches and the energy container exist on
     * the server alone (they are gathered when the structure forms there).
     */
    StarLifterSnapshot snapshot() {
        if (!isFormed()) return StarLifterSnapshot.EMPTY;
        int circuit = 0;
        for (IRecipeHandler<?> handler : getCapabilitiesFlat(IO.IN, ItemRecipeCapability.CAP)) {
            for (Object o : handler.getContents()) {
                if (o instanceof ItemStack stack && IntCircuitBehaviour.isIntegratedCircuit(stack)) {
                    circuit = IntCircuitBehaviour.getCircuitConfiguration(stack);
                }
            }
        }
        long containment = 0;
        for (IRecipeHandler<?> handler : getCapabilitiesFlat(IO.IN, FluidRecipeCapability.CAP)) {
            for (Object o : handler.getContents()) {
                if (o instanceof FluidStack fluid && !fluid.isEmpty()
                        && CONTAINMENT.equals(ForgeRegistries.FLUIDS.getKey(fluid.getFluid()))) {
                    containment += fluid.getAmount();
                }
            }
        }
        long voltage = 0, amperage = 0;
        GTRecipe recipe = getRecipeLogic().getLastRecipe();
        if (recipe != null && getRecipeLogic().isWorking()) {
            // GT scales a parallel recipe's voltage, not its amps (EURecipeCapability.copyWithModifier), so a full
            // Mk I reads 3.9M EU/t at "1 A". Split it back into the voltage of one parallel and that many amps, as
            // RecipeHelper.getRecipeEUtTier does, so the line reads "2 A UHV".
            EnergyStack eu = RecipeHelper.getRealEUt(recipe);
            int parallels = Math.max(1, recipe.parallels);
            voltage = eu.voltage() / parallels;
            amperage = eu.amperage() * parallels;
        }
        return new StarLifterSnapshot(circuit, containment, voltage, amperage);
    }

    /** The second tab: GregTech's text panel as it was. */
    private record DetailsTab(StarLifterMachine machine) implements IFancyUIProvider {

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
            return Component.translatable("forkres.star_lifter.gui.details");
        }

        @Override
        public List<Component> getTabTooltips() {
            return List.of(getTitle());
        }
    }
}
