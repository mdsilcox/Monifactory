package dev.monifork.forkres.machine.elevator;

import com.lowdragmc.lowdraglib.gui.widget.Widget;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.Arrays;

/**
 * The space elevator's controller page: a tether view with the climber pod and the destination, the route and its
 * status in words, the cargo of a trip and the module tiles. On the server it captures {@link ElevatorPageState}
 * every tick the screen is open and sends it when it changes; on the client {@link ElevatorPageRenderer} draws it.
 */
public class ElevatorPageWidget extends Widget {

    private static final int UPDATE = 0;

    private final SpaceElevatorMachine machine;
    private byte[] sent = new byte[0];
    private ElevatorPageState state = new ElevatorPageState();

    public ElevatorPageWidget(SpaceElevatorMachine machine, int x, int y, int width, int height) {
        super(x, y, width, height);
        this.machine = machine;
    }

    public ElevatorPageState state() {
        return state;
    }

    @Override
    public void writeInitialData(FriendlyByteBuf buffer) {
        super.writeInitialData(buffer);
        sent = ElevatorPageState.capture(machine).toBytes();
        buffer.writeByteArray(sent);
    }

    @Override
    public void readInitialData(FriendlyByteBuf buffer) {
        super.readInitialData(buffer);
        state = ElevatorPageState.fromBytes(buffer.readByteArray());
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        byte[] now = ElevatorPageState.capture(machine).toBytes();
        if (!Arrays.equals(now, sent)) {
            sent = now;
            writeUpdateInfo(UPDATE, buf -> buf.writeByteArray(now));
        }
    }

    @Override
    public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
        if (id == UPDATE) state = ElevatorPageState.fromBytes(buffer.readByteArray());
        else super.readUpdateInfo(id, buffer);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
        ElevatorPageRenderer.draw(graphics, this, partialTicks);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void drawInForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
        if (isMouseOverElement(mouseX, mouseY)) ElevatorPageRenderer.tooltip(graphics, this, mouseX, mouseY);
    }
}
