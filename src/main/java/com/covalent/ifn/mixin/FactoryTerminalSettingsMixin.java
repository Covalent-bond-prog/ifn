package com.covalent.ifn.mixin;

import appeng.api.config.Settings;
import appeng.api.config.ShowPatternProviders;
import appeng.api.storage.ITerminalHost;
import appeng.api.util.IConfigManager;
import appeng.menu.me.common.MEStorageMenu;
import appeng.util.ConfigManager;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MEStorageMenu.class, remap=false)
abstract class FactoryTerminalSettingsMixin {
    @Shadow @Final private IConfigManager clientCM;

    @Inject(method="<init>(Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/world/entity/player/Inventory;Lappeng/api/storage/ITerminalHost;Z)V",
            at=@At("RETURN"))
    private void ifn$registerFactorySettings(MenuType<?> type,int id,Inventory inventory,ITerminalHost host,
                                             boolean bindInventory,CallbackInfo callback) {
        if(host instanceof FactoryRouterBlockEntity && clientCM instanceof ConfigManager mirror
                && !mirror.getSettings().contains(Settings.TERMINAL_SHOW_PATTERN_PROVIDERS))
            mirror.registerSetting(Settings.TERMINAL_SHOW_PATTERN_PROVIDERS,ShowPatternProviders.VISIBLE);
    }
}
