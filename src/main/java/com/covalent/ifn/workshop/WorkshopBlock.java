package com.covalent.ifn.workshop;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.covalent.ifn.Wrench;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class WorkshopBlock extends AEBaseEntityBlock<WorkshopController> {
    public enum Kind {
        NETWORK, CRAFTING, SIMULATION, PROCESSING, LIGHTNING, PETROCHEMICAL, PANDORA, EQUIPMENT;
        public boolean inference() { return this == SIMULATION || this == PROCESSING; }
        public boolean service() { return inference() || this == CRAFTING || this == EQUIPMENT; }
        public boolean processing() { return this == PROCESSING || this == PETROCHEMICAL || this == PANDORA; }
        public boolean simulated() { return this == SIMULATION || processing(); }
    }
    public final Kind kind;
    public WorkshopBlock(Kind kind) {
        super(Properties.of().strength(5, 18).sound(SoundType.METAL));
        this.kind = kind;
    }
    public void bind() {
        setBlockEntity(WorkshopController.class, IfnBlockEntities.WORKSHOP.get(), null,
                kind == Kind.LIGHTNING ? (world, pos, state, controller) -> controller.tickLightning()
                : kind.service() ? (world, pos, state, controller) -> controller.service().tick() : null);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (Wrench.is(stack)) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WorkshopController controller)
            MenuOpener.open(WorkshopMenu.TYPE, player, MenuLocators.forBlockEntity(controller));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
