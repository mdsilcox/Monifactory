package dev.monifork.forkres.machine.starlifter;

import dev.monifork.forkres.client.render.RecipeColors;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Containment;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Gauge;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.State;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Status;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec2;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The star lifter's controller page (owner feedback round 1, item 4; concept and mockup in the notes folder,
 * gui-star-lifter.md). Left, a strip with the live star in its containment ring over a depth gauge; right, the
 * layer and status, the lift bar, the plasma yield, what the plasma separates into on centrifuge circuits 1 and 2,
 * the containment tile, and the energy line. All drawn here; {@link StarLifterScreenModel} decides what it says.
 *
 * <p>Sync: GregTech already syncs the recipe logic (status, last recipe, progress) and whether the structure is
 * formed. The rest comes from {@link StarLifterMachine#snapshot()} on the server, once a second, sent when it
 * changes. Everything that touches client classes is {@code @OnlyIn(Dist.CLIENT)}.
 */
public class StarLifterPanelWidget extends Widget {

    static final String[] DEPTH_NAMES = { "", "shallow", "middle", "deep" };
    /** Fallback star, corona and stream colors per depth (star_lifter/constants.js), before a recipe has run. */
    private static final int[][] DEPTH_COLORS = {
        {},
        { 0xFFE9A8, 0xFFB347, 0xBFE3FF },
        { 0xFF8A3D, 0xFF4E1F, 0x7CFFB2 },
        { 0xA8C4FF, 0x5A3BFF, 0xFFD34D },
    };
    /** The plasmas' own colors (star_lifter/registry.js), for the gauge bands. */
    private static final int[] BAND_COLORS = { 0xFFE38A, 0xFF7A2E, 0x8FB0FF };
    private static final int STRIP = 50, STAR_H = 46, CELL = 13, PER_ROW = 9;
    private static final int SPACE = 0xFF07070D, PANEL = 0xFF1E1E24, WELL = 0xFF0C0C10;
    private static final int WHITE = 0xFFFFFFFF, DIM = 0xFFA0A0B4, LABEL = 0xFF8A8AA0;

    private final StarLifterMachine machine;
    private StarLifterSnapshot snapshot = StarLifterSnapshot.EMPTY;
    private int refresh;

    public StarLifterPanelWidget(int x, int y, int width, int height, StarLifterMachine machine) {
        super(x, y, width, height);
        this.machine = machine;
    }

    // ---- Sync (server to client) ----

    @Override
    public void writeInitialData(FriendlyByteBuf buf) {
        super.writeInitialData(buf);
        snapshot = machine.snapshot();
        snapshot.write(buf);
    }

    @Override
    public void readInitialData(FriendlyByteBuf buf) {
        super.readInitialData(buf);
        snapshot = StarLifterSnapshot.read(buf);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (++refresh < 20) return;
        refresh = 0;
        StarLifterSnapshot now = machine.snapshot();
        if (!now.equals(snapshot)) {
            snapshot = now;
            writeUpdateInfo(0, now::write);
        }
    }

    @Override
    public void readUpdateInfo(int id, FriendlyByteBuf buf) {
        if (id == 0) snapshot = StarLifterSnapshot.read(buf);
        else super.readUpdateInfo(id, buf);
    }

    // ---- What to show (client) ----

    /** The depth on show: the circuit in the buses if it picks one, else the running recipe's. */
    private int depth() {
        if (snapshot.circuit() >= 1 && snapshot.circuit() <= 3) return snapshot.circuit();
        GTRecipe last = machine.getRecipeLogic().getLastRecipe();
        return last != null ? last.data.getInt("forkres_depth") : 0;
    }

    /** The last recipe, if it lifts from the depth on show (a modifier's copy: parallels and overclock applied). */
    private GTRecipe recipeFor(int depth) {
        GTRecipe last = machine.getRecipeLogic().getLastRecipe();
        return last != null && last.data.getInt("forkres_depth") == depth ? last : null;
    }

    private State state() {
        RecipeLogic logic = machine.getRecipeLogic();
        State s = new State();
        s.inOrbit = machine.inOrbit();
        s.formed = machine.isFormed();
        s.tier = machine.liftTier();
        s.circuit = snapshot.circuit();
        s.working = logic.isWorking();
        s.waiting = logic.isWaiting();
        s.containmentMb = snapshot.containmentMb();
        return s;
    }

    private static int[] colors(int depth, GTRecipe recipe) {
        int[] fallback = DEPTH_COLORS[Math.max(0, Math.min(3, depth))];
        if (fallback.length == 0) fallback = DEPTH_COLORS[1];
        return recipe == null ? fallback : RecipeColors.of(recipe, fallback);
    }

    private static Fluid fluid(String path) {
        return ForgeRegistries.FLUIDS.getValue(new ResourceLocation("kubejs", path));
    }

    /** mB of a fluid among a recipe's inputs or outputs. */
    private static long fluidAmount(List<Content> contents, Fluid fluid) {
        long total = 0;
        if (contents == null) return 0;
        for (Content c : contents) {
            if (c.content instanceof FluidIngredient ing) {
                for (FluidStack stack : ing.getStacks()) {
                    if (stack.getFluid() == fluid) total += stack.getAmount();
                }
            }
        }
        return total;
    }

    /** The star lifter recipe for a depth, as written (no parallels), from the recipe manager on this side. */
    private GTRecipe baseRecipe(int depth) {
        Level level = machine.getLevel();
        GTRecipeType type = GTRegistries.RECIPE_TYPES.get(new ResourceLocation("gtceu", "star_lifter"));
        if (level == null || type == null) return null;
        for (GTRecipe r : level.getRecipeManager().getAllRecipesFor(type)) {
            if (r.data.getInt("forkres_depth") == depth) return r;
        }
        return null;
    }

    /** One output of a separation fraction, ready to draw: an item or a fluid, its amount and chance. */
    private record Output(ItemStack item, FluidStack fluid, int chance, int maxChance) {}

    /** The separation fractions of a depth's plasma, ordered by id (bulk, then rare), each as its outputs. */
    private List<List<Output>> fractions(int depth) {
        List<List<Output>> rows = new ArrayList<>();
        Level level = machine.getLevel();
        if (level == null || depth < 1) return rows;
        String marker = "star_lifter/separate_" + DEPTH_NAMES[depth] + "_";
        List<GTRecipe> recipes = new ArrayList<>();
        for (GTRecipe r : level.getRecipeManager().getAllRecipesFor(GTRecipeTypes.CENTRIFUGE_RECIPES)) {
            if (r.getId().getPath().contains(marker)) recipes.add(r);
        }
        recipes.sort(Comparator.comparing(r -> r.getId().toString()));
        for (GTRecipe r : recipes) {
            List<Output> row = new ArrayList<>();
            List<Content> items = r.outputs.get(ItemRecipeCapability.CAP);
            if (items != null) for (Content c : items) {
                if (c.content instanceof Ingredient ing && ing.getItems().length > 0) {
                    ItemStack stack = ing.getItems()[0].copy();
                    if (ing instanceof SizedIngredient sized) stack.setCount(sized.getAmount());
                    row.add(new Output(stack, null, c.chance, c.maxChance));
                }
            }
            List<Content> fluids = r.outputs.get(FluidRecipeCapability.CAP);
            if (fluids != null) for (Content c : fluids) {
                if (c.content instanceof FluidIngredient ing && ing.getStacks().length > 0) {
                    row.add(new Output(null, ing.getStacks()[0].copy(), c.chance, c.maxChance));
                }
            }
            rows.add(row);
        }
        return rows;
    }

    // ---- Drawing (client) ----

    @OnlyIn(Dist.CLIENT)
    @Override
    public void drawInBackground(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        super.drawInBackground(g, mouseX, mouseY, partialTicks);
        Position p = getPosition();
        Size s = getSize();
        float t = getGui() == null ? 0 : getGui().getTickCount() + partialTicks;
        int depth = depth();
        GTRecipe recipe = recipeFor(depth);
        State st = state();
        RecipeLogic logic = machine.getRecipeLogic();
        float progress = st.working && logic.getDuration() > 0 ? (float) logic.getProgress() / logic.getDuration() : 0;
        long burn = recipe == null ? 0
                : StarLifterScreenModel.perMinute(fluidAmount(recipe.inputs.get(FluidRecipeCapability.CAP),
                        fluid("stellar_containment_fluid")), Math.max(1, logic.getDuration()));
        Containment containment = StarLifterScreenModel.containment(st.containmentMb, st.working ? burn : 0);

        DrawerHelper.drawSolidRect(g, p.x, p.y, s.width, s.height, PANEL);
        drawStar(g, p.x, p.y, t, depth, recipe, st, containment);
        drawGauge(g, p.x, p.y + STAR_H + 2, s.height - STAR_H - 2, t, depth, st, progress);
        drawPanel(g, p.x + STRIP + 4, p.y, s.width - STRIP - 6, depth, recipe, st, progress, burn, containment);
    }

    @OnlyIn(Dist.CLIENT)
    private void drawStar(GuiGraphics g, int x0, int y0, float t, int depth, GTRecipe recipe, State st,
                          Containment containment) {
        DrawerHelper.drawSolidRect(g, x0, y0, STRIP, STAR_H + 1, SPACE);
        for (int i = 0; i < 18; i++) {
            DrawerHelper.drawSolidRect(g, x0 + (i * 37) % STRIP, y0 + (i * 53) % STAR_H, 1, 1,
                    i % 3 == 0 ? 0xFFA0A0C0 : 0xFF5A5A70);
        }
        int[] c = colors(depth, recipe);
        int star = c[0], corona = c.length > 1 ? c[1] : c[0], stream = c.length > 2 ? c[2] : c[0];
        int cx = x0 + STRIP / 2, cy = y0 + 23;
        float glow = st.working ? 1f : 0.45f;
        for (int r = 15; r >= 9; r--) {
            float a = (0.16f + 0.08f * (float) Math.sin(t / 7 + r)) * glow;
            disc(g, cx, cy, r, mix(corona, SPACE, 1 - a * 1.6f));
        }
        disc(g, cx, cy, 8, 0xFF000000 | star);
        disc(g, cx - 2, cy - 2, 3, mix(star, 0xFFFFFF, 0.6f));
        // The containment ring with its coil nodes; its color is the containment status.
        int ring = 0xFF000000 | containment.color;
        for (int i = 0; i < 96; i++) {
            double a = i / 96.0 * Math.PI * 2;
            DrawerHelper.drawSolidRect(g, cx + (int) Math.round(Math.cos(a) * 21), cy + (int) Math.round(Math.sin(a) * 7),
                    1, 1, ring);
        }
        int nodes = machine.liftTier() >= 2 ? 8 : 4;
        for (int i = 0; i < nodes; i++) {
            double a = i * Math.PI * 2 / nodes + t / 90;
            float nx = cx + (float) Math.cos(a) * 21, ny = cy + (float) Math.sin(a) * 7;
            if (st.working) {
                int col = mix(stream, SPACE, 0.35f + 0.3f * (float) Math.sin(t / 4 + i));
                DrawerHelper.drawLines(g, List.of(new Vec2(cx, cy), new Vec2(nx, ny)), col, col, 1);
            }
            DrawerHelper.drawSolidRect(g, Math.round(nx) - 1, Math.round(ny) - 1, 3, 3, 0xFFD8D0FF);
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void drawGauge(GuiGraphics g, int x0, int y0, int h, float t, int depth, State st, float progress) {
        Gauge gauge = StarLifterScreenModel.gauge(h);
        DrawerHelper.drawSolidRect(g, x0, y0, STRIP, h, SPACE);
        text(g, Component.translatable("forkres.star_lifter.gui.depth").getString(), x0 + STRIP / 2f, y0 + 1, LABEL,
                0.75f, true);
        for (int band = 0; band < 3; band++) {
            int by = y0 + gauge.bandTop(band), bh = gauge.bandHeight();
            boolean locked = st.tier < 2 && band == 2, chosen = band == depth - 1;
            for (int y = 0; y < bh; y++) {
                float wob = (float) Math.sin((y + t / 3) / 3 + band) * 0.08f;
                float dark = (locked ? 0.75f : 0.45f) - (chosen ? 0.35f : 0) + wob;
                DrawerHelper.drawSolidRect(g, x0 + 9, by + y, 34, 1, mix(BAND_COLORS[band], SPACE, dark));
            }
            if (locked) {
                for (int k = 0; k < 34 + bh; k += 4) {
                    for (int y = 0; y < bh; y++) {
                        int x = k - y;
                        if (x >= 0 && x < 34) DrawerHelper.drawSolidRect(g, x0 + 9 + x, by + y, 1, 1, 0x88000000);
                    }
                }
                DrawerHelper.drawSolidRect(g, x0 + 13, by + bh / 2 - 4, 26, 8, SPACE);
                text(g, "MK II", x0 + 26, by + bh / 2f - 2.5f, 0xFFE05050, 0.75f, true);
            }
            text(g, String.valueOf(band + 1), x0 + 4.5f, by + bh / 2f - 3, chosen ? WHITE : 0xFF6A6A80, 0.75f, true);
        }
        int top = y0 + gauge.bandTop(0) - 1;
        int end = y0 + gauge.probeEnd(depth, st.tier);
        DrawerHelper.drawSolidRect(g, x0 + 25, top, 2, Math.max(1, end - top), 0xFFD8D8E8);
        DrawerHelper.drawSolidRect(g, x0 + 23, end - 1, 6, 3, WHITE);
        if (st.working) {
            int[] c = colors(depth, recipeFor(depth));
            int bead = 0xFF000000 | c[Math.min(2, c.length - 1)];
            for (int k = 0; k < 4; k++) {
                float f = (progress + k / 4f) % 1f;
                DrawerHelper.drawSolidRect(g, x0 + 25, Math.round(end - f * (end - top)), 2, 2, bead);
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void drawPanel(GuiGraphics g, int x, int y0, int w, int depth, GTRecipe recipe, State st, float progress,
                           long burn, Containment containment) {
        NumberFormat num = NumberFormat.getIntegerInstance(Locale.US);
        RecipeLogic logic = machine.getRecipeLogic();
        // Header: the layer, the circuit, then the status dot and its word.
        String layer = depth >= 1 ? Component.translatable("forkres.star_lifter.gui.layer." + depth).getString()
                : Component.translatable("forkres.star_lifter.gui.layer.none").getString();
        text(g, layer, x, y0 + 3, WHITE, 1, false);
        if (snapshot.circuit() > 0) text(g, "#" + snapshot.circuit(), x + w - 1 - width("#" + snapshot.circuit(), 0.75f),
                y0 + 4, LABEL, 0.75f, false);
        Status status = StarLifterScreenModel.status(st);
        int lamp = 0xFF000000 | status.kind().color;
        disc(g, x + 2, y0 + 16, 2, lamp);
        text(g, Component.translatable(status.key()).getString(), x + 7, y0 + 14, lamp, 0.75f, false);
        // Lift bar.
        DrawerHelper.drawSolidRect(g, x, y0 + 22, w, 4, WELL);
        int band = depth >= 1 ? BAND_COLORS[depth - 1] : 0x6A6A80;
        DrawerHelper.drawSolidRect(g, x, y0 + 22, Math.round(w * progress), 4, 0xFF000000 | band);
        float secs = logic.getDuration() / 20f;
        int parallels = recipe != null && st.working ? recipe.parallels : 0;
        text(g, Component.translatable("forkres.star_lifter.gui.lift", String.format(Locale.US, "%.1f", progress * secs),
                String.format(Locale.US, "%.1f", secs), parallels).getString(), x, y0 + 28, DIM, 0.75f, false);
        // Plasma yield.
        text(g, Component.translatable("forkres.star_lifter.gui.yield").getString(), x, y0 + 37, LABEL, 0.75f, false);
        Fluid plasma = depth >= 1 ? fluid("stellar_plasma_" + DEPTH_NAMES[depth]) : null;
        DrawerHelper.drawSolidRect(g, x, y0 + 43, 18, 18, WELL);
        if (plasma != null) drawFluid(g, plasma, x + 1, y0 + 44, 16);
        String perRun, perMin;
        if (recipe != null && st.working) {
            long mb = fluidAmount(recipe.outputs.get(FluidRecipeCapability.CAP), plasma);
            perRun = Component.translatable("forkres.star_lifter.gui.per_run", StarLifterScreenModel.amount(mb)).getString();
            perMin = Component.translatable("forkres.star_lifter.gui.per_minute",
                    StarLifterScreenModel.amount(StarLifterScreenModel.perMinute(mb, logic.getDuration()))).getString();
        } else {
            GTRecipe base = depth >= 1 ? baseRecipe(depth) : null;
            long mb = base == null ? 0 : fluidAmount(base.outputs.get(FluidRecipeCapability.CAP), plasma);
            perRun = Component.translatable("forkres.star_lifter.gui.per_run", StarLifterScreenModel.amount(mb)).getString();
            perMin = Component.translatable(base == null ? "forkres.star_lifter.gui.pick_depth" : "forkres.star_lifter.gui.idle_rate",
                    StarLifterScreenModel.amount(base == null ? 0 : StarLifterScreenModel.perMinute(mb, base.duration))).getString();
        }
        text(g, perRun, x + 22, y0 + 44, WHITE, 1, false);
        text(g, perMin, x + 22, y0 + 54, DIM, 0.75f, false);
        // What the plasma separates into, one row per centrifuge circuit.
        text(g, Component.translatable("forkres.star_lifter.gui.separates").getString(), x, y0 + 64, LABEL, 0.75f, false);
        List<List<Output>> rows = fractions(depth);
        for (int r = 0; r < Math.min(2, rows.size()); r++) {
            int ry = y0 + 70 + r * (CELL + 1);
            text(g, String.valueOf(r + 1), x + 2, ry + 3, LABEL, 0.75f, true);
            List<Output> row = rows.get(r);
            for (int i = 0; i < Math.min(PER_ROW, row.size()); i++) {
                int cx = x + 6 + i * CELL;
                DrawerHelper.drawSolidRect(g, cx, ry, CELL - 1, CELL - 1, WELL);
                if (i == PER_ROW - 1 && row.size() > PER_ROW) {
                    text(g, "+" + (row.size() - PER_ROW + 1), cx + 6, ry + 3, DIM, 0.75f, true);
                } else {
                    drawOutput(g, row.get(i), cx + 1, ry + 1);
                }
            }
        }
        // Containment tile.
        int ty = y0 + 99;
        int border = 0xFF000000 | containment.color;
        DrawerHelper.drawBorder(g, x + 1, ty + 1, w - 2, 18, border, 1);
        Fluid cf = fluid("stellar_containment_fluid");
        if (cf != null) drawFluid(g, cf, x + 3, ty + 3, 14);
        text(g, Component.translatable("forkres.star_lifter.gui.containment").getString(), x + 20, ty + 3, WHITE, 0.75f, false);
        String detail = burn > 0 && st.working
                ? Component.translatable("forkres.star_lifter.gui.containment_burn",
                        StarLifterScreenModel.amount(st.containmentMb), StarLifterScreenModel.amount(burn)).getString()
                : StarLifterScreenModel.amount(st.containmentMb);
        text(g, detail, x + 20, ty + 11, DIM, 0.6f, false);
        String word = Component.translatable(containment.key).getString();
        text(g, word, x + w - 3 - width(word, 0.75f), ty + 7, border, 0.75f, false);
        // Energy line.
        String energy = snapshot.voltage() > 0
                ? Component.translatable("forkres.star_lifter.gui.energy", num.format(snapshot.voltage() * snapshot.amperage()),
                        snapshot.amperage(), GTValues.VN[GTUtil.getTierByVoltage(snapshot.voltage())]).getString()
                : Component.translatable("forkres.star_lifter.gui.energy_none").getString();
        text(g, energy, x, y0 + 122, DIM, 0.75f, false);
    }

    @OnlyIn(Dist.CLIENT)
    private static void drawOutput(GuiGraphics g, Output o, int x, int y) {
        if (o.item() != null) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.6875f, 0.6875f, 1);
            g.renderItem(o.item(), 0, 0);
            g.pose().popPose();
        } else {
            drawFluid(g, o.fluid().getFluid(), x, y, 11);
        }
    }

    // ---- Tooltips (client) ----

    @OnlyIn(Dist.CLIENT)
    @Override
    public void drawInForeground(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        super.drawInForeground(g, mouseX, mouseY, partialTicks);
        if (getGui() == null || !isMouseOverElement(mouseX, mouseY)) return;
        List<Component> tip = tooltip(mouseX - getPosition().x, mouseY - getPosition().y);
        if (!tip.isEmpty()) getGui().getModularUIGui().setHoverTooltip(tip, ItemStack.EMPTY, null, null);
    }

    @OnlyIn(Dist.CLIENT)
    private List<Component> tooltip(int mx, int my) {
        List<Component> tip = new ArrayList<>();
        int depth = depth();
        int x = STRIP + 4;
        // A separation output.
        if (mx >= x + 6 && my >= 70 && my < 70 + 2 * (CELL + 1)) {
            int r = (my - 70) / (CELL + 1), i = (mx - x - 6) / CELL;
            List<List<Output>> rows = fractions(depth);
            if (r < rows.size() && i < rows.get(r).size() && i < PER_ROW) {
                List<Output> row = rows.get(r);
                if (i == PER_ROW - 1 && row.size() > PER_ROW) {
                    for (int k = i; k < row.size(); k++) tip.add(describe(row.get(k)));
                } else {
                    tip.add(describe(row.get(i)));
                }
                tip.add(Component.translatable("forkres.star_lifter.gui.circuit_hint", r + 1));
            }
            return tip;
        }
        // A depth band.
        Gauge gauge = StarLifterScreenModel.gauge(getSize().height - STAR_H - 2);
        int gy = my - STAR_H - 2;
        for (int band = 0; band < 3; band++) {
            if (mx >= 9 && mx < 43 && gy >= gauge.bandTop(band) && gy < gauge.bandTop(band) + gauge.bandHeight()) {
                tip.add(Component.translatable("forkres.star_lifter.gui.layer." + (band + 1)));
                tip.add(Component.translatable("forkres.star_lifter.gui.circuit_hint", band + 1));
                if (band == 2 && machine.liftTier() < 2) tip.add(Component.translatable("forkres.star_lifter.needs_mk2"));
            }
        }
        return tip;
    }

    private static Component describe(Output o) {
        String chance = o.chance() < o.maxChance() && o.maxChance() > 0
                ? String.format(Locale.US, " (%d%%)", Math.round(100.0 * o.chance() / o.maxChance())) : "";
        if (o.item() != null) {
            return Component.literal(o.item().getCount() + " x ").append(o.item().getHoverName()).append(chance);
        }
        return Component.literal(StarLifterScreenModel.amount(o.fluid().getAmount()) + " ").append(o.fluid().getDisplayName())
                .append(chance);
    }

    // ---- Small drawing helpers (client) ----

    @OnlyIn(Dist.CLIENT)
    private static void text(GuiGraphics g, String s, float x, float y, int color, float scale, boolean center) {
        DrawerHelper.drawStringSized(g, s, x, y, color, false, scale, center);
    }

    /** A fluid's still texture in a square, through LDLib's own fluid stack type. */
    @OnlyIn(Dist.CLIENT)
    private static void drawFluid(GuiGraphics g, Fluid fluid, int x, int y, int size) {
        DrawerHelper.drawFluidForGui(g, com.lowdragmc.lowdraglib.side.fluid.FluidStack.create(fluid, 1000), x, y, size, size);
    }

    @OnlyIn(Dist.CLIENT)
    private static float width(String s, float scale) {
        return net.minecraft.client.Minecraft.getInstance().font.width(s) * scale;
    }

    @OnlyIn(Dist.CLIENT)
    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    /** a toward b by t (0 keeps a, 1 gives b), as an opaque ARGB color. */
    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gr = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | bl;
    }
}
