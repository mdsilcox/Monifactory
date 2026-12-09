/**
 * DEV-ONLY CAPTURE HELPER for a throwaway test client (see README.md in this folder). It lives here, outside
 * kubejs/, so it never loads in a normal instance: copy it to
 * kubejs/startup_scripts/fork_resources/zz_dev_capture.js in your own worktree for a test session, and delete it
 * again before you commit. Even when copied, it does nothing unless the client is a dev client
 * (kubejs/config/forkres_dev.json present, which sets global.forkResDev).
 *
 * Reads kubejs/config/forkres_capture.json every 10 ticks; on a new seq it can connect to the
 * local test server, close the open screen, hide the GUI, resize the window, use (right click) a
 * block, click the open screen, read an item's hover card, take a screenshot a few ticks later and sample the FPS
 * counter, and writes the result to
 * kubejs/config/forkres_capture_out.json. Rhino rejects const or let inside a block, so every
 * name is declared at the top of its function.
 */
let CapMinecraft, CapScreenshot, CapConnectScreen, CapTitleScreen, CapServerAddress, CapServerData;
let CapHit, CapVec3, CapBlockPos, CapDirection, CapHand, CapEmiApi, CapEmiStack, CapLocation, CapTooltipFlag;
const capState = { tick: 0, seq: -1, samples: [], left: 0, out: {}, shot: null, shotAt: 0 };
const capWrite = () => JsonIO.write("kubejs/config/forkres_capture_out.json", capState.out);
if (global.forkResDev && Platform.isClientEnvironment()) {
    CapMinecraft = Java.loadClass("net.minecraft.client.Minecraft");
    CapScreenshot = Java.loadClass("net.minecraft.client.Screenshot");
    CapConnectScreen = Java.loadClass("net.minecraft.client.gui.screens.ConnectScreen");
    CapTitleScreen = Java.loadClass("net.minecraft.client.gui.screens.TitleScreen");
    CapServerAddress = Java.loadClass("net.minecraft.client.multiplayer.resolver.ServerAddress");
    CapServerData = Java.loadClass("net.minecraft.client.multiplayer.ServerData");
    CapHit = Java.loadClass("net.minecraft.world.phys.BlockHitResult");
    CapVec3 = Java.loadClass("net.minecraft.world.phys.Vec3");
    CapBlockPos = Java.loadClass("net.minecraft.core.BlockPos");
    CapDirection = Java.loadClass("net.minecraft.core.Direction");
    CapHand = Java.loadClass("net.minecraft.world.InteractionHand");
    CapEmiApi = Java.loadClass("dev.emi.emi.api.EmiApi");
    CapEmiStack = Java.loadClass("dev.emi.emi.api.stack.EmiStack");
    CapLocation = Java.loadClass("net.minecraft.resources.ResourceLocation");
    CapTooltipFlag = Java.loadClass("net.minecraft.world.item.TooltipFlag");
    ForgeEvents.onEvent("net.minecraftforge.event.TickEvent$ClientTickEvent", event => {
        let mc, cmd, u, pos, rec, found, lines;
        if (`${event.phase}` != "END") return;
        capState.tick++;
        mc = CapMinecraft.getInstance();
        if (capState.left > 0 && capState.tick % 20 == 0) {
            capState.samples.push(Number(mc.getFps()));
            capState.left--;
            if (capState.left == 0) {
                capState.out.fps = capState.samples;
                capWrite();
            }
        }
        if (capState.shot != null && capState.tick >= capState.shotAt) {
            CapScreenshot.grab(mc.gameDirectory, `${capState.shot}.png`, mc.getMainRenderTarget(), msg => {
                capState.out.shot = `${msg.getString()}`;
                capWrite();
            });
            capState.shot = null;
        }
        if (capState.tick % 10 != 0) return;
        try {
            cmd = JsonIO.read("kubejs/config/forkres_capture.json");
        } catch (e) {
            return;
        }
        if (cmd == null || cmd.seq == null || Number(cmd.seq) == capState.seq) return;
        // A connect request waits for the title screen.
        if (cmd.connect && mc.level == null && !(mc.screen instanceof CapTitleScreen)) return;
        capState.seq = Number(cmd.seq);
        capState.out = {
            seq: capState.seq,
            screen: mc.screen == null ? "none" : `${mc.screen.getClass().getName()}`,
            inWorld: mc.level != null,
        };
        mc.options.pauseOnLostFocus = false;
        if (cmd.connect && mc.level == null && mc.screen instanceof CapTitleScreen) {
            CapConnectScreen.startConnecting(mc.screen, mc, CapServerAddress.parseString("127.0.0.1:25565"),
                new CapServerData("forkres", "127.0.0.1:25565", false), false);
            capState.out.connecting = true;
        }
        if (cmd.closeScreen && mc.level != null && mc.screen != null) mc.setScreen(null);
        if (cmd.hideGui != null) mc.options.hideGui = cmd.hideGui == true;
        if (cmd.windowSize) {
            try {
                mc.getWindow().setWindowed(Number(cmd.windowSize[0]), Number(cmd.windowSize[1]));
                capState.out.window = `${mc.getWindow().getWidth()}x${mc.getWindow().getHeight()}`;
            } catch (e) {
                capState.out.window = `failed: ${e}`;
            }
        }
        if (cmd.use && mc.level != null && mc.player != null) {
            u = cmd.use;
            pos = new CapBlockPos(Number(u[0]), Number(u[1]), Number(u[2]));
            capState.out.use = `${mc.gameMode.useItemOn(mc.player, CapHand.MAIN_HAND,
                new CapHit(new CapVec3(Number(u[0]) + 0.5, Number(u[1]) + 0.5, Number(u[2])), CapDirection.NORTH, pos, false))}`;
        }
        // Click the open screen at GUI coordinates (screenshot pixels divided by the GUI scale), for example a tab.
        if (cmd.click && mc.screen != null) {
            mc.screen.mouseClicked(Number(cmd.click[0]), Number(cmd.click[1]), 0);
            mc.screen.mouseReleased(Number(cmd.click[0]), Number(cmd.click[1]), 0);
            capState.out.click = `${cmd.click[0]},${cmd.click[1]} on ${mc.screen.getClass().getSimpleName()}`;
        }
        // An item's hover card as text, the same lines a player sees (tooltip events included).
        if (cmd.tooltip && mc.player != null) {
            lines = [];
            Item.of(`${cmd.tooltip}`).getTooltipLines(mc.player, CapTooltipFlag.NORMAL).forEach(l => lines.push(`${l.getString()}`));
            capState.out.tooltip = lines;
        }
        // EMI: list recipe ids containing a string, open one recipe by id, or open an item's recipes or uses.
        if (cmd.emiFind) {
            found = [];
            CapEmiApi.getRecipeManager().getRecipes().forEach(r => {
                if (found.length < 16 && r.getId() != null && `${r.getId()}`.indexOf(`${cmd.emiFind}`) >= 0)
                    found.push(`${r.getId()} [${r.getCategory().getId()}]`);
            });
            capState.out.emiFound = found;
        }
        if (cmd.emiRecipe) {
            rec = CapEmiApi.getRecipeManager().getRecipe(new CapLocation(`${cmd.emiRecipe}`));
            if (rec != null) CapEmiApi.displayRecipe(rec);
            capState.out.emi = rec == null ? `no recipe ${cmd.emiRecipe}` : `${rec.getId()}`;
        }
        if (cmd.emiItem) {
            // EmiStack.of has several one-argument overloads and Rhino cannot pick one for an ItemStack: name the signature.
            if (cmd.emiMode == "uses") CapEmiApi.displayUses(CapEmiStack["of(net.minecraft.world.item.ItemStack)"](Item.of(`${cmd.emiItem}`)));
            else CapEmiApi.displayRecipes(CapEmiStack["of(net.minecraft.world.item.ItemStack)"](Item.of(`${cmd.emiItem}`)));
            capState.out.emi = `${cmd.emiMode == "uses" ? "uses" : "recipes"} of ${cmd.emiItem}`;
        }
        if (cmd.shot) {
            capState.shot = `${cmd.shot}`;
            capState.shotAt = capState.tick + Number(cmd.shotDelay == null ? 6 : cmd.shotDelay);
        }
        if (cmd.fps) {
            capState.samples = [];
            capState.left = Number(cmd.fps);
        }
        capWrite();
    });
}
