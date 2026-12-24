package com.covalent.ifn.display;

import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class Projector extends BlockEntity {
    private String item = "";
    private boolean processing;

    public Projector(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.PROJECTOR.get(), pos, state);
    }

    public String item() { return item; }
    public boolean processing() { return processing; }

    public String refresh() {
        var controller = DisplayLink.controller(this);
        String status = "unbound";
        var frame = DisplayFrame.EMPTY;
        if (controller != null) {
            var room = controller.panel().shape().layout().at(controller.getBlockPos());
            status = "frame";
            if (room.contains(worldPosition.offset(-1,0,-1)) && room.contains(worldPosition.offset(1,5,1)) && assembled()) {
                frame = DisplayFrame.of(controller);
                status = frame.item().isEmpty() ? "idle" : "active";
            }
        }
        boolean next = frame.type().equals("PROCESSING");
        if (!item.equals(frame.item()) || processing != next) {
            item = frame.item();
            processing = next;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return status;
    }

    private boolean assembled() {
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            var pos = worldPosition.offset(x,0,z);
            if (!level.isLoaded(pos)) return false;
            if ((x!=0 || z!=0) && !level.getBlockState(pos).is(IfnBlocks.PROJECTOR_FRAME.get())) return false;
            for (int y=1;y<=5;y++) if (!level.isEmptyBlock(pos.above(y))) return false;
        }
        return true;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.putString("target", item);
        tag.putBoolean("processing", processing);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        item = tag.getString("target");
        processing = tag.getBoolean("processing");
    }
}
