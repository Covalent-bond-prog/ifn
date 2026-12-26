package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEItems;
import com.covalent.ifn.api.workshop.WorkshopRegistry;
import com.covalent.ifn.builder.WorkshopPlan;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.workshop.WorkshopController;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import static com.covalent.ifn.registry.IfnBlocks.*;

final class IndustrialHallChecks {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final String IE = "immersiveengineering:";
    private IndustrialHallChecks() {}

    private static AEItemKey item(String id) {
        return AEItemKey.of(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }
    private static AEFluidKey fluid(String name) {
        return AEFluidKey.of(BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(IE+name)).orElseThrow());
    }
    private static List<GenericStack> stacks(Map<AEKey,Long> values) {
        return values.entrySet().stream().map(e -> new GenericStack(e.getKey(),e.getValue())).toList();
    }
    private static Map<AEKey,Long> products(AEKey first, long n, AEKey secondary, long m) {
        var result = new LinkedHashMap<AEKey,Long>();
        result.put(first,n);
        result.put(secondary,m);
        return result;
    }
    private static void pattern(GameTestHelper test, WorkshopController hall, boolean valid,
                                Map<AEKey,Long> inputs, Map<AEKey,Long> outputs) {
        var stack = PatternDetailsHelper.encodeProcessingPattern(stacks(inputs),stacks(outputs));
        hall.getInternalInventory().setItemDirect(1,stack);
        var inspection = hall.inspect(1);
        test.assertTrue(inspection.status().equals(valid ? "ready" : "recipe"),
                hall.kind()+" pattern "+inputs+" -> "+outputs+" valid="+valid+" got "+inspection);
    }

    private static WorkshopController build(GameTestHelper test, BlockPos pos, String name, String device) {
        var level = test.getLevel();
        var plan = WorkshopPlan.create(name,pos,Direction.NORTH);
        var controller = WorkshopPlan.controller(name);
        WorkshopController hall = null;
        for (var step : plan.steps()) {
            level.setBlock(step.pos(),step.state(),FLAGS);
            if (step.door()) level.setBlock(step.upper(),step.upperState(),FLAGS);
            if (step.state().is(controller)) hall = (WorkshopController)level.getBlockEntity(step.pos());
        }
        test.assertTrue(hall != null,"Missing blueprint controller "+name);
        var slots = hall.getInternalInventory();
        test.assertTrue(!slots.insertItem(0,Items.FURNACE.getDefaultInstance(),false).isEmpty()
                && slots.insertItem(0,item(device).toStack(),false).isEmpty(),"Equipment filter "+name);
        return hall;
    }

    static void run(GameTestHelper test) throws IOException {
        boolean ie = ModList.get().isLoaded("immersiveengineering");
        boolean ori = ModList.get().isLoaded("oritech");
        test.assertTrue((PETROCHEMICAL_CONTROLLER != null)==ie && WorkshopPlan.names().contains("petrochemical")==ie
                && WorkshopRegistry.types().containsKey(WorkshopRegistry.PETROCHEMICAL)==ie
                && (PANDORA_CONTROLLER != null)==ori && WorkshopPlan.names().contains("pandora")==ori
                && WorkshopRegistry.types().containsKey(WorkshopRegistry.PANDORA)==ori,"Optional hall registration");
        if (!ie && !ori) {
            System.out.println("IFN_INDUSTRIAL_HALLS_OK optional=absent");
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var host = LoomGameFactory.shellHost(test);
        var root = host.router().getBlockPos();
        var drive = (DriveBlockEntity)level.getBlockEntity(root.north());
        drive.getInternalInventory().setItemDirect(0,AEItems.ITEM_CELL_1K.stack());
        drive.getInternalInventory().setItemDirect(1,AEItems.FLUID_CELL_1K.stack());
        for (int x=0; x<56; x++) for (int z=0; z<56; z++) if (x>=4 || z>=4)
            level.setBlock(root.offset(x,-1,z),FACTORY_FLOOR.get().defaultBlockState(),FLAGS);
        var network = WorkshopChecks.room(level,root.east(5),NETWORK_ROOM_CONTROLLER.get(),SHIELDED_WALL.get());
        for (int n=0; n<3; n++) network.getInternalInventory().setItemDirect(n,IfnItems.RANGE_CARD.get().getDefaultInstance());
        var pump = ie ? build(test,root.offset(14,0,7),"petrochemical",IE+"fluid_pump") : null;
        var core = ori ? build(test,root.offset(43,0,7),"pandora","oritech:machine_core_7") : null;
        FactoryMultiblock.refresh(level,host.panel().getBlockPos());
        test.assertTrue(host.panel().formed() && (!ie || pump.panel()==host.panel())
                && (!ori || core.panel()==host.panel()),"Optional factory halls not formed");
        if (ie) {
            var acid = fluid("redstone_acid");
            pattern(test,pump,true,Map.of(AEFluidKey.of(Fluids.WATER),250L,AEItemKey.of(Items.REDSTONE),1L),Map.of(acid,250L));
            pattern(test,pump,true,Map.of(AEItemKey.of(Items.WHEAT_SEEDS),1L),Map.of(fluid("plantoil"),80L));
            pattern(test,pump,true,Map.of(AEItemKey.of(Items.APPLE),1L),Map.of(fluid("ethanol"),80L));
            var catalyst = item(IE+"dust_saltpeter");
            var diesel = fluid("biodiesel");
            Map<AEKey,Long> brew = Map.of(fluid("plantoil"),8L,fluid("ethanol"),8L,catalyst,1L);
            pattern(test,pump,false,brew,Map.of(diesel,16L));
            pattern(test,pump,false,brew,products(diesel,16L,catalyst,2L));
            pattern(test,pump,false,brew,products(catalyst,1L,diesel,16L));
            pattern(test,pump,true,brew,products(diesel,16L,catalyst,1L));
            pattern(test,pump,false,Map.of(diesel,95L,fluid("potion"),5L),Map.of(fluid("high_power_biodiesel"),100L));
            var resin = fluid("phenolic_resin");
            Map<AEKey,Long> reactants = Map.of(fluid("acetaldehyde"),12L,fluid("creosote"),8L);
            pattern(test,pump,false,reactants,Map.of(resin,9L));
            pattern(test,pump,false,Map.of(fluid("acetaldehyde"),11L,fluid("creosote"),8L),Map.of(resin,8L));
            pattern(test,pump,false,reactants,Map.of(resin,8L,AEItemKey.of(Items.DIAMOND),1L));
            pattern(test,pump,true,reactants,Map.of(resin,8L));
            test.assertTrue(pump.setOperator(1,"@ls"),"Petrochemical manual solver");
            order(test,host,pump,200,reactants,resin,Map.of(resin,8L),true);
        }
        if (ori) {
            var process = item("oritech:processing_unit");
            var wafer = item("oritech:silicon_wafer");
            var engine = item("oritech:advanced_computing_engine");
            pattern(test,core,true,Map.of(process,1L,wafer,2L),Map.of(engine,1L));
            pattern(test,core,false,Map.of(process,1L,wafer,1L),Map.of(engine,1L));
            pattern(test,core,false,Map.of(AEFluidKey.of(Fluids.WATER),1000L),Map.of(AEItemKey.of(Items.ICE),3L));
            var dust = item("oritech:iron_dust");
            var small = item("oritech:small_iron_dust");
            Map<AEKey,Long> raw = Map.of(AEItemKey.of(Items.RAW_IRON),1L);
            var products = products(dust,1L,small,3L);
            pattern(test,core,false,raw,Map.of(dust,1L));
            pattern(test,core,false,raw,Map.of(dust,1L,small,4L));
            pattern(test,core,true,raw,products);
            order(test,host,core,420,raw,dust,products,false);
        }
        test.runAtTickTime(110,() -> System.out.println("IFN_INDUSTRIAL_BOOT online="+(host.mainGrid()!=null)
                +" petro="+(pump==null ? "-" : pump.published())+" pandora="+(core==null ? "-" : core.published())));
        test.runAtTickTime(650,() -> {
            System.out.println("IFN_INDUSTRIAL_HALLS_OK refinery="+ie+" pandora="+ori+" ME=verified");
            test.succeed();
        });
    }

    private static void order(GameTestHelper test, LoomMachine host, WorkshopController hall, int start,
                              Map<AEKey,Long> inputs, AEKey target, Map<AEKey,Long> outputs, boolean manual) {
        var source = IActionSource.ofMachine(host.router());
        test.runAtTickTime(start,() -> {
            var grid = host.mainGrid();
            var panel = host.panel();
            var room = panel.shape() == null ? null : panel.shape().layout().at(hall.getBlockPos());
            test.assertTrue(grid!=null && hall.published()==1,"Unpublished "+hall.kind()+" "+host.status()
                    +" online="+(grid!=null)+" count="+hall.published()+" bound="+(hall.panel()==panel)
                    +" room="+(room!=null && room.loaded(test.getLevel()))+" pattern="+hall.inspect(1));
            var store = grid.getStorageService().getInventory();
            inputs.forEach((key,n) -> test.assertTrue(store.insert(key,5*n,Actionable.MODULATE,source)==5*n,"Insert "+key));
            try {
                var plan = LoomPlanner.begin(test.getLevel(),grid,source,target,5*outputs.get(target));
                test.runAfterDelay(55,() -> {
                    test.assertTrue(plan.result().isDone(),"Plan stalled "+hall.kind());
                    try {
                        var job = plan.result().get();
                        test.assertTrue(!job.simulation(),"Missing ingredients "+hall.kind());
                        var submitted = grid.getCraftingService().submitJob(job,null,null,false,source);
                        test.assertTrue(submitted.successful(),"Submit "+hall.kind()+" "+submitted.errorCode());
                    } catch (InterruptedException | java.util.concurrent.ExecutionException e) { throw new IllegalStateException(e); }
                });
            } catch (IOException e) { throw new IllegalStateException(e); }
        });
        if (manual) test.runAtTickTime(start+90,() -> {
            var bridge = host.router().loom().workshops();
            int pid = 91;
            var id = bridge.next(pid);
            test.assertTrue(!id.isEmpty() && bridge.read(pid,id,"size").equals("2"),"Missing refinery ticket "+hall.inspect(1));
            var solution = new StringJoiner(",");
            for (int i=0; i<2; i++) {
                test.assertTrue(bridge.read(pid,id,"hard"+i).equals("1") && bridge.read(pid,id,"unit"+i).equals("mB"),
                        "Fluid must be exact");
                solution.add(bridge.read(pid,id,"target"+i)+",0,0,0");
            }
            test.assertTrue(bridge.commit(pid,id,"0,0,0,0,0,0,0,0").equals("ERR_CONSERVATION_VIOLATION")
                    && bridge.commit(pid,id,solution.toString()).equals("OK"),"Refinery solution");
        });
        test.runAtTickTime(start+205,() -> {
            var stocks = host.mainGrid().getStorageService().getCachedInventory();
            test.assertTrue(hall.inspect(1).status().equals("accepted"),"Solver status "+hall.inspect(1));
            inputs.forEach((key,n) -> test.assertTrue(stocks.get(key)==0,"Unspent "+key));
            outputs.forEach((key,n) -> test.assertTrue(stocks.get(key)==5*n,"Delivery "+key+" got "+stocks.get(key)));
        });
    }
}
