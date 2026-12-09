package dev.monifork.forkres.machine.voidminer;

import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.Kind;
import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.State;
import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.Status;
import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.Tile;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.registries.ForgeRegistries;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The void miner's controller page (owner feedback round 1, item 4; concept and mockup in the notes folder,
 * gui-void-miner.md). Left, a strip with the Mk badge, the drill descending a glass shaft with the run's progress and
 * the void rift below in the deposit's ore colors; right, the deposit and status, the run bar, the ore per run, the
 * booster and yield tiles, the arrow to the next deposit, and the energy line. {@link VoidMinerScreenModel} decides
 * what it says.
 *
 * <p>Sync: GregTech already syncs the recipe logic (status, last recipe, progress) and whether the structure is
 * formed. The rest comes from {@link VoidMinerMachine#snapshot()} on the server, once a second, sent when it changes.
 * Everything that touches client classes is {@code @OnlyIn(Dist.CLIENT)}.
 */
public class VoidMinerPanelWidget extends Widget {

    private static final int STRIP = 50, SLOT = 20, MAX_ORES = 6;
    private static final int SPACE = 0xFF07070D, PANEL = 0xFF1E1E24, WELL = 0xFF0C0C10;
    private static final int WHITE = 0xFFFFFFFF, DIM = 0xFFA0A0B4, LABEL = 0xFF8A8AA0, GOLD = 0xFFFFB02E;
    private static final int GLASS = 0xFF4A6A80, CASING = 0xFF5A5F6A;

    private final VoidMinerMachine machine;
    private VoidMinerSnapshot snapshot = VoidMinerSnapshot.EMPTY;
    private Info info = Info.EMPTY;
    private int refresh;

    public VoidMinerPanelWidget(int x, int y, int width, int height, VoidMinerMachine machine) {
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
        setSnapshot(VoidMinerSnapshot.read(buf));
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (++refresh < 20) return;
        refresh = 0;
        VoidMinerSnapshot now = machine.snapshot();
        if (!now.equals(snapshot)) {
            snapshot = now;
            writeUpdateInfo(0, now::write);
        }
    }

    @Override
    public void readUpdateInfo(int id, FriendlyByteBuf buf) {
        if (id == 0) setSnapshot(VoidMinerSnapshot.read(buf));
        else super.readUpdateInfo(id, buf);
    }

    private void setSnapshot(VoidMinerSnapshot s) {
        snapshot = s;
        info = Info.parse(s.deposit());
    }

    // ---- The server script's reading, parsed (client) ----

    /** One ore of the deposit: its raw ore item, share of the deposit in percent, count per run and color. */
    record Ore(Item item, int share, int count, int color) {}

    /** The nearest deposit of another kind (or, with no deposit here, the nearest at all). */
    record Next(String deposit, int blocks, String dir, int mk) {}

    /** What logic.js's screen reading says; EMPTY when it is missing (the page then shows what GT knows). */
    record Info(boolean known, String deposit, int depositMk, boolean seam, int yield, boolean powerOk,
                String needsTier, boolean modeKnown, int fluidMb, int coolantMb, boolean head, String cryoBoost,
                String headBoost, int parallels, List<Ore> ores, Next next, boolean nearest, int within) {

        static final Info EMPTY = new Info(false, "", 0, false, 0, true, "", false, 0, 0, false, "", "", 1,
                List.of(), null, false, 0);

        static Info parse(String json) {
            if (json == null || json.isEmpty()) return EMPTY;
            try {
                JsonObject o = JsonParser.parseString(json).getAsJsonObject();
                List<Ore> ores = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("ores")) {
                    JsonObject ore = e.getAsJsonObject();
                    Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(ore.get("item").getAsString()));
                    if (item != null) {
                        ores.add(new Ore(item, ore.get("share").getAsInt(), ore.get("count").getAsInt(),
                                ore.get("color").getAsInt()));
                    }
                }
                Next next = null;
                if (o.has("next") && o.get("next").isJsonObject()) {
                    JsonObject n = o.getAsJsonObject("next");
                    next = new Next(n.get("dep").getAsString(), n.get("blocks").getAsInt(), n.get("dir").getAsString(),
                            n.get("mk").getAsInt());
                }
                JsonObject mode = o.getAsJsonObject("mode");
                return new Info(true, o.get("dep").getAsString(), o.get("depMk").getAsInt(), o.get("seam").getAsBoolean(),
                        o.get("yield").getAsInt(), o.get("powerOk").getAsBoolean(), o.get("needsTier").getAsString(),
                        mode.get("known").getAsBoolean(), mode.get("fluid").getAsInt(), mode.get("coolant").getAsInt(),
                        mode.get("head").getAsBoolean(), o.get("cryoBoost").getAsString(), o.get("headBoost").getAsString(),
                        Math.max(1, o.get("parallels").getAsInt()), ores, next, o.get("nearest").getAsBoolean(),
                        o.get("within").getAsInt());
            } catch (RuntimeException e) {
                return EMPTY;
            }
        }
    }

    // ---- What to show (client) ----

    private State state() {
        RecipeLogic logic = machine.getRecipeLogic();
        State s = new State();
        s.formed = machine.isFormed();
        s.machineMk = machine.mk();
        // Without the script's reading, assume a deposit rather than claim there is none.
        s.hasDeposit = !info.known() || !info.deposit().isEmpty();
        s.seam = info.seam();
        s.depositMk = info.depositMk();
        s.powerOk = info.powerOk();
        s.needsTier = info.needsTier();
        s.working = logic.isWorking();
        s.waiting = logic.isWaiting();
        s.paused = logic.isSuspend();
        s.circuit = snapshot.circuit();
        s.modeKnown = info.known() ? info.modeKnown() : snapshot.circuit() >= 1 && snapshot.circuit() <= 4;
        s.fluidNeedMb = info.fluidMb();
        s.modeCoolantMb = info.coolantMb();
        s.modeHead = info.head();
        s.drillingFluidMb = snapshot.drillingFluidMb();
        s.cryotheumMb = snapshot.cryotheumMb();
        s.drillHeads = snapshot.drillHeads();
        s.yieldPercent = info.yield();
        return s;
    }

    /** The items the running recipe makes (parallels applied), or the reading's ores at its parallels when idle. */
    private List<ItemStack> outputs(boolean working) {
        List<ItemStack> out = new ArrayList<>();
        GTRecipe last = machine.getRecipeLogic().getLastRecipe();
        if (working && last != null) {
            List<Content> items = last.outputs.get(ItemRecipeCapability.CAP);
            if (items != null) for (Content c : items) {
                if (c.content instanceof Ingredient ing && ing.getItems().length > 0) {
                    ItemStack stack = ing.getItems()[0].copy();
                    if (ing instanceof SizedIngredient sized) stack.setCount(sized.getAmount());
                    out.add(stack);
                }
            }
            if (!out.isEmpty()) return out;
        }
        for (Ore ore : info.ores()) out.add(new ItemStack(ore.item(), Math.max(1, ore.count() * info.parallels())));
        return out;
    }

    private int tierColor() {
        int t = Math.max(0, Math.min(GTValues.VNF.length - 1, machine.tier()));
        String vnf = GTValues.VNF[t];
        ChatFormatting f = vnf.length() > 1 ? ChatFormatting.getByCode(vnf.charAt(1)) : null;
        Integer c = f == null ? null : f.getColor();
        return 0xFF000000 | (c == null ? 0x8C3CD0 : c);
    }

    // ---- Drawing (client) ----

    @OnlyIn(Dist.CLIENT)
    @Override
    public void drawInBackground(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        super.drawInBackground(g, mouseX, mouseY, partialTicks);
        Position p = getPosition();
        Size s = getSize();
        float t = getGui() == null ? 0 : getGui().getTickCount() + partialTicks;
        State st = state();
        RecipeLogic logic = machine.getRecipeLogic();
        float progress = st.working && logic.getDuration() > 0 ? (float) logic.getProgress() / logic.getDuration() : 0;
        DrawerHelper.drawSolidRect(g, p.x, p.y, s.width, s.height, PANEL);
        drawStrip(g, p.x, p.y, s.height, t, st, progress);
        drawPanel(g, p.x + STRIP + 4, p.y, s.width - STRIP - 6, st, progress);
    }

    @OnlyIn(Dist.CLIENT)
    private void drawStrip(GuiGraphics g, int x0, int y0, int h, float t, State st, float progress) {
        DrawerHelper.drawSolidRect(g, x0, y0, STRIP, h, SPACE);
        for (int i = 0; i < 16; i++) {
            DrawerHelper.drawSolidRect(g, x0 + (i * 29) % STRIP, y0 + 52 + (i * 47) % (h - 60), 1, 1, 0xFF2A2440);
        }
        int cx = x0 + STRIP / 2;
        // The Mk badge in the tier's color.
        int badge = tierColor();
        DrawerHelper.drawSolidRect(g, cx - 13, y0 + 3, 26, 9, badge);
        DrawerHelper.drawSolidRect(g, cx - 13, y0 + 3, 26, 1, mix(badge, 0xFFFFFF, 0.4f));
        text(g, "MK " + VoidMinerScreenModel.roman(machine.mk()), cx, y0 + 5, WHITE, 0.75f, true);
        // The cap (casing) and the glass shaft.
        DrawerHelper.drawSolidRect(g, cx - 15, y0 + 14, 30, 6, CASING);
        DrawerHelper.drawSolidRect(g, cx - 15, y0 + 14, 30, 1, 0xFF8A909C);
        int shaftTop = y0 + 20, shaftBottom = y0 + h - 34;
        DrawerHelper.drawSolidRect(g, cx - 6, shaftTop, 1, shaftBottom - shaftTop, GLASS);
        DrawerHelper.drawSolidRect(g, cx + 5, shaftTop, 1, shaftBottom - shaftTop, GLASS);
        for (int y = shaftTop + 3; y < shaftBottom; y += 7) DrawerHelper.drawSolidRect(g, cx - 6, y, 12, 1, 0xFF1D2A33);
        // The drill: rod and bit at the run's depth.
        int bit = shaftTop + Math.round((shaftBottom - shaftTop - 10) * progress);
        DrawerHelper.drawSolidRect(g, cx - 1, shaftTop, 2, bit - shaftTop + 1, 0xFF9A9AA4);
        DrawerHelper.drawSolidRect(g, cx - 3, bit, 6, 4, 0xFFC9C9D6);
        DrawerHelper.drawSolidRect(g, cx - 2, bit + 4, 4, 2, 0xFFA0A0B0);
        DrawerHelper.drawSolidRect(g, cx - 1, bit + 6, 2, 2, 0xFFD8D0FF);
        int[] colors = info.ores().isEmpty() ? new int[] { 0x3A2A5A } : info.ores().stream().mapToInt(Ore::color).toArray();
        if (st.working) {
            for (int k = 0; k < 3; k++) {
                int dx = (int) ((t + k * 5) % 9) - 4, dy = (int) ((t * 2 + k * 3) % 5);
                DrawerHelper.drawSolidRect(g, cx + dx, bit + 8 + dy, 1, 1, 0xFF000000 | colors[k % colors.length]);
            }
        }
        // The rift: a swirl in the deposit's ore colors, still and dim when the miner is not running.
        int ry = y0 + h - 20;
        for (int k = 0; k < 40; k++) {
            double a = k * 0.7 + (st.working ? t / 12.0 : 0);
            double r = 1 + (k % 10) * 1.1;
            int col = 0xFF000000 | colors[k % colors.length];
            if (!st.working) col = mix(col, SPACE, 0.55f);
            DrawerHelper.drawSolidRect(g, cx + (int) Math.round(Math.cos(a) * r * 1.5),
                    ry + (int) Math.round(Math.sin(a) * r * 0.5), 1, 1, col);
        }
        DrawerHelper.drawSolidRect(g, cx - 2, ry - 1, 4, 2, 0xFF000000);
        text(g, Component.translatable("forkres.void_miner.gui.void").getString(), cx, y0 + h - 8, 0xFF6A6080, 0.6f, true);
    }

    @OnlyIn(Dist.CLIENT)
    private void drawPanel(GuiGraphics g, int x, int y0, int w, State st, float progress) {
        NumberFormat num = NumberFormat.getIntegerInstance(Locale.US);
        RecipeLogic logic = machine.getRecipeLogic();
        // Header: the deposit, the circuit, then the status dot and its words.
        boolean known = info.known() && !info.deposit().isEmpty();
        // Unformed, the server sends no reading: say so instead of waiting for one.
        String title = known ? Component.translatable("forkres.void_miner.deposit." + info.deposit()).getString()
                : Component.translatable(!st.formed ? "forkres.void_miner.gui.unformed"
                        : info.known() ? "forkres.void_miner.gui.no_deposit" : "forkres.void_miner.gui.reading")
                        .getString();
        fitText(g, title, x, y0 + 3, w - 16, known ? GOLD : (info.known() ? 0xFFE05050 : DIM), 1);
        if (snapshot.circuit() > 0) {
            String c = "#" + snapshot.circuit();
            text(g, c, x + w - 1 - width(c, 0.75f), y0 + 4, LABEL, 0.75f, false);
        }
        Status status = VoidMinerScreenModel.status(st);
        int lamp = 0xFF000000 | status.kind().color;
        disc(g, x + 2, y0 + 16, 2, lamp);
        fitText(g, Component.translatable(status.key(), status.arg()).getString(), x + 7, y0 + 14, w - 7, lamp, 0.75f);
        // Run bar.
        DrawerHelper.drawSolidRect(g, x, y0 + 22, w, 4, WELL);
        DrawerHelper.drawSolidRect(g, x, y0 + 22, Math.round(w * progress), 4, tierColor());
        float secs = logic.getDuration() > 0 ? logic.getDuration() / 20f : 5f;
        GTRecipe last = logic.getLastRecipe();
        // Idle, the parallels the next run would get (the ore slots below are counted at them too).
        int parallels = last != null && st.working ? last.parallels : info.parallels();
        text(g, Component.translatable("forkres.void_miner.gui.run", String.format(Locale.US, "%.1f", progress * secs),
                String.format(Locale.US, "%.1f", secs), parallels).getString(), x, y0 + 28, DIM, 0.75f, false);
        // Ore per run.
        text(g, Component.translatable("forkres.void_miner.gui.ore_per_run").getString(), x, y0 + 37, LABEL, 0.75f, false);
        List<ItemStack> outs = outputs(st.working);
        for (int i = 0; i < Math.min(MAX_ORES, outs.size()); i++) {
            int sx = x + i * (SLOT + 1), sy = y0 + 43;
            DrawerHelper.drawSolidRect(g, sx, sy, SLOT, SLOT, WELL);
            ItemStack stack = outs.get(i);
            g.renderItem(stack, sx + 2, sy + 2);
            g.renderItemDecorations(net.minecraft.client.Minecraft.getInstance().font, stack, sx + 2, sy + 2,
                    String.valueOf(stack.getCount()));
        }
        if (outs.isEmpty()) {
            fitText(g, Component.translatable(!st.formed ? "forkres.void_miner.gui.form_first"
                    : info.known() ? "forkres.void_miner.gui.nothing_here" : "forkres.void_miner.gui.reading")
                    .getString(), x, y0 + 50, w, DIM, 0.75f);
        }
        // Booster and yield tiles.
        text(g, Component.translatable("forkres.void_miner.gui.boosters").getString(), x, y0 + 66, LABEL, 0.75f, false);
        int tw = (w - 4) / 3;
        Tile cryo = VoidMinerScreenModel.booster(st.modeCoolantMb > 0, st.cryotheumMb >= Math.max(1, st.modeCoolantMb));
        Tile head = VoidMinerScreenModel.booster(st.modeHead, st.drillHeads > 0);
        Tile yield = VoidMinerScreenModel.yieldTile(known, info.yield());
        tile(g, x, y0 + 72, tw, "forkres.void_miner.gui.tile.cryotheum", "x" + info.cryoBoost(), cryo);
        tile(g, x + tw + 2, y0 + 72, tw, "forkres.void_miner.gui.tile.drill_head",
                "x" + info.headBoost() + " " + snapshot.drillHeads(), head);
        tile(g, x + 2 * (tw + 2), y0 + 72, tw, "forkres.void_miner.gui.tile.yield", (known ? info.yield() : 0) + "%", yield);
        // The next deposit: an arrow pointing its way and its name and distance.
        int ny = y0 + 96;
        DrawerHelper.drawSolidRect(g, x, ny, w, 15, 0xFF17181C);
        DrawerHelper.drawBorder(g, x, ny, w, 15, 0xFF4A4020, 1);
        String line = nextLine();
        if (info.next() != null) arrow(g, x + 7, ny + 7.5f, VoidMinerScreenModel.arrowDegrees(info.next().dir()), GOLD);
        fitText(g, line, x + (info.next() != null ? 14 : 4), ny + 5, w - 17, info.next() != null ? GOLD : DIM, 0.75f);
        // Energy line.
        String energy = snapshot.voltage() > 0
                ? Component.translatable("forkres.void_miner.gui.energy", num.format(snapshot.voltage() * snapshot.amperage()),
                        snapshot.amperage(), GTValues.VN[GTUtil.getTierByVoltage(snapshot.voltage())]).getString()
                : Component.translatable("forkres.void_miner.gui.energy_none").getString();
        text(g, energy, x, y0 + 120, DIM, 0.75f, false);
    }

    /** "Next: Copper Deposit, 44 blocks E", "Nearest: ..." on an empty chunk, or how far the reading looked. */
    private String nextLine() {
        if (!machine.isFormed()) return Component.translatable("forkres.void_miner.gui.form_first").getString();
        if (!info.known()) return Component.translatable("forkres.void_miner.gui.reading").getString();
        Next n = info.next();
        if (n == null) return Component.translatable("forkres.void_miner.gui.next_none", info.within()).getString();
        String name = Component.translatable("forkres.void_miner.deposit." + n.deposit()).getString();
        return Component.translatable(info.nearest() ? "forkres.void_miner.gui.nearest" : "forkres.void_miner.gui.next",
                name, n.blocks(), n.dir()).getString();
    }

    @OnlyIn(Dist.CLIENT)
    private void tile(GuiGraphics g, int x, int y, int w, String nameKey, String sub, Tile word) {
        int border = word == Tile.OFF ? 0xFF2C2D33 : 0xFF000000 | word.color;
        DrawerHelper.drawSolidRect(g, x, y, w, 20, 0xFF17181C);
        DrawerHelper.drawBorder(g, x + 1, y + 1, w - 2, 18, border, 1);
        fitText(g, Component.translatable(nameKey).getString(), x + 3, y + 3, w - 5, WHITE, 0.6f);
        text(g, sub, x + 3, y + 12, DIM, 0.6f, false);
        String wd = Component.translatable(word.key).getString();
        text(g, wd, x + w - 3 - width(wd, 0.6f), y + 12, 0xFF000000 | word.color, 0.6f, false);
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
        int x = STRIP + 4, w = getSize().width - STRIP - 6;
        // An ore slot: its name, count and share of the deposit.
        if (my >= 43 && my < 43 + SLOT && mx >= x) {
            int i = (mx - x) / (SLOT + 1);
            List<ItemStack> outs = outputs(machine.getRecipeLogic().isWorking());
            if (i < Math.min(MAX_ORES, outs.size())) {
                ItemStack stack = outs.get(i);
                tip.add(Component.literal(stack.getCount() + " x ").append(stack.getHoverName()));
                for (Ore ore : info.ores()) {
                    if (ore.item() == stack.getItem()) tip.add(Component.translatable("forkres.void_miner.gui.share", ore.share()));
                }
            }
        }
        // The tiles.
        int tw = (w - 4) / 3;
        if (my >= 72 && my < 92 && mx >= x) {
            int i = (mx - x) / (tw + 2);
            if (i == 0) tip.add(Component.translatable("forkres.void_miner.gui.tip.cryotheum", info.cryoBoost()));
            if (i == 1) tip.add(Component.translatable("forkres.void_miner.gui.tip.drill_head", info.headBoost()));
            if (i == 2) tip.add(Component.translatable("forkres.void_miner.gui.tip.yield"));
        }
        // The next deposit: its Mk.
        if (my >= 96 && my < 111 && mx >= x && info.next() != null) {
            Next n = info.next();
            tip.add(Component.translatable("forkres.void_miner.deposit." + n.deposit()));
            tip.add(Component.translatable("forkres.void_miner.gui.tip.next", n.blocks(), n.dir(),
                    VoidMinerScreenModel.roman(n.mk())));
        }
        return tip;
    }

    // ---- Small drawing helpers (client) ----

    @OnlyIn(Dist.CLIENT)
    private static void text(GuiGraphics g, String s, float x, float y, int color, float scale, boolean center) {
        DrawerHelper.drawStringSized(g, s, x, y, color, false, scale, center);
    }

    /** Text that shrinks (down to 0.6) to fit its width, so no line runs off the page. */
    @OnlyIn(Dist.CLIENT)
    private static void fitText(GuiGraphics g, String s, float x, float y, int maxWidth, int color, float scale) {
        float sc = scale;
        while (sc > 0.6f && width(s, sc) > maxWidth) sc -= 0.05f;
        text(g, s, x, y, color, sc, false);
    }

    @OnlyIn(Dist.CLIENT)
    private static float width(String s, float scale) {
        return net.minecraft.client.Minecraft.getInstance().font.width(s) * scale;
    }

    /** A small arrowhead at (cx, cy) pointing deg degrees clockwise from up. */
    @OnlyIn(Dist.CLIENT)
    private static void arrow(GuiGraphics g, int cx, float cy, int deg, int color) {
        if (deg < 0) return;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(deg));
        // Rows of a 7 wide, 7 tall arrowhead pointing up.
        for (int r = 0; r < 6; r++) {
            int half = r / 2;
            g.fill(-half, -3 + r, half + 1, -2 + r, color);
        }
        g.fill(-3, 2, 4, 3, color);
        g.pose().popPose();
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
