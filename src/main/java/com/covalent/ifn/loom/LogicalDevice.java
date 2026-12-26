package com.covalent.ifn.loom;

import com.covalent.ifn.workshop.WorkshopController;
import com.covalent.ifn.builder.WorkshopBuilder;
import com.covalent.ifn.sequence.SequenceMachine;
import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

record LogicalDevice(BlockEntity device) {
    static LogicalDevice at(LoomMachine host, BlockPos pos) throws IOException {
        var be = host.router().getLevel().getBlockEntity(pos);
        if (be instanceof WorkshopController c && c.kind()==com.covalent.ifn.workshop.WorkshopBlock.Kind.CRAFTING) {
            if (c.panel()!=host.panel() || !host.panel().bus().locallyAddressable(pos) || !host.panel().power().powered())
                throw new IOException("E_WORKSHOP_OFFLINE");
        } else if (be instanceof WorkshopBuilder builder) {
            if (!builder.online(host)) throw new IOException("E_BUILDER_OFFLINE");
        } else if (!(be instanceof SequenceMachine machine) || !machine.ready()) {
            throw new IOException("E_SEQUENCE_CONFIG");
        }
        return new LogicalDevice(be);
    }

    int faces() { if (device instanceof WorkshopController) return 128; return device instanceof SequenceMachine machine ? machine.faces() : 1; }
    int available(int face) throws IOException {
        if (face < 1 || face > faces()) throw new IOException("E_SEQUENCE_FACE");
        if (device instanceof WorkshopController c) return c.assemblyService().available(face);
        if (device instanceof SequenceMachine machine) return machine.available(face);
        throw new IOException("E_SEQUENCE_CONFIG");
    }
    int physical(Direction side) { return device instanceof SequenceMachine machine ? machine.physical(side) : 0; }

    ItemStack insertStep(int face, ItemStack stack, long remaining, boolean simulate) throws IOException {
        if (device instanceof WorkshopController c) return c.assemblyService().put(face,stack,remaining,simulate);
        if (device instanceof SequenceMachine machine) return machine.insertStep(face, stack, remaining, simulate);
        var builder = (WorkshopBuilder) device;
        if (face != 1) throw new IOException("E_SEQUENCE_FACE");
        if (builder.automatic()) throw new IOException("E_BUILDER_AUTO");
        if (!builder.acceptsMaterial(stack.getItem())) throw new IOException("E_BUILDER_MATERIAL");
        return builder.insertAlpha(stack, simulate);
    }

    ItemStack extract(int face, Item item, int count, boolean simulate) throws IOException {
        if (device instanceof WorkshopController c) return c.assemblyService().take(face,item,count,simulate);
        if (device instanceof SequenceMachine machine) return machine.extract(face, count, simulate);
        if (face != 1) throw new IOException("E_SEQUENCE_FACE");
        return ((WorkshopBuilder)device).extractAlpha(item, count, simulate);
    }
}
