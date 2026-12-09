package dev.monifork.forkres.machine.elevator;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

import org.jetbrains.annotations.Nullable;

/**
 * The space elevator controller (both tiers): GT's workable multiblock with its own main page, the
 * {@link ElevatorPageWidget}, and GT's usual text panel (energy, maintenance, problems) kept one side tab away.
 * Saves only the last trip's recipe id and parallels, for the screen; a controller placed before it simply has none
 * yet. KubeJS creates it with
 * {@code .machine(holder => new SpaceElevatorMachine(holder))} (kubejs/startup_scripts/fork_resources/space_elevator).
 */
public class SpaceElevatorMachine extends WorkableElectricMultiblockMachine {

    protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER =
            new ManagedFieldHolder(SpaceElevatorMachine.class, WorkableElectricMultiblockMachine.MANAGED_FIELD_HOLDER);

    /** The last trip, for the screen: GT forgets the recipe when the machine goes idle. */
    private GTRecipe lastTrip;
    /** The last trip's recipe id and parallels, saved so the screen still knows the route after a reload. */
    @Persisted
    private String lastTripId = "";
    @Persisted
    private int lastTripParallels = 1;

    /**
     * A trip for the screen: the recipe, its parallels, and the factor its outputs still need (1 for the recipe GT
     * ran, which already carries the parallels; the parallels for a recipe read back from its saved id).
     */
    record Trip(GTRecipe recipe, int parallels, int scale) {}

    public SpaceElevatorMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return MANAGED_FIELD_HOLDER;
    }

    @Override
    public boolean beforeWorking(@Nullable GTRecipe recipe) {
        boolean starts = super.beforeWorking(recipe);
        if (starts && recipe != null) remember(recipe);
        return starts;
    }

    private void remember(GTRecipe recipe) {
        lastTrip = recipe;
        if (recipe.id != null) lastTripId = recipe.id.toString();
        lastTripParallels = Math.max(1, recipe.parallels);
    }

    /** GT's current or last recipe, else the last trip this machine ran, else the saved one; null if it never ran. */
    @Nullable
    Trip lastTrip() {
        GTRecipe now = getRecipeLogic().getLastRecipe();
        if (now != null && now != lastTrip) remember(now);
        if (lastTrip != null) return new Trip(lastTrip, Math.max(1, lastTrip.parallels), 1);
        ResourceLocation id = ResourceLocation.tryParse(lastTripId);
        if (id == null || lastTripId.isEmpty() || getLevel() == null) return null;
        return getLevel().getRecipeManager().byKey(id)
                .filter(r -> r instanceof GTRecipe)
                .map(r -> new Trip((GTRecipe) r, lastTripParallels, lastTripParallels))
                .orElse(null);
    }

    /** The main page: the same 190x125 frame GT draws, with the elevator page inside it. */
    @Override
    public Widget createUIWidget() {
        WidgetGroup group = new WidgetGroup(0, 0, 190, 125);
        group.addWidget(new ElevatorPageWidget(this, 4, 4, 182, 117));
        group.setBackground(GuiTextures.BACKGROUND_INVERSE);
        return group;
    }

    /** GT's own text page for this machine, for the details tab. */
    Widget gtPanel() {
        return super.createUIWidget();
    }

    @Override
    public void attachSideTabs(TabsWidget tabs) {
        super.attachSideTabs(tabs);
        tabs.attachSubTab(new Details());
    }

    /** The details tab: GT's text panel, as every other GT multiblock shows on its main page. */
    private final class Details implements IFancyUIProvider {

        @Override
        public Widget createMainPage(FancyMachineUIWidget widget) {
            return gtPanel();
        }

        @Override
        public IGuiTexture getTabIcon() {
            return new ItemStackTexture(Items.WRITABLE_BOOK);
        }

        @Override
        public Component getTitle() {
            return Component.translatable("forkres.space_elevator.gui.details");
        }
    }
}
