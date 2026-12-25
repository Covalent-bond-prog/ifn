package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.misc.InterfaceBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.covalent.ifn.block.NetworkRouterBlock;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.net.NetworkTopology;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.Arrays;
import java.util.List;

final class RoutedServicesChecks {
    enum Wiring { ROUTER_THEN_SWITCH, SWITCH_THEN_ROUTER, BRIDGE_THEN_SWITCH }

    static void run(GameTestHelper test, Wiring wiring) {
        var level = test.getLevel();
        var main = new BlockPos(4, 2, 4);
        var lan = main.east(3);
        test.setBlock(main, IfnBlocks.ROOT_CONTROLLER_UNIT.get());
        LoomGameFactory.battery(test.getLevel(),test.absolutePos(main.west()));
        var router = IfnBlocks.NETWORK_ROUTER_L3.get().defaultBlockState().setValue(NetworkRouterBlock.FACING, Direction.WEST);
        var switchState = IfnBlocks.NETWORK_SWITCH.get().defaultBlockState().setValue(NetworkRouterBlock.FACING, Direction.WEST);
        test.setBlock(main.east(), wiring == Wiring.SWITCH_THEN_ROUTER ? switchState : router);
        test.setBlock(main.east(2), wiring == Wiring.SWITCH_THEN_ROUTER ? router : switchState);
        test.setBlock(lan, AEBlocks.DRIVE.block());
        var drive = (DriveBlockEntity) level.getBlockEntity(test.absolutePos(lan));
        drive.getInternalInventory().setItemDirect(0, AEItems.ITEM_CELL_1K.stack());
        machines(test, lan);
        var first = (NetworkRouterBlockEntity) level.getBlockEntity(test.absolutePos(main.east()));
        var second = (NetworkRouterBlockEntity) level.getBlockEntity(test.absolutePos(main.east(2)));
        var log = AEItemKey.of(Items.OAK_LOG);
        var planks = new GenericStack(AEItemKey.of(Items.OAK_PLANKS), 4);
        var source = IActionSource.empty();

        test.startSequence()
                .thenIdle(15)
                .thenExecute(() -> {

                    if (wiring == Wiring.BRIDGE_THEN_SWITCH) {
                        first.toggleBridge();
                        test.assertTrue(!first.routing(), "Expected bridge mode");
                    }
                    lease(test, main, switch (wiring) {
                        case ROUTER_THEN_SWITCH -> List.of(main.east());
                        case SWITCH_THEN_ROUTER -> List.of(main.east(), main.east(2));
                        case BRIDGE_THEN_SWITCH -> List.of(main.east(), main.east(2), lan,
                                lan.below(), lan.south(), lan.south(2), lan.above());
                    });
                })
                .thenIdle(140)
                .thenExecute(() -> {
                    var wan = first.wan();
                    var local = second.lan();
                    test.assertTrue(first.uplinkReady() && second.uplinkReady() && local != wan
                            && local.getActiveMachines(DriveBlockEntity.class).contains(drive), "Downstream drive offline");
                    test.assertTrue(wan.getCraftingService().getCpus().isEmpty()
                            && !wan.getCraftingService().isCraftable(planks.what())
                            && wan.getActiveMachines(PatternProviderBlockEntity.class).isEmpty()
                            && wan.getActiveMachines(InterfaceBlockEntity.class).isEmpty(), "Remote services leaked into WAN");
                    var inventory = wan.getStorageService().getInventory();
                    test.assertTrue(inventory.insert(log, 3, Actionable.MODULATE, source) == 3
                            && inventory.getAvailableStacks().get(log) == 3
                            && local.getStorageService().getInventory().extract(log, 3, Actionable.SIMULATE, source) == 3
                            && inventory.extract(log, 1, Actionable.MODULATE, source) == 1, "WAN read/write through switch");
                    request(test, local, planks);
                })
                .thenWaitUntil(() -> delivered(test, second.lan(), planks))
                .thenExecute(() -> test.assertTrue(first.wan().getStorageService().getInventory()
                        .getAvailableStacks().get(planks.what()) == 0, "Downstream interface buffer exposed as storage"))

                .thenExecute(() -> machines(test, main))
                .thenIdle(15)
                .thenExecute(() -> lease(test, main, List.of(main.below(), main.south(), main.south(2), main.above())))
                .thenIdle(100)
                .thenExecute(() -> request(test, first.wan(), planks))
                .thenWaitUntil(() -> delivered(test, first.wan(), planks))
                .thenExecute(() -> {
                    test.assertTrue(second.lan().getStorageService().getInventory().extract(log, 1, Actionable.SIMULATE, source) == 0,
                            "Both jobs must consume one log each from the downstream drive");
                    System.out.println("IFN_ROUTED_SERVICES_OK " + wiring
                            + " wanStorage=true remoteCpu=false remotePattern=false lanPlanks=4 wanPlanks=4");
                })
                .thenSucceed();
    }

    private static void machines(GameTestHelper test, BlockPos anchor) {
        test.setBlock(anchor.below(), AEBlocks.CRAFTING_STORAGE_1K.block());
        test.setBlock(anchor.south(), AEBlocks.PATTERN_PROVIDER.block());
        test.setBlock(anchor.south(2), AEBlocks.MOLECULAR_ASSEMBLER.block());
        test.setBlock(anchor.above(), AEBlocks.INTERFACE.block());
        var level = test.getLevel();
        var provider = (PatternProviderBlockEntity) level.getBlockEntity(test.absolutePos(anchor.south()));
        var cells = new ItemStack[9];
        Arrays.fill(cells, ItemStack.EMPTY);
        cells[0] = Items.OAK_LOG.getDefaultInstance();
        var input = CraftingInput.of(1, 1, List.of(cells[0]));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        provider.getLogic().getPatternInv().setItemDirect(0, PatternDetailsHelper.encodeCraftingPattern(
                recipe, cells, recipe.value().assemble(input, level.registryAccess()), false, false));
    }

    private static void lease(GameTestHelper test, BlockPos main, List<BlockPos> positions) {
        var root = (RootControllerUnitBlockEntity) test.getLevel().getBlockEntity(test.absolutePos(main));
        for (var pos : positions) {
            var device = test.getLevel().getBlockEntity(test.absolutePos(pos));
            long mac = NetworkIdentity.mac(device);
            int ip = root.nextFreeAddress();
            test.assertTrue(root.lease(mac, ip), "Static WAN lease at " + pos);
            device.setData(IfnAttachments.DEVICE_ADDRESS, new DeviceAddress(ip, root.prefixLength(), root.gatewayOf(ip), mac));
        }
        NetworkTopology.repath(root.getMainNode().getGrid());
    }

    private static void request(GameTestHelper test, IGrid grid, GenericStack output) {
        test.assertTrue(grid.getCraftingService().getCpus().size() == 1, "Local CPU offline");
        test.assertTrue(grid.getActiveMachines(PatternProviderBlockEntity.class).size() == 1
                && grid.getCraftingService().isCraftable(output.what()), "Missing local pattern");
        test.assertTrue(grid.getActiveMachines(InterfaceBlockEntity.class).size() == 1, "Local interface offline");
        var logic = grid.getActiveMachines(InterfaceBlockEntity.class).iterator().next().getInterfaceLogic();
        logic.getUpgrades().setItemDirect(0, AEItems.CRAFTING_CARD.stack());
        logic.getConfig().setStack(0, output);
    }

    private static void delivered(GameTestHelper test, IGrid grid, GenericStack output) {
        var logic = grid.getActiveMachines(InterfaceBlockEntity.class).iterator().next().getInterfaceLogic();
        test.assertTrue(output.equals(logic.getStorage().getStack(0)), "ME interface waiting for " + output);
    }
}
