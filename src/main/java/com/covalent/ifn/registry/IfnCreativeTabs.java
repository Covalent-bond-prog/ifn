package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.item.ComputerNetworksItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class IfnCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, IfnMod.MODID);

    public static final Supplier<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.ifn"))
            .icon(() -> new ItemStack(IfnBlocks.FACTORY_CASING.get()))
            .displayItems((params, output) -> {
                for (Supplier<net.minecraft.world.item.Item> item : IfnItems.ALL) {
                    if (item.get() instanceof ComputerNetworksItem book) {
                        output.accept(book.edition(params.holders(), false));
                        output.accept(book.edition(params.holders(), true));
                    } else {
                        output.accept(item.get());
                    }
                }
            })
            .build());

    private IfnCreativeTabs() {
    }
}
