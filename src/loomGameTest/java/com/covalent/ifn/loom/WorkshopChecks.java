package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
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
    static void register(RegisterWorkshopsEvent event) {
        var wall = new WorkshopMaterials.Wall(ResourceLocation.parse("ifn_test:filtered"));
        var floor = new WorkshopMaterials.Floor(ResourceLocation.parse("ifn_test:sealed"));
        event.wall(Blocks.WHITE_CONCRETE,wall);
        event.floor(Blocks.POLISHED_ANDESITE,floor);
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
        var roof=control.above(2);
        level.setBlockAndUpdate(parent,Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        level.setBlockAndUpdate(control,Blocks.DROPPER.defaultBlockState());
        level.setBlockAndUpdate(control.south(),Blocks.CHEST.defaultBlockState());
        refresh.run();
        var panel=host.panel();
        test.assertTrue(panel.formed(),"Missing host after replacing floor: "+com.covalent.ifn.factory.FactoryFloorScan.scan(level,root.below()).problem());
        var nested=WorkshopRegistry.at(level,panel.getBlockPos(),control).orElseThrow(()->new IllegalStateException("No addon room: "+panel.shape().layout().rooms().stream().map(r -> r.type().id()).toList()));
        test.assertTrue(nested.type().id().equals(DUST) && nested.height()==2 && nested.width()==3,"Addon workshop");
        level.removeBlock(roof,false);
        refresh.run();
        test.assertTrue(WorkshopRegistry.at(level,panel.getBlockPos(),control).isEmpty(),"Missing roof");
        level.setBlockAndUpdate(roof,Blocks.WHITE_CONCRETE.defaultBlockState());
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
        for (long n : new long[]{17,Long.MAX_VALUE}) {
            var entry=new CompoundTag();
            entry.putUUID("factory",host.panel().machine());
            entry.putUUID("anchor",UUID.randomUUID());
            entry.putLong("pos",host.router().getBlockPos().asLong());
            entry.putString("level",level.dimension().location().toString());
            var items=new ListTag();
            items.add(GenericStack.writeTag(registry,new GenericStack(AEItemKey.of(Items.GLASS),n)));
            entry.put("outputs",items);
            entries.add(entry);
        }
        root.put("deliveries",entries);
        buffer.load(root,registry);
        buffer.flush();
        test.assertTrue(buffer.save(registry).equals(root),"Keep deliveries without CPU");
        var drops=new ArrayList<ItemStack>();
        buffer.drops(drops);
        test.assertTrue(drops.size()==2 && drops.getLast().get(appeng.api.ids.AEComponents.STORAGE_CELL_INV).getFirst().amount()==Long.MAX_VALUE,"Recover queue");
    }
    private static WorkshopController room(Level level, BlockPos corner, Block controller, Block... walls) {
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
        level.removeBlock(root.offset(92,-1,90),false);
        FactoryMultiblock.refresh(level,panel.getBlockPos());
        test.assertTrue(!panel.formed() && FactoryBus.atDevice(level,edge)==null,"Remote floor gap disconnects network");
        System.out.println("IFN_LARGE_WORKSHOP_OK floors=48,80,96 maxHeight=16");
        test.succeed();
    }
    private static ItemStack smelt(Item target) {
        return PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.SAND),1)),
                List.of(new GenericStack(AEItemKey.of(target),1)));
    }
    static void run(GameTestHelper test) throws IOException {
        var max = new BigInteger("18446744073709551615");
        test.assertTrue(WorkshopMath.capacity(8,8).equals(max) && WorkshopMath.cost(max,8)==8
                && WorkshopMath.capacity(Integer.MAX_VALUE,1).equals(max),"Unsigned throughput");
        test.assertTrue(WorkshopMath.fit(Long.MAX_VALUE,max,Map.of(1,1L),Map.of(2,4L),k->Long.MAX_VALUE,k->3L)==Long.MAX_VALUE/4,"Batch overflow");
        test.assertTrue(new WorkshopLayout(3,32,List.of()).routes(512)==4200000000L,"Route saturation");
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
        for (int i=0;i<3;i++) { sim.tune(); proc.tune(); }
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
                test.assertTrue(grid.getStorageService().getInventory().insert(material,32,Actionable.MODULATE,source)==32,"Insert material");
                try { plans[step]=LoomPlanner.begin(level,grid,source,target,count); }
                catch(IOException e) { throw new IllegalStateException(e); }
            });
            test.runAtTickTime(start+90,()->{
                test.assertTrue(plans[step].result().isDone(),"Planner stalled");
                try { ScriptIO.submit(host,plans[step],target,count); }
                catch(IOException e) { throw new IllegalStateException(e); }
            });
            test.runAtTickTime(start+320,()->{
                var stock=host.mainGrid().getStorageService().getCachedInventory();
                var c=step==0?proc:step==1?sim:pool;
                test.assertTrue(stock.get(material)==0 && stock.get(target)==count && c.lastBatch().equals(BigInteger.valueOf(step==2?2:32)),
                        "Batch "+step+" raw="+stock.get(material)+" product="+stock.get(target)+" count="+c.lastBatch());
                if (step==1) {
                    cells[0]=Items.BIRCH_LOG.getDefaultInstance();
                    var birch=CraftingInput.of(1,1,List.of(cells[0]));
                    var birchRecipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,birch,level).orElseThrow();
                    pool.getInternalInventory().setItemDirect(0,PatternDetailsHelper.encodeCraftingPattern(birchRecipe,cells,
                            birchRecipe.value().assemble(birch,level.registryAccess()),false,false));
                    level.removeBlock(sim.getBlockPos(),false);
                    refresh.run();
                }
                if (step==2) {
                    System.out.println("IFN_WORKSHOPS_OK rooms=6 tiers=3 batches=32+32+16x2 u64="+max);
                    test.succeed();
                }
            });
        }
    }
}
