package com.covalent.ifn.workshop;

import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;

public final class StockParcel extends Item {
    public StockParcel() { super(new Properties().stacksTo(1)); }
    static ItemStack pack(ItemStack sample,long n) {
        var result=new ItemStack(IfnItems.PARCEL.get());
        result.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(java.util.List.of(sample.copyWithCount(1))));
        var data=new CompoundTag(); data.putLong("count",n);
        result.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        return result;
    }
    @Override public InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        var sample=stack.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).copyOne();
        long n=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getLong("count");
        if (n<=0 || sample.isEmpty()) return InteractionResultHolder.fail(stack);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        int amount=(int)Math.min(n,sample.getMaxStackSize());
        if (n==amount) return InteractionResultHolder.consume(sample.copyWithCount(amount));
        var delivery=sample.copyWithCount(amount);
        player.getInventory().add(delivery);
        return InteractionResultHolder.consume(pack(sample,n-amount+delivery.getCount()));
    }
}
