package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.menu.DhcpMenu;
import com.covalent.ifn.menu.RouterMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class IfnMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, IfnMod.MODID);

    public static final Supplier<MenuType<com.covalent.ifn.menu.DnsMenu>> DNS = MENUS.register("dns", () -> com.covalent.ifn.menu.DnsMenu.TYPE);
    public static final Supplier<MenuType<DhcpMenu>> DHCP = MENUS.register("dhcp", () -> DhcpMenu.TYPE);
    public static final Supplier<MenuType<RouterMenu>> ROUTER = MENUS.register("router", () -> RouterMenu.TYPE);
    public static final Supplier<MenuType<com.covalent.ifn.menu.MemorySlotMenu>> MEMORY_SLOT =
            MENUS.register("memory_slot", () -> com.covalent.ifn.menu.MemorySlotMenu.TYPE);

    public static final Supplier<MenuType<com.covalent.ifn.menu.PoolControllerMenu>> POOL_CONTROLLER =
            MENUS.register("pool_controller", () -> com.covalent.ifn.menu.PoolControllerMenu.TYPE);

    public static final Supplier<MenuType<com.covalent.ifn.menu.PoolConnectorMenu>> POOL_CONNECTOR =
            MENUS.register("pool_connector", () -> com.covalent.ifn.menu.PoolConnectorMenu.TYPE);

    public static final Supplier<MenuType<com.covalent.ifn.menu.PoolConnectorMenu>> POOL_CONNECTOR_OVERLOAD =
            MENUS.register("pool_connector_overload", () -> com.covalent.ifn.menu.PoolConnectorMenu.TYPE_OVERLOAD);

    public static final Supplier<MenuType<com.covalent.ifn.menu.FactoryLoomShellMenu>> LOOM_SHELL =
            MENUS.register("loom_shell", () -> com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE);
    public static final Supplier<MenuType<com.covalent.ifn.menu.FactoryStorageMenu>> FACTORY_STORAGE =
            MENUS.register("factory_storage", () -> com.covalent.ifn.menu.FactoryStorageMenu.TYPE);
    public static final Supplier<MenuType<com.covalent.ifn.menu.FactoryCraftingMenu>> FACTORY_CRAFTING =
            MENUS.register("factory_crafting", () -> com.covalent.ifn.menu.FactoryCraftingMenu.TYPE);
    public static final Supplier<MenuType<com.covalent.ifn.menu.FactoryPatternMenu>> FACTORY_PATTERN =
            MENUS.register("factory_pattern", () -> com.covalent.ifn.menu.FactoryPatternMenu.TYPE);
    public static final Supplier<MenuType<com.covalent.ifn.menu.FactoryPatternAccessMenu>> FACTORY_PATTERN_ACCESS =
            MENUS.register("factory_pattern_access", () -> com.covalent.ifn.menu.FactoryPatternAccessMenu.TYPE);

    public static final Supplier<MenuType<com.covalent.ifn.workshop.WorkshopMenu>> WORKSHOP =
            MENUS.register("workshop", () -> com.covalent.ifn.workshop.WorkshopMenu.TYPE);
    public static final Supplier<MenuType<com.covalent.ifn.sequence.SequenceMenu>> SEQUENCE=MENUS.register("sequence",()->com.covalent.ifn.sequence.SequenceMenu.TYPE);
    private IfnMenus() {
    }
}
