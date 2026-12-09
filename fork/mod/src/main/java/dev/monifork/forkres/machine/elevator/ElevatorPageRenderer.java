package dev.monifork.forkres.machine.elevator;

import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the space elevator's controller page (concept and mockup: gui-space-elevator.md in the shared notes, approved
 * by the owner in feedback round 1). Layout inside the 182x117 page:
 * <ul>
 * <li>left, 40 wide: the tether view, space fading down to the Earth's limb, the gantry at its foot, the tether up to
 * the destination (Ad Astra's own planet texture, or a gas cloud in the recipe's colors for the orbit pump), and the
 * climber pod riding up for the first half of the trip and back down for the second;</li>
 * <li>right: the route and circuit, the status as a colored dot and a word (with GT's reason when it waits), the trip
 * bar and line, the cargo grid (6 x 2) and three tiles for the freight module, the pump module and the sample.</li>
 * </ul>
 * Every state has a word as well as a color: green running or OK, amber waiting, red missing or not formed, gray
 * idle or off.
 */
@OnlyIn(Dist.CLIENT)
public final class ElevatorPageRenderer {

    static final int GREEN = 0xFF58D678, AMBER = 0xFFFFB840, RED = 0xFFF05454, GRAY = 0xFF8A8C94;
    static final int TEXT = 0xFFE2E2E2, DIM = 0xFF9A9CA6, PANEL = 0xFF1C1E24, SLOT = 0xFF2A2C32, EDGE = 0xFF0E0F12;
    static final int TETHER = 0xFFF2F2EE, GOLD = 0xFFD9A520, REGOLITH = 0xFFBDB8AC, PILLAR = 0xFF8C8A84;
    static final int VIEW_W = 40, RIGHT_X = 44, SLOT_SIZE = 18, SLOT_STEP = 23, ROW_STEP = 18, GRID_Y = 49;
    static final int TILE_Y = 92, TILE_W = 44, TILE_H = 22, TILE_STEP = 47;

    private ElevatorPageRenderer() {}

    static void draw(GuiGraphics g, ElevatorPageWidget w, float partialTicks) {
        ElevatorPageState s = w.state();
        Font font = Minecraft.getInstance().font;
        int x = w.getPositionX(), y = w.getPositionY(), width = w.getSizeWidth(), height = w.getSizeHeight();
        g.fill(x, y, x + width, y + height, PANEL);
        ElevatorRoute route = s.route();
        int accent = s.colors.length > 0 ? 0xFF000000 | s.colors[0] : GOLD;

        tetherView(g, x, y, height, s, route, accent, partialTicks);

        int rx = x + RIGHT_X, right = x + width - 2;
        // Route and circuit.
        Component title = title(route);
        g.drawString(font, title, rx, y + 3, TEXT, false);
        if (s.circuit >= 0) {
            Component c = Component.translatable("forkres.space_elevator.gui.circuit", s.circuit);
            int cx = rx + font.width(title) + 6;
            if (cx + font.width(c) <= right) g.drawString(font, c, cx, y + 3, DIM, false);
        }
        // Status: a dot and a word, and GT's reason after it when waiting.
        int color = statusColor(s);
        g.fill(rx, y + 14, rx + 5, y + 19, color);
        String word = Component.translatable(statusKey(s)).getString();
        boolean waiting = s.status == RecipeLogic.Status.WAITING;
        if (s.reason != null && waiting) word += ": " + s.reason.getString();
        g.drawString(font, font.plainSubstrByWidth(word, right - rx - 8), rx + 8, y + 13, color, false);
        // Trip bar and line.
        float progress = s.duration > 0 ? Mth.clamp((s.progress + partialTicks * (working(s) ? 1 : 0)) / s.duration, 0, 1) : 0;
        g.fill(rx, y + 23, right, y + 27, SLOT);
        g.fill(rx, y + 23, rx + Math.round((right - rx) * progress), y + 27, accent);
        if (s.duration > 0) {
            String trip = Component.translatable("forkres.space_elevator.gui.trip", seconds(s.progress), seconds(s.duration),
                    s.parallels).getString();
            if (s.euPerTick > 0) {
                trip += "  " + Component.translatable("forkres.space_elevator.gui.energy",
                        ElevatorRoute.compact(s.euPerTick)).getString();
            }
            g.drawString(font, font.plainSubstrByWidth(trip, right - rx), rx, y + 30, DIM, false);
        } else if (s.reason != null && !waiting) {
            // Idle with no trip: why GT could not start one (for example "Insufficient Outputs: Item").
            g.drawString(font, font.plainSubstrByWidth(s.reason.getString(), right - rx), rx, y + 30, RED, false);
        }
        // Cargo.
        String cargoLabel = s.cargo.isEmpty() ? "forkres.space_elevator.gui.cargo_none" :
                working(s) ? "forkres.space_elevator.gui.cargo" : "forkres.space_elevator.gui.cargo_last";
        g.drawString(font, font.plainSubstrByWidth(Component.translatable(cargoLabel).getString(), right - rx), rx,
                y + 40, DIM, false);
        for (int i = 0; i < 12; i++) {
            int sx = rx + (i % 6) * SLOT_STEP, sy = y + GRID_Y + (i / 6) * ROW_STEP;
            g.fill(sx, sy, sx + SLOT_SIZE, sy + SLOT_SIZE, EDGE);
            g.fill(sx + 1, sy + 1, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, SLOT);
            if (i < s.cargo.size()) cargo(g, font, s.cargo.get(i), sx + 1, sy + 1);
        }
        // Module tiles.
        tile(g, font, rx, y + TILE_Y, item(ElevatorPageState.FREIGHT_MODULE), "forkres.space_elevator.gui.freight",
                s.freightModules, moduleWord(s, route, 0, s.freightModules));
        tile(g, font, rx + TILE_STEP, y + TILE_Y, item(ElevatorPageState.PUMP_MODULE), "forkres.space_elevator.gui.pump",
                s.pumpModules, moduleWord(s, route, 1, s.pumpModules));
        boolean needsSample = route != null && route.needsSample();
        ItemStack sample = needsSample ? item(ElevatorPageState.SAMPLE_PREFIX + route.key()) : ItemStack.EMPTY;
        String sampleWord = !needsSample ? "off" : s.sampleLoaded ? "ok" : "missing";
        tile(g, font, rx + 2 * TILE_STEP, y + TILE_Y, sample, "forkres.space_elevator.gui.sample", -1, sampleWord);
    }

    // --- Tether view ---------------------------------------------------------------------------------------------

    private static void tetherView(GuiGraphics g, int x, int y, int h, ElevatorPageState s, ElevatorRoute route,
                                   int accent, float partialTicks) {
        int x0 = x + 1, y0 = y + 1, x1 = x0 + VIEW_W, y1 = y + h - 1;
        g.enableScissor(x0, y0, x1, y1);
        g.fillGradient(x0, y0, x1, y1, 0xFF070914, 0xFF1C2C4C);
        // Stars, fixed per pixel so they don't flicker.
        for (int i = 0; i < 18; i++) {
            int sx = x0 + 1 + (i * 23 + 7) % (VIEW_W - 2), sy = y0 + 2 + (i * 37 + 11) % (h - 36);
            g.fill(sx, sy, sx + 1, sy + 1, (i % 3 == 0) ? 0xFFFFFFFF : 0xFF9AA8D0);
        }
        // The Earth's limb: a big circle below the view, ocean under land.
        int cx = x0 + VIEW_W / 2, ground = y1 - 9;
        limb(g, cx, ground + 62, 66, y1, 0xFF2E6CB0);
        limb(g, cx, ground + 64, 66, y1, 0xFF3A7E48);
        // The gantry at the tether's foot: pad, gold rim, pillars, halo.
        g.fill(cx - 10, ground - 3, cx + 11, ground, REGOLITH);
        g.fill(cx - 10, ground - 4, cx + 11, ground - 3, GOLD);
        g.fill(cx - 8, ground - 15, cx - 7, ground - 4, PILLAR);
        g.fill(cx + 7, ground - 15, cx + 8, ground - 4, PILLAR);
        g.fill(cx - 8, ground - 16, cx + 9, ground - 15, GOLD);
        // The tether, from the pad up to the destination.
        int top = y0 + 21;
        g.fill(cx, top, cx + 1, ground - 3, TETHER);
        for (int i = 1; i < 4; i++) {
            int ty = top + (ground - 3 - top) * i / 4;
            g.fill(cx + 2, ty, cx + 4, ty + 1, 0xFF7884A8);
        }
        destination(g, cx, y0 + 3, route, s, accent);
        // The climber pod.
        float progress = s.duration > 0 ? (s.progress + (working(s) ? partialTicks : 0)) / (float) s.duration : 0;
        float climb = working(s) ? ElevatorRoute.podClimb(progress) : 0;
        int podY = Math.round(Mth.lerp(climb, ground - 10, top + 2));
        g.fill(cx - 2, podY, cx + 3, podY + 6, 0xFFE6E6E6);
        g.fill(cx - 1, podY + 1, cx + 2, podY + 3, accent);
        g.disableScissor();
        g.fill(x1, y0, x1 + 1, y1, EDGE);
    }

    private static void limb(GuiGraphics g, int cx, int cy, int r, int bottom, int color) {
        for (int row = cy - r; row < bottom; row++) {
            int dy = cy - row;
            if (dy > r) continue;
            int dx = (int) Math.sqrt((double) r * r - (double) dy * dy);
            g.fill(cx - dx, row, cx + dx + 1, row + 1, color);
        }
    }

    private static void destination(GuiGraphics g, int cx, int top, ElevatorRoute route, ElevatorPageState s,
                                    int accent) {
        g.fill(cx - 9, top - 1, cx + 10, top + 18, accent);
        g.fill(cx - 8, top, cx + 9, top + 17, 0xFF05060C);
        if (route != null && route.planetTexture() != null) {
            int size = route.planetTextureSize();
            g.blit(new ResourceLocation(route.planetTexture()), cx - 8, top, 16, 16, 0, 0, size, size, size, size);
            return;
        }
        // The orbit pump, or no route yet: a gas cloud in the recipe's colors.
        int[] colors = s.colors.length > 0 ? s.colors : new int[] { 0x6A7088 };
        for (int ring = 0; ring < 4; ring++) {
            int c = 0xFF000000 | colors[ring % colors.length];
            int r = 7 - ring * 2;
            g.fill(cx - r, top + 8 - r / 2, cx + r + 1, top + 9 + r / 2, c);
            g.fill(cx - r / 2, top + 8 - r, cx + r / 2 + 1, top + 9 + r, c);
        }
    }

    // --- Pieces --------------------------------------------------------------------------------------------------

    private static void cargo(GuiGraphics g, Font font, ElevatorPageState.Cargo c, int x, int y) {
        String count = ElevatorRoute.compact(c.amount());
        if (!c.item().isEmpty()) {
            g.renderItem(c.item(), x, y);
            g.renderItemDecorations(font, c.item(), x, y, count);
            return;
        }
        fluid(g, c.fluid(), x, y);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.drawString(font, count, x + 17 - font.width(count), y + 9, 0xFFFFFFFF, true);
        g.pose().popPose();
    }

    private static void fluid(GuiGraphics g, FluidStack fluid, int x, int y) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.getFluid());
        ResourceLocation still = ext.getStillTexture(fluid);
        if (still == null) return;
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(still);
        int tint = ext.getTintColor(fluid);
        RenderSystem.setShaderColor(((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, 1f);
        g.blit(x, y, 0, 16, 16, sprite);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void tile(GuiGraphics g, Font font, int x, int y, ItemStack icon, String label, int count,
                             String word) {
        int color = switch (word) {
            case "on", "ok" -> GREEN;
            case "missing" -> RED;
            default -> GRAY;
        };
        g.fill(x, y, x + TILE_W, y + TILE_H, color);
        g.fill(x + 1, y + 1, x + TILE_W - 1, y + TILE_H - 1, PANEL);
        if (!icon.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(x + 2, y + 5, 0);
            g.pose().scale(0.625f, 0.625f, 1f);
            g.renderItem(icon, 0, 0);
            g.pose().popPose();
        }
        // A 10 px icon, then 30 px of text at 0.75 scale (40 font units: "FREIGHT" just fits).
        g.pose().pushPose();
        g.pose().translate(x + 13, y + 3, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, font.plainSubstrByWidth(Component.translatable(label).getString(), 40), 0, 0, TEXT, false);
        // "x9 OFF", but "16 OFF" from ten modules up, so two digits still fit the tile.
        String bottom = (count >= 10 ? count + " " : count >= 0 ? "x" + count + " " : "") +
                Component.translatable("forkres.space_elevator.gui." + word).getString();
        g.drawString(font, font.plainSubstrByWidth(bottom, 40), 0, 11, color, false);
        g.pose().popPose();
    }

    static void tooltip(GuiGraphics g, ElevatorPageWidget w, int mouseX, int mouseY) {
        ElevatorPageState s = w.state();
        Font font = Minecraft.getInstance().font;
        int rx = w.getPositionX() + RIGHT_X, y = w.getPositionY();
        for (int i = 0; i < s.cargo.size(); i++) {
            int sx = rx + (i % 6) * SLOT_STEP, sy = y + GRID_Y + (i / 6) * ROW_STEP;
            if (mouseX < sx || mouseX >= sx + SLOT_SIZE || mouseY < sy || mouseY >= sy + SLOT_SIZE) continue;
            ElevatorPageState.Cargo c = s.cargo.get(i);
            List<Component> lines = new ArrayList<>();
            lines.add(c.item().isEmpty() ? c.fluid().getDisplayName() : c.item().getHoverName());
            lines.add(Component.literal(String.format("%,d", c.amount()) + (c.item().isEmpty() ? " mB" : ""))
                    .withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        if (mouseX < w.getPositionX() + VIEW_W && s.duration > 0) {
            int pct = Math.round(100f * s.progress / s.duration);
            g.renderComponentTooltip(font, List.of(title(s.route()), Component.literal(pct + "%")
                    .withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        }
    }

    // --- Words ---------------------------------------------------------------------------------------------------

    static Component title(ElevatorRoute route) {
        if (route == null) return Component.translatable("forkres.space_elevator.gui.title.none");
        String where = route.kind() == ElevatorRoute.Kind.PUMP ? "forkres.space_elevator.gas." + route.key() :
                "forkres.space_elevator.planet." + route.key();
        return Component.translatable("forkres.space_elevator.gui.title." + route.kind().name().toLowerCase(),
                capitalized(Component.translatable(where).getString()));
    }

    private static String capitalized(String s) {
        if (s.startsWith("the ")) s = s.substring(4);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static boolean working(ElevatorPageState s) {
        return s.formed && s.status == RecipeLogic.Status.WORKING;
    }

    static int statusColor(ElevatorPageState s) {
        if (!s.formed) return RED;
        return switch (s.status) {
            case WORKING -> GREEN;
            case WAITING -> AMBER;
            default -> GRAY;
        };
    }

    static String statusKey(ElevatorPageState s) {
        if (!s.formed) return "forkres.space_elevator.gui.status.unformed";
        return "forkres.space_elevator.gui.status." + s.status.name().toLowerCase();
    }

    /** ON when the running route uses this module, OFF otherwise (the count still shows). */
    private static String moduleWord(ElevatorPageState s, ElevatorRoute route, int module, int count) {
        return count > 0 && route != null && route.kind().module == module && working(s) ? "on" : "off";
    }

    private static String seconds(int ticks) {
        return String.format("%.1f", ticks / 20f);
    }

    private static ItemStack item(String id) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
}
