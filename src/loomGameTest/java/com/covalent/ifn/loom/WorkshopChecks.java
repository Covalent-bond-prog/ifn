package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.energy.IEnergyService;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import com.covalent.ifn.api.network.*;
import com.covalent.ifn.api.workshop.*;
import com.covalent.ifn.factory.FactoryBus;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.core.definitions.AEBlocks;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.workshop.*;
import java.io.IOException;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import static com.covalent.ifn.registry.IfnBlocks.*;

final class WorkshopChecks {
    private static final ResourceLocation DUST = ResourceLocation.parse("ifn_test:dust_free");
    private static final ResourceLocation PARENT = ResourceLocation.parse("ifn_test:equipment_room");
    private static final WorkshopMaterials.Fixture UV = new WorkshopMaterials.Fixture(ResourceLocation.parse("ifn_test:uv"));
    static void register(RegisterWorkshopsEvent event) {
        var wall = new WorkshopMaterials.Wall(ResourceLocation.parse("ifn_test:filtered"));
        var floor = new WorkshopMaterials.Floor(ResourceLocation.parse("ifn_test:sealed"));
        event.wall(Blocks.WHITE_CONCRETE,wall);
        event.floor(Blocks.POLISHED_ANDESITE,floor);
        event.fixture(Blocks.SEA_LANTERN,UV);
        event.register(WorkshopType.builder(DUST,Blocks.DROPPER,wall).floors(floor).minimum(3,3,2)
                .ceiling(wall).requires(WorkshopRegistry.NETWORK).inside(PARENT)
                .devices(be -> be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity)
                .validate((level,room) -> room.devices().size()==1).build());
        event.register(WorkshopType.builder(PARENT,Blocks.CHISELED_BOOKSHELF,WorkshopMaterials.PRESSURE)
                .floors(floor).allowChildren().build());
    }
    static void register(RegisterNetworksEvent event) {
        event.provider(Blocks.DISPENSER,(level,pos,state) -> new NetworkProvider.Supply(77,23,Set.of(Direction.EAST)));
        event.transmitter(Blocks.STRIPPED_BIRCH_LOG,(state,face) -> state.getValue(RotatedPillarBlock.AXIS)==face.getAxis());
        event.transmitter(Blocks.HOPPER,(state,face) -> face.getAxis()==Direction.Axis.X);
        event.provider(Blocks.LIME_CONCRETE,(level,pos,state) -> level.hasNeighborSignal(pos)
                ? NetworkProvider.Supply.OFFLINE : NetworkProvider.Supply.allSides(Long.MAX_VALUE,Integer.MAX_VALUE));
        event.transmitter(Blocks.LIME_CONCRETE,(state,face) -> true);
    }
    private static void ceiling(GameTestHelper test, BlockPos panel, BlockPos control, Runnable refresh) {
        var level = test.getLevel();
        var roof = control.above(2);
        var inserts = List.of(WORKSHOP_LIGHT.get(), WORKSHOP_STRIP_LIGHT.get(), WORKSHOP_GRID_LIGHT.get(),
                WORKSHOP_RING_LIGHT.get(), WORKSHOP_RAY_LIGHT.get(), RADIATOR.get(), Blocks.SEA_LANTERN);
        for (int i=0; i<inserts.size(); i++) {
            var block = inserts.get(i);
            var expected = block == Blocks.SEA_LANTERN ? UV
                    : block == RADIATOR.get() ? WorkshopMaterials.FAN : WorkshopMaterials.LIGHT;
            test.assertTrue(expected.equals(WorkshopRegistry.fixture(block)) && WorkshopRegistry.wall(block)==null
                    && !WorkshopRegistry.factoryFloor(block), "Fixture identity " + block);
            level.setBlockAndUpdate(roof.offset(i%3,0,i/3),block.defaultBlockState());
        }
        refresh.run();
        test.assertTrue(WorkshopRegistry.at(level,panel,control).map(r -> r.height()==2).orElse(false),"Mixed ceiling");
        var ray = roof.offset(1,0,1);
        test.assertTrue(level.getBlockEntity(ray) instanceof WorkshopRayLight.Emitter
                && WorkshopRayLight.trace(level,ray)==2, "Ray must reach the floor");
        level.setBlockAndUpdate(ray.below(),Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        test.assertTrue(WorkshopRayLight.trace(level,ray)==0.5f, "Ray missed a slab");
        level.setBlockAndUpdate(ray.below(),Blocks.STONE.defaultBlockState());
        test.assertTrue(WorkshopRayLight.trace(level,ray)==0, "Ray leaked through a block");
        level.removeBlock(ray.below(),false);
        test.assertTrue(WorkshopRayLight.trace(level,ray)==2, "Ray did not return after removing obstruction");
        level.setBlockAndUpdate(roof,Blocks.WHITE_CONCRETE.defaultBlockState());
        refresh.run();
        test.assertTrue(WorkshopRegistry.at(level,panel,control).isPresent(),"Wall in light position");
        level.setBlockAndUpdate(roof.west(),WORKSHOP_LIGHT.get().defaultBlockState());
        refresh.run();
        test.assertTrue(WorkshopRegistry.at(level,panel,control).isEmpty(),"Pendant cannot replace the wall perimeter");
        level.setBlockAndUpdate(roof.west(),Blocks.WHITE_CONCRETE.defaultBlockState());
        for (var block : List.of(Blocks.SHROOMLIGHT, PRESSURE_WALL.get(), Blocks.AIR)) {
            level.setBlockAndUpdate(roof,block.defaultBlockState());
            refresh.run();
            test.assertTrue(WorkshopRegistry.at(level,panel,control).isEmpty(),"Invalid ceiling accepted " + block);
        }
        for (int i=0; i<inserts.size(); i++)
            level.setBlockAndUpdate(roof.offset(i%3,0,i/3),Blocks.WHITE_CONCRETE.defaultBlockState());
        refresh.run();
        test.assertTrue(WorkshopRegistry.at(level,panel,control).isPresent(),"Restored wall-only ceiling");
        System.out.println("IFN_CEILING_FIXTURES_OK lights=5 fan=1 addon=1 perimeter=ok");
    }
    private static void addon(GameTestHelper test, LoomMachine host, BlockPos root, Runnable refresh) {
        var level=test.getLevel();
        var start=root.east(20).south(2);
        test.assertTrue(WorkshopRegistry.types().containsKey(DUST),"Missing addon registration: "+WorkshopRegistry.types().keySet());
        for (int x=0;x<9;x++) for (int z=0;z<9;z++) {
            var p=start.offset(x,0,z);
            level.setBlockAndUpdate(p.below(),Blocks.POLISHED_ANDESITE.defaultBlockState());
            int d=Math.min(Math.min(x,8-x),Math.min(z,8-z));
            if (d==0 || d==2) for (int h=0;h<3;h++)
                level.setBlockAndUpdate(p.above(h),(d==0?PRESSURE_WALL.get():Blocks.WHITE_CONCRETE).defaultBlockState());
            if (d>2) level.setBlockAndUpdate(p.above(2),Blocks.WHITE_CONCRETE.defaultBlockState());
        }
        var parent=start.offset(1,0,1);
        var control=start.offset(3,0,3);
        level.setBlockAndUpdate(parent,Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        level.setBlockAndUpdate(control,Blocks.DROPPER.defaultBlockState());
        level.setBlockAndUpdate(control.south(),Blocks.CHEST.defaultBlockState());
        refresh.run();
        var panel=host.panel();
        test.assertTrue(panel.formed(),"Missing host after replacing floor: "+com.covalent.ifn.factory.FactoryFloorScan.scan(level,root.below()).problem());
        var nested=WorkshopRegistry.at(level,panel.getBlockPos(),control).orElseThrow(()->new IllegalStateException("No addon room: "+panel.shape().layout().rooms().stream().map(r -> r.type().id()).toList()));
        test.assertTrue(nested.type().id().equals(DUST) && nested.height()==2 && nested.width()==3,"Addon workshop");
        ceiling(test,panel.getBlockPos(),control,refresh);
        level.removeBlock(parent,false);
        refresh.run();
        test.assertTrue(WorkshopRegistry.at(level,panel.getBlockPos(),control).isEmpty(),"Missing enclosing workshop");
        level.setBlockAndUpdate(parent,Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        refresh.run();
        test.assertTrue(panel.shape().layout().rooms().size()==6,"Addon restored");
        var source=root.offset(27,2,20);
        var wire=source.east();
        var cable=source.east(3);
        var endpoint=source.east(4);
        var base=panel.bus();
        var axis=Blocks.STRIPPED_BIRCH_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        level.setBlockAndUpdate(wire,axis);
        level.setBlockAndUpdate(source.east(2),Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(cable,FACTORY_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(endpoint,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(source.west(),Blocks.BARREL.defaultBlockState());
        var edge=root.offset(32,2,22);
        level.setBlockAndUpdate(edge,Blocks.DISPENSER.defaultBlockState());
        level.setBlockAndUpdate(edge.east(),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(source,Blocks.DISPENSER.defaultBlockState());
        panel.invalidateBus();
        var bus=panel.bus();
        test.assertTrue(bus.routerSlots()==base.routerSlots()+154 && bus.channelLimit()==base.channelLimit()+46
                && bus.channelsUsed()==base.channelsUsed()+1 && bus.locallyAddressable(endpoint)
                && bus.memberAt(source.west())==null && bus.memberAt(edge.east())==null
                && NetworkRegistry.connection(level,wire).orElseThrow().panel().equals(panel.getBlockPos())
                && bus.memberAt(wire)==null && bus.memberAt(source)==null && FactoryBus.atDevice(level,endpoint)==bus,"Custom LAN");
        level.setBlockAndUpdate(wire,Blocks.STRIPPED_BIRCH_LOG.defaultBlockState());
        panel.invalidateBus();
        test.assertTrue(panel.bus().memberAt(endpoint)==null && NetworkRegistry.connection(level,cable).isEmpty(),"Incompatible faces");
        level.setBlockAndUpdate(wire,axis);
        level.removeBlock(source,false);
        panel.invalidateBus();
        test.assertTrue(panel.bus().memberAt(endpoint)==null && panel.bus().routerSlots()==base.routerSlots()+77,"Provider offline");
        level.setBlockAndUpdate(source,Blocks.DISPENSER.defaultBlockState());
        level.setBlockAndUpdate(cable,axis);
        panel.invalidateBus();
        test.assertTrue(panel.bus().locallyAddressable(endpoint) && FactoryBus.atDevice(level,endpoint)==panel.bus(),"Plain cable restored");
        level.removeBlock(wire,false);
        panel.invalidateBus();
        test.assertTrue(panel.bus().memberAt(endpoint)==null && FactoryBus.atDevice(level,endpoint)==null,"Broken cable");
        level.setBlockAndUpdate(wire,axis);
        panel.invalidateBus();
        test.assertTrue(panel.bus().locallyAddressable(endpoint),"Reconnect");
        var relay=root.offset(10,2,24);
        for (int x=0;x<2;x++) for (int z=0;z<2;z++)
            level.setBlockAndUpdate(relay.offset(x,0,z),Blocks.LIME_CONCRETE.defaultBlockState());
        var end=relay.west();
        level.setBlockAndUpdate(end,Blocks.BARREL.defaultBlockState());
        panel.invalidateBus();
        var cycle=panel.bus();
        test.assertTrue(cycle.routerSlots()==4200000000L && cycle.channelLimit()==96*96*16
                && cycle.locallyAddressable(end) && cycle.channelsUsed()==bus.channelsUsed()+1,"Cycle and saturated capacities");
        for (int x=0;x<2;x++) for (int z=0;z<2;z++)
            level.setBlockAndUpdate(relay.offset(x,1,z),Blocks.REDSTONE_BLOCK.defaultBlockState());
        panel.invalidateBus();
        test.assertTrue(panel.bus().memberAt(end)==null && panel.bus().routerSlots()==bus.routerSlots(),"Disabled providers");
        level.removeBlock(relay.east().above(),false);
        panel.invalidateBus();
        test.assertTrue(panel.bus().locallyAddressable(end),"Disabled source can still relay");
        System.out.println("IFN_ADDON_OK nested=2 providers=6 plain=true sided=true cycle=true reconnected=true");
    }
    private static void recovery(GameTestHelper test, LoomMachine host) {
        var level=test.getLevel();
        var registry=level.registryAccess();
        var buffer=new WorkshopBridge(host.router());
        var root=new CompoundTag();
        var entries=new ListTag();
        var water=AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER);
        for (long n : new long[]{17,Long.MAX_VALUE}) {
            var entry=new CompoundTag();
            entry.putUUID("factory",host.panel().machine());
            entry.putUUID("anchor",UUID.randomUUID());
            entry.putLong("pos",host.router().getBlockPos().asLong());
            entry.putString("level",level.dimension().location().toString());
            var items=new ListTag();
            items.add(GenericStack.writeTag(registry,new GenericStack(AEItemKey.of(Items.GLASS),n)));
            items.add(GenericStack.writeTag(registry,new GenericStack(water,n)));
            entry.put("outputs",items);
            entries.add(entry);
        }
        root.put("deliveries",entries);
        buffer.load(root,registry);
        buffer.flush();
        test.assertTrue(buffer.save(registry).equals(root),"Keep deliveries without CPU");
        var drops=new ArrayList<ItemStack>();
        buffer.drops(drops);
        test.assertTrue(drops.size()==4 && drops.get(2).get(appeng.api.ids.AEComponents.STORAGE_CELL_INV).getFirst().amount()==Long.MAX_VALUE,"Recover queue");
        var fluidCell=appeng.api.storage.StorageCells.getCellInventory(drops.getLast(),null);
        var source=IActionSource.ofMachine(host.router());
        test.assertTrue(fluidCell!=null && fluidCell.extract(water,Long.MAX_VALUE,Actionable.SIMULATE,source)==Long.MAX_VALUE
                && fluidCell.extract(water,1000,Actionable.MODULATE,source)==1000
                && fluidCell.extract(water,Long.MAX_VALUE,Actionable.MODULATE,source)==Long.MAX_VALUE-1000
                && fluidCell.extract(water,1,Actionable.MODULATE,source)==0,"Recover exact mB once");
    }
    static WorkshopController room(Level level, BlockPos corner, Block controller, Block... walls) {
        int width = walls.length*2+3;
        for (int x=0; x<width; x++) for (int z=0; z<width; z++) {
            var p = corner.offset(x,0,z);
            level.setBlockAndUpdate(p.below(),WORKSHOP_FLOOR.get().defaultBlockState());
            int layer = Math.min(Math.min(x,z),Math.min(width-1-x,width-1-z));
            if (layer < walls.length) for (int h=0; h<2; h++)
                level.setBlockAndUpdate(p.above(h),walls[layer].defaultBlockState());
        }
        var p = corner.offset(walls.length,0,walls.length);
        level.setBlockAndUpdate(p,controller.defaultBlockState());
        return (WorkshopController)level.getBlockEntity(p);
    }
    static void large(GameTestHelper test) throws IOException {
        var level=test.getLevel();
        var root=test.absolutePos(new BlockPos(2,2,2));
        var host=LoomGameFactory.build(test,root);
        var panel=host.panel();
        var controller=room(level,root.east(5),NETWORK_ROOM_CONTROLLER.get(),SHIELDED_WALL.get());
        int old=4;
        int[] sides={48,80,96}, heights={9,10,16};
        for (int i=0; i<3; i++) {
            int n=sides[i];
            for (int x=0; x<n; x++) for (int z=0; z<n; z++) if (x>=old || z>=old) {
                var pos=root.offset(x,-1,z);
                if (level.getBlockState(pos).getBlock()!=WORKSHOP_FLOOR.get())
                    level.setBlock(pos,FACTORY_FLOOR.get().defaultBlockState(),2);
            }
            FactoryMultiblock.refresh(level,panel.getBlockPos());
            test.assertTrue(!panel.formed(),"Reject missing tier "+i);
            controller.getInternalInventory().setItemDirect(i,IfnItems.RANGE_CARD.get().getDefaultInstance());
            FactoryMultiblock.refresh(level,panel.getBlockPos());
            test.assertTrue(panel.formed() && panel.shape().floorSide()==n && panel.shape().height()==heights[i],"Large tier "+i);
            old=n;
        }
        var edge=root.offset(95,15,95);
        level.setBlockAndUpdate(edge.west(),Blocks.DISPENSER.defaultBlockState());
        level.setBlockAndUpdate(edge,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(edge.above().west(),Blocks.DISPENSER.defaultBlockState());
        level.setBlockAndUpdate(edge.above(),Blocks.BARREL.defaultBlockState());
        panel.invalidateBus();
        test.assertTrue(panel.bus().locallyAddressable(edge) && panel.bus().memberAt(edge.above())==null,"Height limit");
        HallChecks.run(test, panel, root);
        level.removeBlock(root.offset(92,-1,90),false);
        FactoryMultiblock.refresh(level,panel.getBlockPos());
        test.assertTrue(!panel.formed() && FactoryBus.atDevice(level,edge)==null,"Remote floor gap disconnects network");
        System.out.println("IFN_LARGE_WORKSHOP_OK floors=48,80,96 maxHeight=16");
        test.succeed();
    }
    private static ItemStack smelt(Item target) {
        return smelt(target,1);
    }
    private static ItemStack smelt(Item target, long amount) {
        return PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.SAND),amount)),
                List.of(new GenericStack(AEItemKey.of(target),amount)));
    }
    private static final String DEFAULT = "/os/lib/greedy.ls";
    private static final String ADVANCED = "/os/lib/descent.ls";
    private static final int PID = 712;
    private static final String SAND_SOLUTION = "0,1,4,0";

    private static void operators(GameTestHelper test, LoomMachine host, WorkshopController sim, WorkshopController proc) {
        var probe = new WorkshopBridge(host.router());
        probe.refresh(host);
        var oak = sim.inspect(0);
        test.assertTrue(probe.patterns().size() == 2 && proc.published() == 1 && sim.published() == 1
                && oak.status().equals("ready") && sim.operator(0).equals(DEFAULT)
                && oak.rows().stream().anyMatch(row -> row.contains("minecraft:oak_log"))
                && oak.rows().stream().anyMatch(row -> row.contains("minecraft:oak_planks"))
                && proc.inspect(2).status().equals("recipe"), "Only verified recipes may be published " + oak);
        test.assertTrue(!proc.setOperator(0, "@ls") && !proc.setOperator(1, "/home/../solver.ls")
                && !proc.setOperator(1, "/data/solver.ls") && !proc.setOperator(1, "/home/solver.js")
                && proc.setOperator(1, ADVANCED) && proc.setOperator(3, "/home/solver.ls"),
                "Reject invalid paths and keep per-slot solvers");
        proc.getInternalInventory().setItemDirect(0, Items.SMOKER.getDefaultInstance());
        probe.refresh(host);
        test.assertTrue(proc.published() == 0 && proc.inspect(1).status().equals("recipe"), "Recheck replacement machine");
        proc.getInternalInventory().setItemDirect(0, Items.FURNACE.getDefaultInstance());
        var saved = new CompoundTag();
        var registry = test.getLevel().registryAccess();
        proc.saveAdditional(saved, registry);
        var restored = new WorkshopController(proc.getBlockPos(), proc.getBlockState());
        restored.loadTag(saved, registry);
        test.assertTrue(restored.operator(1).equals(ADVANCED) && restored.operator(3).equals("/home/solver.ls")
                && restored.getInternalInventory().getStackInSlot(0).is(Items.FURNACE), "Restore solvers by slot");
        test.assertTrue(proc.setOperator(3, "") && proc.operator(3).equals(DEFAULT), "Blank restores the default solver");
    }

    private static void operatorMenu(GameTestHelper test, WorkshopController proc) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(test.getLevel());
        var original = player.position();
        player.setPos(proc.getBlockPos().getCenter());
        var menu = new WorkshopMenu(WorkshopMenu.TYPE, 19, player.getInventory(), proc);
        try {
            var json = new com.google.gson.Gson();
            test.assertTrue(menu.formed && menu.page == 1 && menu.status.equals("ready") && menu.operator.equals(ADVANCED)
                    && menu.entries.contains("minecraft:glass"), "Machine slot excluded from solver menu");
            String change = json.toJson(Map.of("slot", 1, "revision", menu.revision, "source", "@ls"));
            proc.getInternalInventory().setItemDirect(0, Items.SMOKER.getDefaultInstance());
            menu.receiveClientAction("operator", change);
            test.assertTrue(proc.operator(1).equals(ADVANCED) && menu.status.equals("recipe"), "Reject stale machine edit");
            proc.getInternalInventory().setItemDirect(0, Items.FURNACE.getDefaultInstance());
            menu.receiveClientAction("change", "1");
            test.assertTrue(menu.page == 2 && menu.status.equals("recipe"), "Show rejected recipe in its own slot");
            menu.receiveClientAction("change", "-1");
            test.assertTrue(menu.page == 1 && menu.status.equals("ready"), "Return to the furnace recipe");
            menu.receiveClientAction("operator", json.toJson(Map.of("slot", 1, "revision", menu.revision, "source", "/os/kernel")));
            test.assertTrue(proc.operator(1).equals(ADVANCED), "Refuse a non-solver path from the client");
            menu.receiveClientAction("operator", json.toJson(Map.of("slot", 1, "revision", menu.revision, "source", "@ls")));
            test.assertTrue(menu.status.equals("ready") && menu.operator.equals("@ls") && proc.operator(1).equals("@ls"),
                    "Enable manual tickets from the workshop menu");
        } finally {
            menu.removed(player);
            player.setPos(original);
        }
    }

    private static String claim(GameTestHelper test, WorkshopBridge bridge, String item, int quantity) {
        String id = bridge.next(PID);
        test.assertTrue(!id.isBlank() && !id.startsWith("ERR_"), "Expected a manual ticket for " + item + ", got " + id);
        test.assertTrue(bridge.read(PID, id, "size").equals("1") && bridge.read(PID, id, "item0").contains(item)
                && bridge.read(PID, id, "qty0").equals(Integer.toString(quantity))
                && bridge.read(PID, id, "target0").equals(Integer.toString(quantity)),
                "Incorrect ticket for " + item + " " + bridge.read(PID, id, "qty0"));
        return id;
    }

    private static void containers(GameTestHelper test, LoomMachine host, WorkshopController sim) {
        var level = test.getLevel();
        var cells = new ItemStack[9];
        Arrays.fill(cells, ItemStack.EMPTY);
        cells[0] = Items.HONEY_BOTTLE.getDefaultInstance();
        var input = CraftingInput.of(1, 1, List.of(cells[0]));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var stack = PatternDetailsHelper.encodeCraftingPattern(recipe, cells,
                recipe.value().assemble(input, level.registryAccess()), false, false);
        sim.getInternalInventory().setItemDirect(1, stack);
        sim.setOperator(1, "@ls");
        var preview = sim.inspect(1);
        test.assertTrue(preview.status().equals("ready") && preview.rows().size() == 3
                && preview.rows().getLast().contains("minecraft:glass_bottle"), "Missing container row " + preview);
        var probe = new WorkshopBridge(host.router());
        probe.refresh(host);
        var grid = host.mainGrid();
        var cpu = (CraftingCPUCluster)grid.getCraftingService().getCpus().iterator().next();
        var inventory = new ListCraftingInventory(k -> {});
        var waiting = new ListCraftingInventory(k -> {});
        var honey = AEItemKey.of(Items.HONEY_BOTTLE);
        var bottle = AEItemKey.of(Items.GLASS_BOTTLE);
        inventory.insert(honey, 5, Actionable.MODULATE);
        var pattern = PatternDetailsHelper.decodePattern(stack, level);
        test.assertTrue(probe.run(cpu, pattern, 5, inventory, waiting, grid.getEnergyService()) == null,
                "A container recipe must wait for its calculation");
        var id = claim(test, probe, "minecraft:honey_bottle", 5);
        test.assertTrue(probe.read(PID, id, "hard0").equals("1")
                && probe.commit(PID, id, "0,1,0,0").equals("ERR_CONSERVATION_VIOLATION")
                && inventory.list.get(honey) == 5 && !probe.buffered(), "Container input cannot be approximated");
        test.assertTrue(probe.commit(PID, id, "5,0,0,0").equals("OK"), "Accept an exact container solution");
        test.runAfterDelay(39, () -> {
            probe.flush();
            test.assertTrue(probe.run(cpu, pattern, 5, inventory, waiting, grid.getEnergyService()) == null
                    && inventory.list.get(honey) == 5 && !probe.buffered(), "No output before the 40th tick");
        });
        test.runAfterDelay(40, () -> {
            probe.flush();
            var sources = host.compute().selected();
            var server = level.getServer();
            int before = LoomBudget.available(server, sources, Integer.MAX_VALUE);
            var batch = probe.run(cpu, pattern, 5, inventory, waiting, grid.getEnergyService());
            test.assertTrue(batch != null && batch.count() == 5 && inventory.list.get(honey) == 0
                    && LoomBudget.available(server, sources, Integer.MAX_VALUE) == before - 1
                    && batch.products().equals(Map.of(AEItemKey.of(Items.SUGAR), 15L, bottle, 5L))
                    && batch.returns().equals(Map.of(bottle, 5L)), "Container accounting " + sim.inspect(1));
            sim.getInternalInventory().setItemDirect(1, ItemStack.EMPTY);
            sim.setOperator(1, "");
        });
    }

    private static void rejectedBatches(GameTestHelper test, LoomMachine host, WorkshopController proc) {
        var grid = host.mainGrid();
        var cpu = (CraftingCPUCluster)grid.getCraftingService().getCpus().iterator().next();
        var probe = new WorkshopBridge(host.router());
        probe.refresh(host);
        var inventory = new ListCraftingInventory(k -> {});
        var waiting = new ListCraftingInventory(k -> {});
        var sand = AEItemKey.of(Items.SAND);
        inventory.insert(sand, 32, Actionable.MODULATE);
        var slots = proc.getInternalInventory();
        var stack = slots.getStackInSlot(1).copy();
        var pattern = PatternDetailsHelper.decodePattern(stack, test.getLevel());
        var energy = new double[2];
        var partial = (IEnergyService)java.lang.reflect.Proxy.newProxyInstance(IEnergyService.class.getClassLoader(),
                new Class<?>[]{IEnergyService.class}, (proxy,method,args) -> switch (method.getName()) {
                    case "extractAEPower" -> {
                        double requested = (double)args[0];
                        if (args[1] == Actionable.SIMULATE) yield requested;
                        energy[0] += ((PowerMultiplier)args[2]).multiply(requested / 2);
                        yield requested / 2;
                    }
                    case "injectPower" -> {
                        if (args[1] == Actionable.MODULATE) energy[1] += (double)args[0];
                        yield 0.0;
                    }
                    default -> throw new AssertionError(method);
                });
        slots.setItemDirect(1, ItemStack.EMPTY);
        test.assertTrue(probe.run(cpu, pattern, 32, inventory, waiting, partial) == null && probe.next(PID).isEmpty()
                && energy[0] == 0, "Do not issue tickets for a removed pattern");
        slots.setItemDirect(1, stack);
        var other = new WorkshopBridge(host.router());
        other.refresh(host);
        test.assertTrue(WorkshopBridge.dispatch(List.of(probe,other),cpu,pattern,32,inventory,waiting,partial,() -> true) == null
                && other.next(PID).isEmpty(), "Dispatch one ticket per task");
        String stale = claim(test, probe, "minecraft:sand", 32);
        test.assertTrue(WorkshopBridge.dispatch(List.of(other,probe),cpu,pattern,32,inventory,waiting,partial,() -> true) == null
                && other.next(PID).isEmpty() && probe.next(PID+1).isEmpty(), "Keep the issuer when routing order changes");
        probe.release(PID);
        test.assertTrue(probe.next(PID+1).equals(stale) && probe.commit(PID,stale,SAND_SOLUTION).equals("ERR_OWNER"),
                "A different worker may resume an abandoned ticket");
        probe.release(PID+1);
        test.assertTrue(probe.next(PID).equals(stale), "Reclaim ungraded ticket");
        slots.setItemDirect(0, Items.SMOKER.getDefaultInstance());
        test.assertTrue(probe.commit(PID, stale, SAND_SOLUTION).equals("ERR_STALE") && inventory.list.get(sand) == 32
                && energy[0] == 0 && !probe.buffered(), "Replacing a machine retires its outstanding tickets");
        slots.setItemDirect(0, Items.FURNACE.getDefaultInstance());
        test.assertTrue(probe.run(cpu, pattern, 32, inventory, waiting, partial) == null, "Reissue the ticket after repair");
        String id = claim(test, probe, "minecraft:sand", 32);
        test.assertTrue(!id.equals(stale) && probe.commit(PID, id, SAND_SOLUTION).equals("OK") && energy[0] == 0,
                "Retiring a ticket must not block the repaired furnace");
        var receipt = com.covalent.ifn.display.DisplayFrame.of(proc);
        test.assertTrue(receipt.item().equals("minecraft:glass") && receipt.state().equals("accepted")
                && receipt.batch()==32 && receipt.ticks()==17 && receipt.baseline()==256 && receipt.cost()==107
                && receipt.residual()==0, "Display must use verified grade " + receipt);
        test.runAfterDelay(17, () -> {
            probe.flush();
            var server = test.getLevel().getServer();
            var sources = host.compute().selected();
            int before = LoomBudget.available(server, sources, Integer.MAX_VALUE);
            test.assertTrue(probe.run(cpu, pattern, 32, inventory, waiting, partial) == null
                    && energy[0] > 0 && energy[0] == energy[1]
                    && LoomBudget.available(server, sources, Integer.MAX_VALUE) == before && inventory.list.get(sand) == 32
                    && !probe.buffered() && proc.lastBatch().signum() == 0 && proc.inspect(1).status().equals("power"),
                    "Roll back partial power, CU and batch " + proc.inspect(1));
            probe.clear();
        });
    }

    private static void upstream(GameTestHelper test, LoomMachine host, WorkshopController sim) {
        var level = test.getLevel();
        var cells = new ItemStack[9];
        Arrays.fill(cells, ItemStack.EMPTY);
        cells[0] = Items.OAK_PLANKS.getDefaultInstance();
        cells[3] = Items.OAK_PLANKS.getDefaultInstance();
        var input = CraftingInput.of(1, 2, List.of(cells[0], cells[3]));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var stack = PatternDetailsHelper.encodeCraftingPattern(recipe, cells,
                recipe.value().assemble(input, level.registryAccess()), false, false);
        var slots = sim.getInternalInventory();
        slots.setItemDirect(2, stack);
        sim.setOperator(2, "@ls");
        var probe = new WorkshopBridge(host.router());
        probe.refresh(host);
        var grid = host.mainGrid();
        var cpu = (CraftingCPUCluster)grid.getCraftingService().getCpus().iterator().next();
        var inventory = new ListCraftingInventory(k -> {});
        var planks = AEItemKey.of(Items.OAK_PLANKS);
        inventory.insert(planks, 6, Actionable.MODULATE);
        var pattern = PatternDetailsHelper.decodePattern(stack, level);
        test.assertTrue(probe.run(cpu, pattern, 3, inventory, new ListCraftingInventory(k -> {}), grid.getEnergyService()) == null,
                "Issue a ticket using the log-to-plank dependency");
        var id = probe.next(PID);
        test.assertTrue(!id.isEmpty() && probe.read(PID, id, "size").equals("2")
                && probe.read(PID, id, "item0").equals("minecraft:oak_planks") && probe.read(PID, id, "qty0").equals("6")
                && probe.read(PID, id, "item1").equals("minecraft:oak_log") && probe.read(PID, id, "qty1").equals("2"),
                "Six planks include two upstream logs " + sim.inspect(2));
        var upstream = slots.getStackInSlot(0).copy();
        slots.setItemDirect(0, ItemStack.EMPTY);
        test.assertTrue(probe.commit(PID, id, "6,0,0,0,2,0,0,0").equals("ERR_STALE")
                && inventory.list.get(planks) == 6 && !probe.buffered(), "An altered upstream pattern cancels the ticket");
        slots.setItemDirect(0, upstream);
        slots.setItemDirect(2, ItemStack.EMPTY);
        sim.setOperator(2, "");
    }

    private static void groupedBatch(GameTestHelper test, LoomMachine host, WorkshopController proc, BigInteger max) {
        var grouped = smelt(Items.GLASS, 64);
        proc.getInternalInventory().setItemDirect(1, grouped);
        var probe = new WorkshopBridge(host.router());
        probe.refresh(host);
        var grid = host.mainGrid();
        var cpu = (CraftingCPUCluster)grid.getCraftingService().getCpus().iterator().next();
        var inventory = new ListCraftingInventory(k -> {});
        var waiting = new ListCraftingInventory(k -> {});
        var sand = AEItemKey.of(Items.SAND);
        inventory.insert(sand, 64, Actionable.MODULATE);
        var server = test.getLevel().getServer();
        var pattern = PatternDetailsHelper.decodePattern(grouped, test.getLevel());
        test.assertTrue(probe.run(cpu, pattern, 1, inventory, waiting, grid.getEnergyService()) == null,
                "Start a grouped processing ticket");
        var id = claim(test, probe, "minecraft:sand", 64);
        test.assertTrue(probe.read(PID, id, "batch").equals("64") && probe.commit(PID, id, "64,0,0,0").equals("OK"),
                "One grouped recipe represents 64 furnace operations");
        test.runAfterDelay(40, () -> {
            probe.flush();
            var sources = host.compute().selected();
            int before = LoomBudget.available(server, sources, Integer.MAX_VALUE);
            test.assertTrue(before >= 2 && LoomBudget.spend(server, sources, before - 1) == before - 1, "Prepare one CU");
            test.assertTrue(probe.run(cpu, pattern, 1, inventory, waiting, grid.getEnergyService()) == null
                    && inventory.list.get(sand) == 64 && LoomBudget.available(server, sources, 2) == 1
                    && !probe.buffered(), "One CU cannot complete 64 furnace operations");
        });
        test.runAfterDelay(41, () -> {
            probe.flush();
            var sources = host.compute().selected();
            int before = LoomBudget.available(server, sources, Integer.MAX_VALUE);
            var batch = probe.run(cpu, pattern, 1, inventory, waiting, grid.getEnergyService());
            test.assertTrue(batch != null && batch.count() == 1 && batch.products().equals(Map.of(AEItemKey.of(Items.GLASS), 64L))
                    && proc.lastBatch().equals(BigInteger.valueOf(64)) && inventory.list.get(sand) == 0
                    && LoomBudget.available(server, sources, Integer.MAX_VALUE) == before - 2
                    && probe.commit(PID, id, "64,0,0,0").equals("ERR_REPLAY"),
                    "One task must pay for 64 operations exactly once " + proc.inspect(1));
            System.out.println("IFN_WORKSHOPS_OK rooms=6 tiers=3 batches=32+32+16x2 manual=107/17 auto=accepted upstream=2 menu=verified bottles=5 grouped=64 rollback=verified unique_dispatch=verified reclaim=verified u64=" + max);
            solverOrders(test,host,proc);
        });
    }

    private interface Step { void run() throws IOException; }
    private static void later(GameTestHelper test,int delay,Step step) {
        test.runAfterDelay(delay,() -> {
            try { step.run(); } catch (IOException problem) { throw new IllegalStateException(problem); }
        });
    }

    private static void solverOrders(GameTestHelper test,LoomMachine host,WorkshopController proc) {
        var level = test.getLevel();
        var grid = host.mainGrid();
        var bridge = host.router().loom().workshops();
        var stock = grid.getStorageService().getInventory();
        var sand = AEItemKey.of(Items.SAND);
        var glass = AEItemKey.of(Items.GLASS);
        var source = IActionSource.ofMachine(host.router());
        var owner = UUID.randomUUID();
        LoomMachine.recordOwner(level,host.panel().machine(),owner);
        host.memorySlot().cardInventory().setItemDirect(0,IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        proc.getInternalInventory().setItemDirect(1,smelt(Items.GLASS));
        var extra = host.router().getBlockPos().north().above(2);
        level.setBlockAndUpdate(extra,AEBlocks.CRAFTING_STORAGE_256K.block().defaultBlockState());
        var authority = (com.covalent.ifn.block.RootControllerUnitBlockEntity)level.getBlockEntity(extra.below(2).west());
        var device = level.getBlockEntity(extra);
        long mac = com.covalent.ifn.net.NetworkIdentity.mac(device);
        int ip = authority.subnet()+7;
        test.assertTrue(authority.lease(mac,ip),"Solver CPU lease");
        device.setData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS,
                new com.covalent.ifn.net.DeviceAddress(ip,authority.prefixLength(),authority.gatewayOf(ip),mac));
        later(test,20,() -> {
            var disk = host.mount("/").volume();
            disk.save("/home/manual.ls", """
                    import "std/solver" as solver;
                    let t = solver.next();
                    if (t == "") { return 1; }
                    if (solver.read(t,"qty0") != "32") { return 2; }
                    if (solver.commit(t,"0,0,0,0") != "ERR_FIT") { return 3; }
                    let solution = solver.coordinateDescent(t);
                    if (solver.commit(t,solution) != "OK") { return 4; }
                    if (solver.commit(t,solution) != "ERR_REPLAY") { return 5; }
                    print solver.read(t,"status");
                    return 42;
                    """);
            disk.save("/home/loop.ls", "while(true) {}");
            disk.save("/home/approx.ls", """
                    import "std/solver" as s;
                    let t = s.next();
                    s.commit(t,"3,0,4,0");
                    """);
        });
        test.assertTrue(stock.extract(glass,32,Actionable.MODULATE,source)==32,"Remove prior production");
        var plans = new LoomPlanner[5];
        var orders = new ScriptIO.SubmittedCraft[5];
        int[] pid = new int[1];
        for (int i=0;i<5;i++) {
            int phase = i;
            int start = new int[]{120,480,1730,2230,2790}[i];
            String path = new String[]{"@ls","@ls","/home/loop.ls","/home/approx.ls","@ls"}[i];
            later(test,start,() -> {
                LoomGameFactory.supplyPower(host);
                test.assertTrue(proc.setOperator(1,path),"Select solver " + path);
                if (phase != 1) test.assertTrue(stock.insert(sand,32,Actionable.MODULATE,source)==32,"Insert sand");
                test.assertTrue(stock.extract(sand,Long.MAX_VALUE,Actionable.SIMULATE,source)==32,"Sand balance after cancellation");
                plans[phase] = LoomPlanner.begin(level,grid,source,glass,32);
            });
            later(test,start+90,() -> {
                test.assertTrue(plans[phase].result().isDone(),"Solver planning stalled");
                orders[phase] = ScriptIO.submit(host,plans[phase],glass,32);
            });
            if (phase == 0) later(test,start+130,() -> {
                String id = claim(test,bridge,"minecraft:sand",32);
                orders[0].cpu().cancelJob();
                test.assertTrue(bridge.commit(PID,id,SAND_SOLUTION).equals("ERR_STALE") && !bridge.buffered(),"Cancelled CPU ticket");
            });
            if (phase == 1) later(test,start+130,() -> {
                test.assertTrue(host.compute().total() >= 256,"Idle CPU needed for player LS " + host.compute().total());
                pid[0] = host.router().kernel().submit(host,"/home/manual.ls",null,owner,() -> false);
            });
            if (phase == 4) later(test,start+1220,() -> {
                test.assertTrue(proc.inspect(1).status().equals("pending") && !bridge.buffered()
                        && stock.extract(glass,32,Actionable.SIMULATE,source)==0,"Do not settle before timeout");
            });
            if (phase > 0) later(test,start+(phase == 1 ? 1100 : phase == 4 ? 1500 : 420),() -> {
                var inspection = proc.inspect(1);
                if (phase == 1) {
                    var log = ScriptJobs.status(host,Integer.toString(pid[0]),false,owner,true);
                    test.assertTrue(log.contains("DONE K0 exit=42") && log.contains("accepted"),"Native ticket solver " + log + " " + inspection);
                }
                String expected = phase == 2 ? "ERR_BUDGET" : phase == 4 ? "ERR_EXPIRED" : "accepted";
                test.assertTrue(inspection.status().equals(expected) && (phase != 3 || inspection.detail().contains("L1=1"))
                        && stock.extract(sand,1,Actionable.SIMULATE,source)==0
                        && stock.extract(glass,Long.MAX_VALUE,Actionable.MODULATE,source)==32,"Solver order " + phase + " " + inspection);
                if (phase == 4) {
                    System.out.println("IFN_SOLVER_ORDERS_OK cancelled=1 native=42 replay=denied loop=baseline residual=1 expired=baseline glass=128");
                    test.succeed();
                }
            });
        }
    }
    private static void rackAndDoors(GameTestHelper test, LoomMachine host, WorkshopController network, Runnable refresh) {
        var level = test.getLevel();
        var pos = network.getBlockPos().south();
        level.setBlockAndUpdate(pos, RACK.get().defaultBlockState());
        var rack = (RackBlockEntity) level.getBlockEntity(pos);
        var models = RackSwitchItem.Model.values();
        for (int i=0; i<4; i++) {
            var stack = IfnItems.RACK_SWITCHES.get(models[i]).get().getDefaultInstance();
            test.assertTrue(rack.mount(i*2, stack) == i*2 && rack.anchor(i*2+1) == i*2, "Mount 2U " + i);
            test.assertTrue(rack.mount(i*2+1, stack) == -1, "Overlap");
        }
        test.assertTrue(rack.mount(7, Items.FURNACE.getDefaultInstance()) == -1 && !rack.running(0), "Full, no power");
        var saved = rack.saveWithoutMetadata(level.registryAccess());
        var copy = new RackBlockEntity(pos, rack.getBlockState());
        copy.loadWithComponents(saved,level.registryAccess());
        test.assertTrue(copy.switches()==4 && copy.copperPorts()==54 && copy.eject(7).is(IfnItems.RACK_SWITCHES.get(models[3]).get())
                && copy.eject(6).isEmpty(), "2U save and eject once");
        var h900p = IfnItems.RACK_SWITCHES.get(RackSwitchItem.Model.H900P).get().getDefaultInstance();
        test.assertTrue(copy.mount(7,h900p)==6 && copy.copperPorts()==60 && copy.switches()==4
                && !copy.getInternalInventory().insertItem(7,Items.CHEST.getDefaultInstance(),false).isEmpty()
                && copy.eject(8).isEmpty() && !copy.fits(Integer.MAX_VALUE,h900p), "Top 2U, automation and rack bounds");
        copy.eject(6);
        test.assertTrue(copy.mount(6,IfnItems.NETWORK_SWITCH.get().getDefaultInstance())==6
                && copy.switches()==4 && copy.anchor(7)==6 && copy.copperPorts()==48, "Legacy switch occupies 2U");
        refresh.run();
        var layout = host.panel().shape().layout();
        test.assertTrue(layout.mounted()==4 && layout.switches()==5 && layout.routes(16,true)==566
                && layout.routes(16,false)==32 && layout.routes(0,true)==0, "Copper ports, rack power and legacy switch");
        host.panel().serverTick();
        test.assertTrue(rack.running(1) && rack.running(7) && host.panel().bus().routerSlots()==layout.routes(8), "Live switch");
        rack.eject(1);
        test.assertTrue(rack.mount(0, Items.FURNACE.getDefaultInstance())==0 && !rack.running(0)
                && rack.mount(1, Items.CHEST.getDefaultInstance())==1 && rack.switches()==3, "Passive equipment");
        var entrance = network.getBlockPos().north();
        var second = entrance.east();
        var door = (WorkshopDoor) SHIELDED_DOOR.get();
        var left = door.defaultBlockState().setValue(WorkshopDoor.FACING, Direction.NORTH);
        var right = left.setValue(WorkshopDoor.HINGE,net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT);
        for (var p : List.of(entrance,second)) {
            var state = p.equals(entrance) ? left : right;
            level.setBlock(p,state,2);
            level.setBlockAndUpdate(p.above(),state.setValue(WorkshopDoor.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        }
        refresh.run();
        test.assertTrue(network.panel() != null && rack.running(7) && host.panel().bus().routerSlots()==174,
                "Closed double door and route cache refreshed after eject");
        var signal = entrance.north();
        level.setBlockAndUpdate(signal,Blocks.REDSTONE_BLOCK.defaultBlockState());
        refresh.run();
        test.assertTrue(network.panel()!=null && level.getBlockState(second.above()).getValue(WorkshopDoor.OPEN), "Open pair");
        level.removeBlock(signal,false);
        test.assertTrue(!level.getBlockState(second).getValue(WorkshopDoor.OPEN), "Pair closes together");
        level.removeBlock(second,false);
        level.setBlockAndUpdate(signal,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlock(second,right,2);
        door.setPlacedBy(level,second,right,null,door.asItem().getDefaultInstance());
        test.assertTrue(level.getBlockState(second).getValue(WorkshopDoor.POWERED)
                && level.getBlockState(second.above()).getValue(WorkshopDoor.OPEN), "New leaf joins powered door");
        level.removeBlock(entrance.above(),false);
        test.assertTrue(!level.getBlockState(second).getValue(WorkshopDoor.POWERED)
                && !level.getBlockState(second.above()).getValue(WorkshopDoor.OPEN), "Removed signal-bearing leaf releases partner");
        level.removeBlock(signal,false);
        refresh.run();
        test.assertTrue(network.panel()==null && host.panel().shape().layout().switches()==0
                && !rack.running(7) && host.panel().bus().routerSlots()==8, "Broken door disconnects rack");
        for (var p : List.of(entrance,second)) for (int i=0;i<2;i++)
            level.setBlockAndUpdate(p.above(i),SHIELDED_WALL.get().defaultBlockState());
        level.removeBlock(pos,false);
        refresh.run();
        var memory = host.memorySlot();
        var original = memory.cardInventory().getStackInSlot(3);
        memory.cardInventory().setItemDirect(3,IfnItems.MEMORY_CARD_256K.get().getDefaultInstance());
        test.assertTrue((memory.cardFaces() >>> 12)==5, "Fourth RAM tier");
        memory.cardInventory().setItemDirect(3,original);
        System.out.println("IFN_RACK_OK units=8 switches=4 double-door=ok passive=off");
    }

    static void run(GameTestHelper test) throws IOException {
        var max = new BigInteger("18446744073709551615");
        test.assertTrue(WorkshopMath.U64.equals(max) && WorkshopMath.lanes(WorkshopMath.charge(max)).equals(max)
                && WorkshopMath.lanes(WorkshopMath.charge(max)-1).compareTo(max)<0,"Unsigned throughput");
        test.assertTrue(WorkshopMath.fit(Long.MAX_VALUE,max,Map.of(1,1L),Map.of(2,4L),k->Long.MAX_VALUE,k->3L)==Long.MAX_VALUE/4,"Batch overflow");
        var saturated = new WorkshopLayout(3,32,List.of());
        test.assertTrue(saturated.routes(1)==4200000000L && saturated.routes(Integer.MAX_VALUE)==4200000000L,"Route saturation");
        var level = test.getLevel();
        var root = test.absolutePos(new BlockPos(2,2,2));
        var host = LoomGameFactory.build(test,root);
        for (int x=0; x<18; x++) for (int z=0; z<18; z++)
            level.setBlockAndUpdate(root.offset(x,-1,z),FACTORY_FLOOR.get().defaultBlockState());
        var network = room(level,root.east(5),NETWORK_ROOM_CONTROLLER.get(),SHIELDED_WALL.get());
        level.setBlockAndUpdate(network.getBlockPos().east(),NETWORK_SWITCH.get().defaultBlockState());
        var pool = room(level,root.east(11),CRAFTING_WORKSHOP_CONTROLLER.get(),SHIELDED_WALL.get(),SOUNDPROOF_WALL.get());
        for (int i=1;i<=2;i++) level.setBlockAndUpdate(pool.getBlockPos().east(i),AEBlocks.MOLECULAR_ASSEMBLER.block().defaultBlockState());
        var sim = room(level,root.south(9),SIMULATED_CRAFTING_CONTROLLER.get(),REINFORCED_WALL.get(),SHIELDED_WALL.get());
        var proc = room(level,root.south(9).east(9),SIMULATED_PROCESSING_CONTROLLER.get(),REINFORCED_WALL.get(),SOUNDPROOF_WALL.get(),SHIELDED_WALL.get());
        Runnable refresh = ()->FactoryMultiblock.refresh(level,host.panel().getBlockPos());
        refresh.run();
        test.assertTrue(host.panel().shape()!=null && host.panel().shape().layout().rooms().size()==4 && network.panel()!=null,"Four workshops");
        rackAndDoors(test, host, network, refresh);
        int[] sides={32,48,80,96}, heights={8,9,10,16};
        for (int i=0;i<4;i++) {
            if (i>0) network.getInternalInventory().setItemDirect(i-1,IfnItems.RANGE_CARD.get().getDefaultInstance());
            refresh.run();
            var layout = host.panel().shape().layout();
            test.assertTrue(layout.sideLimit()==sides[i] && layout.height()==heights[i] && layout.switches()==1 && layout.routes(16)==32,"Range tier "+i);
        }
        network.getInternalInventory().setItemDirect(1,ItemStack.EMPTY);
        refresh.run();
        test.assertTrue(host.panel().shape().layout().cards()==2,"Withdraw range card");
        var gap=root.east(5).above();
        level.removeBlock(gap,false);
        refresh.run();
        test.assertTrue(sim.panel()==null && proc.panel()==null && pool.panel()!=null && network.panel()==null,"Broken shield");
        level.setBlockAndUpdate(gap,SHIELDED_WALL.get().defaultBlockState());
        refresh.run();
        test.assertTrue(host.panel().shape().layout().at(pool.getBlockPos()).devices().size()==2,"Pool count");
        SequenceWorkshopChecks.run(test, pool, refresh);
        for (int x=0; x<33; x++) for (int z=0; z<33; z++) if (x>=18 || z>=18)
            level.setBlockAndUpdate(root.offset(x,-1,z),FACTORY_FLOOR.get().defaultBlockState());
        refresh.run();
        test.assertTrue(host.panel().shape().floorSide()==33,"Expanded floor");
        for (int i : new int[]{0,2}) network.getInternalInventory().setItemDirect(i,ItemStack.EMPTY);
        refresh.run();
        test.assertTrue(!host.panel().formed(),"Oversized without range cards");
        network.getInternalInventory().setItemDirect(0,IfnItems.RANGE_CARD.get().getDefaultInstance());
        refresh.run();
        addon(test,host,root,refresh);
        recovery(test,host);
        sim.remaining(0);
        sim.account(Long.MAX_VALUE);
        sim.account(Long.MAX_VALUE);
        test.assertTrue(sim.remaining(0).equals(BigInteger.ONE),"Unsigned carry");
        sim.account(1);
        test.assertTrue(sim.remaining(0).signum()==0,"Unsigned exhaustion");
        var press=AEItemKey.of(appeng.core.definitions.AEItems.LOGIC_PROCESSOR_PRESS.stack());
        var circuit=AEItemKey.of(appeng.core.definitions.AEItems.LOGIC_PROCESSOR_PRINT.stack());
        var materials=Map.of(press,1L,AEItemKey.of(Items.GOLD_INGOT),1L);
        test.assertTrue(WorkshopMachines.accepts(level,AEBlocks.INSCRIBER.stack(),materials,Map.of(press,1L,circuit,1L))
                && !WorkshopMachines.accepts(level,AEBlocks.INSCRIBER.stack(),materials,Map.of(circuit,1L)),"Inscriber press conservation");
        proc.getInternalInventory().setItemDirect(0,Items.FURNACE.getDefaultInstance());
        proc.getInternalInventory().setItemDirect(1,smelt(Items.GLASS));
        proc.getInternalInventory().setItemDirect(2,smelt(Items.DIAMOND));
        var cells = new ItemStack[9];
        Arrays.fill(cells,ItemStack.EMPTY);
        cells[0]=Items.OAK_LOG.getDefaultInstance();
        var input = CraftingInput.of(1,1,List.of(cells[0]));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        sim.getInternalInventory().setItemDirect(0,PatternDetailsHelper.encodeCraftingPattern(recipe,cells,
                recipe.value().assemble(input,level.registryAccess()),false,false));
        operators(test,host,sim,proc);
        operatorMenu(test,proc);
        test.runAtTickTime(480, () -> containers(test,host,sim));
        var drive=root.north();
        level.setBlockAndUpdate(drive,AEBlocks.DRIVE.block().defaultBlockState());
        level.setBlockAndUpdate(drive.above(),AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(drive.east(),AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState());
        level.setBlockAndUpdate(drive.west(),ROOT_CONTROLLER_UNIT.get().defaultBlockState());
        var authority=(com.covalent.ifn.block.RootControllerUnitBlockEntity)level.getBlockEntity(drive.west());
        int ip=authority.subnet()+2;
        for (var pos : List.of(drive,root,drive.east(),drive.above())) {
            var device=level.getBlockEntity(pos);
            long mac=com.covalent.ifn.net.NetworkIdentity.mac(device);
            test.assertTrue(authority.lease(mac,ip),"Lease");
            device.setData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS,new com.covalent.ifn.net.DeviceAddress(ip,authority.prefixLength(),authority.gatewayOf(ip),mac));
            ip++;
        }
        ((appeng.blockentity.storage.DriveBlockEntity)level.getBlockEntity(drive)).getInternalInventory().setItemDirect(0,appeng.core.definitions.AEItems.ITEM_CELL_1K.stack());
        var source=IActionSource.ofMachine(host.router());
        var plans=new LoomPlanner[3];
        for(int order=0;order<3;order++) {
            int step=order;
            var material=AEItemKey.of(step==0 ? Items.SAND : step==1 ? Items.OAK_LOG : Items.BIRCH_LOG);
            var target=AEItemKey.of(step==0 ? Items.GLASS : step==1 ? Items.OAK_PLANKS : Items.BIRCH_PLANKS);
            int count=step==0?32:128;
            int start=150+step*400;
            test.runAtTickTime(start,()->{
                var grid=host.mainGrid();
                var bridge=host.router().loom().workshops();
                test.assertTrue(grid!=null && bridge.patterns().size()==2 && proc.published()==1 && (step==2 ? pool : sim).published()==1,"Workshop patterns "+bridge.patterns()+" "+host.status());
                if (step == 0) {
                    rejectedBatches(test,host,proc);
                    upstream(test,host,sim);
                }
                test.assertTrue(grid.getStorageService().getInventory().insert(material,32,Actionable.MODULATE,source)==32,"Insert material");
                try { plans[step]=LoomPlanner.begin(level,grid,source,target,count); }
                catch(IOException e) { throw new IllegalStateException(e); }
            });
            test.runAtTickTime(start+90,()->{
                test.assertTrue(plans[step].result().isDone(),"Planner stalled");
                try { ScriptIO.submit(host,plans[step],target,count); }
                catch(IOException e) { throw new IllegalStateException(e); }
            });
            if (step == 0) test.runAtTickTime(start + 130, () -> {
                var grid = host.mainGrid();
                var bridge = host.router().loom().workshops();
                test.assertTrue(proc.lastBatch().signum() == 0 && grid.getStorageService().getCachedInventory().get(target) == 0
                        && grid.getCraftingService().getCpus().stream().anyMatch(cpu -> cpu.isBusy()),
                        "A planned order waits for the player's solution");
                String id = claim(test, bridge, "minecraft:sand", 32);
                test.assertTrue(bridge.next(PID + 1).isEmpty() && bridge.read(PID + 1, id, "size").equals("ERR_OWNER")
                        && bridge.commit(PID + 1, id, SAND_SOLUTION).equals("ERR_OWNER"), "Ticket PID ownership");
                test.assertTrue(bridge.commit(PID, id, "0,0,0,0").equals("ERR_FIT") && !bridge.buffered()
                        && proc.lastBatch().signum() == 0, "A zero vector cannot authorize a batch");
                test.assertTrue(bridge.commit(PID, id, SAND_SOLUTION).equals("OK")
                        && bridge.commit(PID, id, SAND_SOLUTION).equals("ERR_REPLAY")
                        && bridge.read(PID, id, "detail").contains("cost=107 L1=0 ticks=17"),
                        "One calculation for 32 sand " + proc.inspect(1));
                test.runAfterDelay(16, () -> test.assertTrue(proc.lastBatch().signum() == 0 && !bridge.buffered()
                        && grid.getStorageService().getCachedInventory().get(target) == 0, "Premature furnace output"));
                test.runAfterDelay(75, () -> test.assertTrue(bridge.commit(PID, id, SAND_SOLUTION).equals("ERR_REPLAY")
                        && bridge.read(PID, id, "status").equals("accepted"), "Keep the completed ticket receipt"));
            });
            test.runAtTickTime(start+320,()->{
                var stock=host.mainGrid().getStorageService().getCachedInventory();
                var c=step==0?proc:step==1?sim:pool;
                test.assertTrue(stock.get(material)==0 && stock.get(target)==count && c.lastBatch().equals(BigInteger.valueOf(step==2?2:32)),
                        "Batch "+step+" raw="+stock.get(material)+" product="+stock.get(target)+" count="+c.lastBatch());
                if (step == 1) {
                    test.assertTrue(sim.inspect(0).status().equals("accepted")
                            && sim.inspect(0).detail().contains("cost=107 L1=0 ticks=17"),
                            "Default greedy solver must run inside K0 " + sim.inspect(0));
                    cells[0]=Items.BIRCH_LOG.getDefaultInstance();
                    var birch=CraftingInput.of(1,1,List.of(cells[0]));
                    var birchRecipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,birch,level).orElseThrow();
                    pool.getInternalInventory().setItemDirect(0,PatternDetailsHelper.encodeCraftingPattern(birchRecipe,cells,
                            birchRecipe.value().assemble(birch,level.registryAccess()),false,false));
                    level.removeBlock(sim.getBlockPos(),false);
                    refresh.run();
                }
                if (step == 2) groupedBatch(test,host,proc,max);
            });
        }
    }
}
