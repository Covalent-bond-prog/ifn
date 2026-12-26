package com.covalent.ifn.display;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IManagedGridNode;
import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.RelativeSide;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnBlocks;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;

public final class DisplayHub extends AENetworkedBlockEntity implements IFactoryDevice {
    private final ArrayList<IManagedGridNode> consumers = new ArrayList<>();
    private DisplayLayout layout = DisplayLayout.EMPTY;
    private boolean dirty = true;
    private int input = 1;
    private int granted;
    private boolean online;
    private DisplayFrame terminal = DisplayFrame.EMPTY;
    private DisplayFrame frame = DisplayFrame.EMPTY;

    public DisplayHub(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.DISPLAY_HUB.get(), pos, state);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL, GridFlags.DENSE_CAPACITY)
                .setVisualRepresentation(state.getBlock()).setIdlePowerUsage(1);
    }

    @Override public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return Set.of(orientation.getSide(RelativeSide.BACK));
    }
    @Override public String factoryDeviceName() { return getBlockState().getBlock().getName().getString(); }
    @Override public int factoryChannels() { return 1 + 2 * panels(); }

    public int panels() { return layout.panels(); }
    public int width() { return layout.width(); }
    public int height() { return layout.height(); }
    public BlockPos topLeft() { return layout.topLeft(); }
    public Direction facing() { return getFront(); }
    public boolean rectangular() { return layout.rectangular(); }
    public int granted() { return granted; }
    public boolean online() { return online; }
    public int input() { return input; }
    public DisplayFrame frame() { return frame; }

    public boolean select(int port) {
        if ((port != 1 && port != 2) || level == null || level.isClientSide) return false;
        if (input != port) {
            input = port;
            setChanged();
            frame = currentFrame();
            markForClientUpdate();
        }
        return true;
    }

    public void show(DisplayFrame image) {
        if (!online || level == null || level.isClientSide) return;
        terminal = image;
        if (input != 2) select(2);
        else if (!terminal.equals(frame)) {
            frame = terminal;
            markForClientUpdate();
        }
    }

    private DisplayFrame currentFrame() {
        if (!online) return DisplayFrame.EMPTY;
        return input == 1 ? DisplayFrame.of(DisplayLink.controller(this)) : terminal;
    }

    void invalidateLayout() { dirty = true; }
    @Override protected void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation);
        invalidateLayout();
    }

    private void resizeConsumers(int count) {
        while (consumers.size() > count) consumers.removeLast().destroy();
        int limit = Math.min(count, consumers.size() + 64);
        while (consumers.size() < limit) {
            var node = GridHelper.createManagedNode(this, (hub, changed) -> {})
                    .setInWorldNode(false).setFlags(GridFlags.REQUIRE_CHANNEL)
                    .setVisualRepresentation(IfnBlocks.DISPLAY_PANEL.get()).setIdlePowerUsage(.1);
            node.setOwningPlayerId(getGridNode().getOwningPlayerId());
            node.create(level, worldPosition);
            GridHelper.createConnection(getGridNode(), node.getNode());
            consumers.add(node);
        }
    }

    void tick() {
        if (level == null || level.isClientSide || getGridNode() == null) return;
        long time = level.getGameTime() + worldPosition.hashCode();
        boolean changed = false;
        if (dirty || time % 80 == 0) {
            dirty = false;
            var next = DisplayLayout.scan(this);
            changed = !layout.equals(next);
            int previousCount = panels();
            layout = next;
            if (previousCount != panels()) {
                var port = worldPosition.relative(facing().getOpposite());
                var factory = FactoryBus.networkOwner(level, port);
                if (factory != null) factory.invalidateBus();
            }
        }
        if (consumers.size() != 2 * panels()) resizeConsumers(2 * panels());
        if (!changed && time % 5 != 0 && (!online || getMainNode().isActive())) return;

        int available = getGridNode().meetsChannelRequirements() ? 1 : 0;
        for (var node : consumers) if (node.getNode().meetsChannelRequirements()) available++;
        boolean active = rectangular() && available == factoryChannels() && getMainNode().isActive();
        changed |= granted != available || active != online;
        granted = available;
        online = active;
        if (!online && terminal != DisplayFrame.EMPTY && getGridNode().getInWorldConnections().isEmpty())
            terminal = DisplayFrame.EMPTY;
        var next = currentFrame();
        if (changed || !next.equals(frame)) {
            frame = next;
            markForClientUpdate();
        }
    }

    private void disconnect() {
        resizeConsumers(0);
        layout = DisplayLayout.EMPTY;
        terminal = frame = DisplayFrame.EMPTY;
        online = false;
        granted = 0;
        dirty = true;
    }
    @Override public void setRemoved() {
        disconnect();
        super.setRemoved();
    }
    @Override public void onChunkUnloaded() {
        disconnect();
        super.onChunkUnloaded();
    }

    @Override public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("hdmi", input);
    }
    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        input = tag.getInt("hdmi") == 2 ? 2 : 1;
    }

    @Override protected void writeToStream(RegistryFriendlyByteBuf buf) {
        super.writeToStream(buf);
        buf.writeBlockPos(topLeft()).writeVarInt(width()).writeVarInt(height()).writeVarInt(panels());
        buf.writeVarInt(input).writeVarInt(granted).writeBoolean(online);
        frame.write(buf);
    }
    @Override protected boolean readFromStream(RegistryFriendlyByteBuf buf) {
        super.readFromStream(buf);
        layout = new DisplayLayout(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        input = buf.readVarInt();
        granted = buf.readVarInt();
        online = buf.readBoolean();
        frame = DisplayFrame.read(buf);
        return true;
    }
}
