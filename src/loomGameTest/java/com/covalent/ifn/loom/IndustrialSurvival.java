package com.covalent.ifn.loom;

import appeng.api.config.*;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.IOrientationStrategy;
import appeng.api.stacks.*;
import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import appeng.blockentity.misc.InscriberBlockEntity;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.api.energy.IEnergyConversionHelper;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import appeng.blockentity.misc.VibrationChamberBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.*;
import appeng.recipes.handlers.InscriberRecipe;
import com.covalent.ifn.block.*;
import com.covalent.ifn.builder.WorkshopPlan;
import com.covalent.ifn.factory.*;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.sequence.*;
import com.covalent.ifn.storage.FactoryVolumes;
import com.covalent.ifn.workshop.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.*;
import static com.covalent.ifn.registry.IfnBlocks.*;

@GameTestHolder("ifn")
@PrefixGameTestTemplate(false)
public final class IndustrialSurvival {
    private final ServerLevel world;
    private final BlockPos root;
    private final GameTestHelper test;
    private final Map<Item,Integer> inventory=new HashMap<>(), made=new HashMap<>(), supplied=new HashMap<>();
    private final Map<Item,RecipeHolder<CraftingRecipe>> recipes=new HashMap<>();
    private final Map<Item,SequenceRecipes.Assembly> steps=new HashMap<>();
    private final Map<Item,InscriberRecipe> press=new HashMap<>();
    private final Map<SequenceBlock.Kind,SequenceMachine> stations=new EnumMap<>(SequenceBlock.Kind.class);
    private final Set<Item> path=new LinkedHashSet<>();
    private VibrationChamberBlockEntity generator;
    private LoomMachine machine;
    private long fe, operations;
    private final Map<String,WorkshopController> halls=new HashMap<>();
    private final List<MolecularAssemblerBlockEntity> assemblers=new ArrayList<>();
    private static final List<String> SUIT=List.of("helmet","bodyarmor","pants","boots");
    private static final Set<String> RAW=Set.of("ae2:charged_certus_quartz_crystal","ae2:certus_quartz_crystal","ae2:fluix_crystal","ae2:sky_stone_block",
            "ae2:sky_dust","ae2:certus_quartz_dust","ae2:fluix_dust","ae2:silicon","ae2:ender_dust",
            "mekanism:hdpe_sheet","mekanism:pellet_polonium","mekanism:dust_lithium","mekanism:ingot_osmium",
            "mekanism:ingot_steel","mekanism:alloy_infused","mekanism:alloy_reinforced","mekanism:alloy_atomic",
            "mekanism:basic_control_circuit","mekanism:dust_osmium");
    private static String id(Item i) {return BuiltInRegistries.ITEM.getKey(i).toString();}
    private static Item item(String id) {return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(()->new AssertionError(id));}
    private static void check(boolean ok,String message) { if (!ok) throw new IllegalStateException(message); }
    private IndustrialSurvival(GameTestHelper test) {
        this.test=test; world=test.getLevel(); root=test.absolutePos(new BlockPos(5,2,5));
        var rm=world.getRecipeManager();
        for (var h:rm.getAllRecipesFor(RecipeType.CRAFTING)) {
            var out=h.value().getResultItem(world.registryAccess());
            if (out.isEmpty() || h.value().isSpecial() || h.id().getPath().matches(".*(_clean|_alt|_from_.*|recolor.*|disassembly.*)")) continue;
            recipes.merge(out.getItem(),h,(a,b)->a.value().getIngredients().size()>=b.value().getIngredients().size()?a:b);
        }
        for (var h:SequenceRecipes.available(rm)) if (!h.value().tier().lightning()) steps.put(h.value().output().item(),h.value());
        for (var h:rm.getAllRecipesFor(appeng.recipes.AERecipeTypes.INSCRIBER)) press.put(h.value().getResultItem().getItem(),h.value());
    }
    private ItemStack choose(Ingredient ing) {
        if (ing.isEmpty()) return ItemStack.EMPTY;
        return Arrays.stream(ing.getItems()).min(Comparator.comparingInt(s->{
            var key=id(s.getItem());
            if (key.equals("minecraft:oak_planks") || key.equals("minecraft:glass") || key.equals("minecraft:iron_ingot")
                    || key.equals("minecraft:quartz") || key.equals("ae2:certus_quartz_crystal") || key.equals("minecraft:white_wool")) return 0;
            if (RAW.contains(key)) return 1;
            return key.startsWith("minecraft:")?2:3;
        })).orElseThrow().copyWithCount(1);
    }
    private void need(Item i,int amount) {
        int missing=amount-inventory.getOrDefault(i,0);
        if (missing>0) {
            String name=id(i);
            check(!name.contains("creative") && !name.contains("mekasuit"),"Forbidden supply "+name);
            check(path.add(i),"Cycle "+path+" -> "+name);
            int produced;
            try {
                if (RAW.contains(name) || name.endsWith("_press") || name.startsWith("minecraft:") && (!name.startsWith("minecraft:netherite_") || name.endsWith("smithing_template") || i==Items.NETHERITE_INGOT) && !Set.of("minecraft:blast_furnace","minecraft:smoker","minecraft:diamond_helmet","minecraft:diamond_chestplate","minecraft:diamond_leggings","minecraft:diamond_boots","minecraft:piston","minecraft:crafting_table","minecraft:furnace","minecraft:chest","minecraft:hopper","minecraft:iron_bars","minecraft:copper_block","minecraft:glass_pane","minecraft:iron_block","minecraft:quartz_block","minecraft:redstone_block","minecraft:coal_block").contains(name)) {
                    supplied.merge(i,missing,Integer::sum); produced=missing;
                } else if (name.startsWith("minecraft:netherite_") && !name.endsWith("smithing_template") && i!=Items.NETHERITE_INGOT) {
                    var base=item(name.replace("netherite_","diamond_"));
                    need(base,missing); need(Items.NETHERITE_INGOT,missing); need(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE,missing);
                    var input=new SmithingRecipeInput(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE),new ItemStack(base),new ItemStack(Items.NETHERITE_INGOT));
                    var recipe=world.getRecipeManager().getRecipeFor(RecipeType.SMITHING,input,world).orElseThrow();
                    check(recipe.value().assemble(input,world.registryAccess()).is(i),"Armor upgrade");
                    produced=missing;
                } else if (recipes.containsKey(i)) {
                    var recipe=recipes.get(i).value();
                    var input=recipe.getIngredients().stream().map(this::choose).toList();
                    int w=recipe instanceof ShapedRecipe shaped?shaped.getWidth():Math.min(3,input.size());
                    int h=Math.ceilDiv(input.size(),w);
                    var cells=new ArrayList<>(input);
                    while (cells.size()<w*h) cells.add(ItemStack.EMPTY);
                    var grid=CraftingInput.of(w,h,cells);
                    check(recipe.matches(grid,world),"Grid "+name+" "+cells);
                    var output=recipe.assemble(grid,world.registryAccess());
                    check(output.is(i),"Output "+name);
                    int runs=Math.ceilDiv(missing,output.getCount());
                    var remainders=recipe.getRemainingItems(grid);
                    for (int slot=0;slot<cells.size();slot++) {
                        var in=cells.get(slot); var back=remainders.get(slot);
                        if (!in.isEmpty()) need(in.getItem(),ItemStack.matches(in,back)?1:runs);
                    }
                    for (int slot=0;slot<cells.size();slot++) {
                        var back=remainders.get(slot);
                        if (!back.isEmpty() && back.getComponentsPatch().isEmpty())
                            inventory.merge(back.getItem(),ItemStack.matches(cells.get(slot),back)?1:runs*back.getCount(),Integer::sum);
                    }
                    produced=runs*output.getCount(); operations+=runs;
                } else if (steps.containsKey(i)) {
                    var recipe=steps.get(i);
                    int runs=Math.ceilDiv(missing,recipe.output().count());
                    for (var step:recipe.steps()) need(step.item(),runs*step.count());
                    produced=assemble(recipe,runs); operations+=runs;
                } else if (name.startsWith("ifn:workshop_") && name.endsWith("_light")) {
                    var input=new SingleRecipeInput(new ItemStack(WORKSHOP_LIGHT.get()));
                    check(world.getRecipeManager().getRecipesFor(RecipeType.STONECUTTING,input,world).stream()
                        .anyMatch(h->h.value().assemble(input,world.registryAccess()).is(i)),"Stonecut "+i);
                    need(input.item().getItem(),missing); produced=missing;
                } else if (press.containsKey(i)) {
                    var recipe=press.get(i);
                    int runs=Math.ceilDiv(missing,recipe.getResultItem().getCount());
                    boolean reuse=recipe.getProcessType()==appeng.recipes.handlers.InscriberProcessType.INSCRIBE;
                    need(choose(recipe.getMiddleInput()).getItem(),runs);
                    var borrowed=new ArrayList<Item>();
                    for (var part:List.of(recipe.getTopOptional(),recipe.getBottomOptional())) if (!part.isEmpty()) {
                        var plate=choose(part).getItem();
                        need(plate,reuse?1:runs);
                        if (reuse) borrowed.add(plate);
                    }
                    for (var plate:borrowed) inventory.merge(plate,1,Integer::sum);
                    produced=runs*recipe.getResultItem().getCount(); operations+=runs;
                } else if (name.equals("ae2:smooth_sky_stone_block")) {
                    var input=new SingleRecipeInput(new ItemStack(item("ae2:sky_stone_block")));
                    var recipe=world.getRecipeManager().getRecipeFor(RecipeType.SMELTING,input,world).orElseThrow();
                    check(recipe.value().assemble(input,world.registryAccess()).is(i),"Smelt sky stone");
                    need(input.item().getItem(),missing); need(Items.COAL,Math.ceilDiv(missing,8)); produced=missing;
                } else throw new IllegalStateException("No recipe "+name);
            } catch (RuntimeException e) { throw new IllegalStateException("Making "+name+" "+e.getMessage(),e); }
            path.remove(i); inventory.merge(i,produced,Integer::sum);
            if (!supplied.containsKey(i)) made.merge(i,produced,Integer::sum);
        }
        check(inventory.merge(i,-amount,Integer::sum)>=0,"Inventory "+i);
    }
    private void fuel() {
        var inv=generator.getInternalInventory();
        if (inv.getStackInSlot(0).isEmpty()) {need(Items.COAL,64); inv.setItemDirect(0,new ItemStack(Items.COAL,64));}
        generator.tickingRequest(generator.getMainNode().getNode(),50);
    }
    private void charge(SequenceMachine station) {
        var energy=generator.getMainNode().getGrid().getEnergyService();
        for (int tries=0;tries<512 && station.getEnergyStored()<8192;tries++) {
            fuel();
            double ae=energy.extractAEPower(4096,Actionable.MODULATE,PowerMultiplier.ONE);
            fe+=station.receiveEnergy((int)PowerUnit.AE.convertTo(PowerUnit.FE,ae),false);
        }
        check(station.getEnergyStored()>=8192,"Generator unable to supply "+station.kind());
    }
    private int assemble(SequenceRecipes.Assembly recipe,int runs) {
        var station=stations.get(recipe.tier());
        check(station!=null,"Missing "+recipe.tier());
        int sum=0;
        while (runs>0) {
            int batch=Math.min(runs,station.parallelLimit()); runs-=batch;
            charge(station);
            for (var step:recipe.steps()) {
                int n=step.count()*batch;
                check(station.insertStep(step.face(),new ItemStack(step.item(),n),n,false).isEmpty(),"Rejected step "+step);
                for (int t=0;station.working() && t<500;t++) station.tick();
                check(!station.working(),"Stalled "+step);
            }
            while (station.available()>0) {
                var result=station.extract(recipe.output().face(),64,false);
                check(result.is(recipe.output().item()),"Sequence result "+result+" expected "+recipe.output());
                sum+=result.getCount();
            }
        }
        return sum;
    }
    private void place(BlockPos p,Block b) { need(b.asItem(),1); world.setBlockAndUpdate(p,b.defaultBlockState()); }
    private void start() {
        var cell=root.offset(1,0,-1);
        place(cell,AEBlocks.ENERGY_CELL.block());
        place(cell.north(),AEBlocks.VIBRATION_CHAMBER.block());
        generator=(VibrationChamberBlockEntity)world.getBlockEntity(cell.north());
        fuelLater();
    }
    private void fuelLater() {
        test.runAfterDelay(12,()->{
            for (int i=0;i<120;i++) fuel();
            for (var tier:List.of(SequenceBlock.Kind.BASIC,SequenceBlock.Kind.CERTUS,SequenceBlock.Kind.FLUIX)) {
                var p=root.offset(6+tier.ordinal()*2,0,1);
                place(p,SEQUENCE.get(tier).get());
                var station=(SequenceMachine)world.getBlockEntity(p);
                for (int face=0;face<tier.faces;face++) station.configure(face);
                check(station.ready(),"Unconfigured "+tier); stations.put(tier,station);
            }
            build();
        });
    }
    private void build() {
        System.out.println("IFN_BOOTSTRAP powered sequence FE="+fe);
        var plans=new ArrayList<WorkshopPlan>();
        plans.add(plan("network",5,4)); plans.add(plan("assembly",15,4));
        plans.add(plan("equipment",26,4)); plans.add(plan("process",2,42)); plans.add(plan("craft",38,42));
        var floors=new HashSet<BlockPos>();
        for (var plan:plans) {
            WorkshopPlan.materials(plan.name()).forEach(this::need);
            for (var s:plan.steps()) {
                if (s.pos().getY()==root.getY()-1) floors.add(s.pos());
                world.setBlock(s.pos(),s.state(),18);
                if (s.door()) world.setBlock(s.upper(),s.upperState(),18);
                if (s.state().is(WorkshopPlan.controller(plan.name()))) halls.put(plan.name(),(WorkshopController)world.getBlockEntity(s.pos()));
            }
            System.out.println("IFN_HALL "+plan.name()+" "+plan.steps().size());
        }
        need(FACTORY_FLOOR.get().asItem(),6400-floors.size());
        for (int x=0;x<80;x++) for (int z=0;z<80;z++) {
            var p=root.offset(x,-1,z);
            if (!floors.contains(p)) world.setBlock(p,FACTORY_FLOOR.get().defaultBlockState(),18);
        }
        var network=halls.get("network");
        need(IfnItems.RANGE_CARD.get(),2);
        for (int i=0;i<2;i++) network.getInternalInventory().setItemDirect(i,new ItemStack(IfnItems.RANGE_CARD.get()));
        var parts=List.of(FACTORY_ROUTER_L3,ENERGY_INPUT_HATCH_L6,ENERGY_OUTPUT_HATCH,FACTORY_DHCP,
                FACTORY_CASING,FACTORY_DRIVE,MEMORY_SLOT,FACTORY_CASING,
                FACTORY_CASING,FACTORY_CONTROLLER_PANEL,FACTORY_CONTROLLER_PANEL,FACTORY_CASING,
                FACTORY_CASING,FACTORY_CASING,FACTORY_CASING,FACTORY_CASING);
        var positions=FactoryPattern.parts(root,0);
        for (int i=0;i<parts.size();i++) {
            var state=parts.get(i).get().defaultBlockState(); need(state.getBlock().asItem(),1);
            if (i==5 || i==6) state=IOrientationStrategy.get(state).setFacing(state,Direction.SOUTH);
            world.setBlockAndUpdate(positions.get(i),state);
        }
        FactoryMultiblock.refresh(world,positions.get(9));
        try {
            machine=LoomMachine.at((FactoryRouterBlockEntity)world.getBlockEntity(root));
            var panel=machine.panel();
            System.out.println("IFN_ROOMS "+panel.shape().layout().rooms().stream().map(r->r.type().id()).toList());
            check(panel.shape().layout().rooms().size()==5,"Room count");
            var disk=new ItemStack(IfnItems.FACTORY_DISK_64K.get()); need(disk.getItem(),1);
            var id=FactoryDiskItem.ensureId(disk);
            check(FactoryVolumes.format(FactoryVolumes.image(world.getServer(),id),((FactoryDiskItem)disk.getItem()).capacity()),"Disk");
            machine.drive().getInternalInventory().setItemDirect(0,disk);
            need(IfnItems.MEMORY_CARD_16K.get(),1);
            machine.memorySlot().cardInventory().setItemDirect(0,new ItemStack(IfnItems.MEMORY_CARD_16K.get()));
            var drive=root.north(); place(drive,AEBlocks.DRIVE.block());
            place(drive.west(),ROOT_CONTROLLER_UNIT.get());
            var authority=(RootControllerUnitBlockEntity)world.getBlockEntity(drive.west());
            for (var pos:List.of(drive,root,root.east().north(),generator.getBlockPos())) {
                var be=world.getBlockEntity(pos);
                long mac=com.covalent.ifn.net.NetworkIdentity.mac(be);
                int ip=authority.nextFreeAddress();
                check(authority.lease(mac,ip),"Static lease");
                be.setData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS,
                        new DeviceAddress(ip,authority.prefixLength(),authority.gatewayOf(ip),mac));
            }
            var diskDrive=(DriveBlockEntity)world.getBlockEntity(drive);
            need(AEItems.ITEM_CELL_1K.asItem(),6);
            for (int i=0;i<6;i++) diskDrive.getInternalInventory().setItemDirect(i,AEItems.ITEM_CELL_1K.stack());
            for (int i=0;i<7;i++) {
                var pos=root.offset(4+i*3,0,22);
                place(pos,AEBlocks.MOLECULAR_ASSEMBLER.block());
                place(pos.east(),FACTORY_CABLE.get());
                place(pos.west(),Blocks.CHEST);
                place(pos.above(),AEBlocks.VIBRATION_CHAMBER.block());
                var g=(VibrationChamberBlockEntity)world.getBlockEntity(pos.above());
                need(Items.COAL,32); g.getInternalInventory().setItemDirect(0,new ItemStack(Items.COAL,32));
                assemblers.add((MolecularAssemblerBlockEntity)world.getBlockEntity(pos));
            }
            for (var plan:plans) for (var step:plan.steps()) if (step.state().is(AEBlocks.ENERGY_ACCEPTOR.block())) {
                var pos=step.pos().above();
                place(pos,AEBlocks.VIBRATION_CHAMBER.block());
                var pump=(VibrationChamberBlockEntity)world.getBlockEntity(pos);
                need(Items.COAL,64);
                pump.getInternalInventory().setItemDirect(0,new ItemStack(Items.COAL,64));
            }
            int n=0;
            for (var block:List.of(Blocks.FURNACE,Blocks.BLAST_FURNACE,Blocks.SMOKER,
                    AEBlocks.INSCRIBER.block(),AEBlocks.INSCRIBER.block(),Block.byItem(item("mekanism:crusher")),
                    Block.byItem(item("mekanism:enrichment_chamber")),Block.byItem(item("mekanism:energized_smelter")),AEBlocks.CHARGER.block(),Block.byItem(item("mekanism:basic_crushing_factory")))) {
                var pos=line(n++);
                place(pos,block);
                place(pos.east(),FACTORY_CABLE.get());
                if (block==AEBlocks.INSCRIBER.block() || block==AEBlocks.CHARGER.block()) {
                    place(pos.west(),AEBlocks.ENERGY_CELL.block());
                    place(pos.above(),AEBlocks.VIBRATION_CHAMBER.block());
                    var g=(VibrationChamberBlockEntity)world.getBlockEntity(pos.above());
                    need(Items.COAL,16); g.getInternalInventory().setItemDirect(0,new ItemStack(Items.COAL,16));
                }
            }
            panel.invalidateBus();
            for (int i=0;i<500;i++) fuel();
            System.out.println("IFN_MATERIALS "+supplied+"\nIFN_CRAFTED "+made+" FE="+fe+" runs="+operations);
            test.runAfterDelay(50,this::production);
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }
    private WorkshopPlan plan(String name,int x,int z) {
        return WorkshopPlan.create(name,root.offset(x+WorkshopPlan.width(name)/2-1,0,z-1),Direction.NORTH);
    }
    private String ip(BlockPos p) {
        var bus=machine.panel().bus();
        check(bus.locallyAddressable(p),"No IP at "+p+" "+bus.memberAt(p)+" "+bus.channelsUsed()+"/"+bus.channelLimit());
        return DeviceAddress.text(bus.memberAt(p).address());
    }
    private String call(String hall,String action,String arg) {
        try { return ServiceNode.command(machine,ip(halls.get(hall).getBlockPos()),action,arg); }
        catch (IOException ex) { throw new IllegalStateException(action+" "+ex.getMessage(),ex); }
    }
    private LogicalDevice logicalAssembly(WorkshopController c) {
        try { return LogicalDevice.at(machine,c.getBlockPos()); }
        catch (IOException ex) { throw new IllegalStateException(ex); }
    }
    private UUID operator;
    private void production() {
        try {
            var player=net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(world);
            player.setPos(root.getCenter());
            operator=player.getUUID();
            LoomMachine.recordOwner(world,machine.panel().machine(),operator);
            var password=UUID.randomUUID().toString();
            LoomLogin.set(machine,player,password);
            var menu=new com.covalent.ifn.menu.FactoryLoomShellMenu(com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE,42,player.getInventory(),machine.router());
            java.util.function.Consumer<String> enter=line->{
                menu.receiveClientAction("line",new com.google.gson.Gson().toJson(line));
                menu.broadcastChanges();
                check(!menu.lastCommand.contains(password) && !menu.output.contains(password),"Shell credentials");
            };
            enter.accept("ifn -u root -p "+ip(halls.get("equipment").getBlockPos())+" -tr true");
            check(menu.passwordPrompt,"Missing password prompt "+menu.output);
            test.runAfterDelay(3,()->{
                enter.accept(password);
                check(!menu.passwordPrompt && call("equipment","status","").contains("Collector ON"),"Collection "+menu.output);
            });
            test.runAfterDelay(6,()->enter.accept("collector"));
            test.runAfterDelay(16,()->{
                menu.broadcastChanges();
                check(menu.output.contains("IFN / COLLECTOR"),"Collector screen "+menu.output);
                enter.accept("q"); menu.removed(player);
                System.out.println("IFN_COLLECTOR_TUI_PASS");
                runLine();
            });
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }
    private void runLine() {
        System.out.println("IFN_POWER "+machine.panel().power().status()+" "+machine.status().fault()+" grid="+machine.mainGrid());
        check(machine.status().ready() && machine.mainGrid()!=null,"Power or network");
        var c=halls.get("assembly");
        var service=c.assemblyService();
        check(service.parallel()==2,"Default parallel");
        var room=machine.panel().shape().layout().at(c.getBlockPos());
        for (var p:List.of(room.min().offset(1,2,1),room.max().offset(-1,0,-1).atY(room.min().getY()+2)))
            for (int i=0;i<3;i++) place(p.above(i),PARALLEL_MODULE.get());
        check(service.parallel()==Integer.MAX_VALUE,"Parallel tiers");
        ItemStack previous=ItemStack.EMPTY;
        var logical=logicalAssembly(c);
        check(logical.faces()==128,"Assembly face count");
        for (var supplier:IfnItems.IGK.values()) {
            var recipe=steps.get(supplier.get());
            check(recipe!=null && !recipe.supports(recipe.tier()),"IGK bypass");
            for (var s:recipe.steps()) {
                if (!previous.isEmpty() && previous.is(s.item())) previous=ItemStack.EMPTY;
                else need(s.item(),s.count());
                try { check(logical.insertStep(s.face(),new ItemStack(s.item(),s.count()),s.count(),false).isEmpty(),"Port rejected"); }
                catch (IOException e) { throw new IllegalStateException(e); }
                for (int t=0;t<16;t++) service.tick();
            }
            try { previous=logical.extract(128,supplier.get(),1,false); }
            catch (IOException ex) { throw new IllegalStateException(ex); }
            check(previous.is(supplier.get()),"No IGK "+supplier.get());
        }
        var equipment=halls.get("equipment");
        System.out.println("IFN_AFTER "+machine.panel().shape().layout().rooms().stream().map(r->r.type().id()).toList());
        var rack=machine.panel().shape().layout().at(equipment.getBlockPos()).devices().stream()
                .map(world::getBlockEntity).filter(RackBlockEntity.class::isInstance).map(RackBlockEntity.class::cast).findFirst().orElseThrow();
        check(rack.mount(0,previous)==0,"Rack mount");
        call("equipment","data","/samples");
        System.out.println("IFN_START "+call("equipment","hosts",""));
        for (int index=0;index<assemblers.size();index++) {
            var assembler=assemblers.get(index);
            call("equipment","watch",ip(assembler.getBlockPos()));
            var cells=grid(index);
            for (var s:cells) if (!s.isEmpty()) need(s.is(Items.WRITTEN_BOOK)?Items.WRITABLE_BOOK:s.getItem(),1);
            var input=CraftingInput.ofPositioned(3,3,List.of(cells)).input();
            var recipe=world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,world).orElseThrow();
            var result=recipe.value().assemble(input,world.registryAccess());
            check(result.is(target(index)),"Training output "+result);
            need(AEItems.BLANK_PATTERN.asItem(),1);
            var pattern=PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeCraftingPattern(recipe,cells,result,false,false),world);
            var table=new KeyCounter[pattern.getInputs().length];
            for (int j=0;j<table.length;j++) {
                var in=pattern.getInputs()[j]; var type=in.getPossibleInputs()[0];
                table[j]=new KeyCounter(); table[j].add(type.what(),in.getMultiplier()*type.amount());
            }
            check(assembler.pushPattern(pattern,table,Direction.WEST),"Training rejected");
        }
        for (int i=0;i<10;i++) call("equipment","watch",ip(line(i)));
        for (int i=0;i<3;i++) {
            var oven=(net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity)world.getBlockEntity(line(i));
            var ingredient=List.of(Items.SAND,Items.RAW_IRON,Items.BEEF).get(i);
            need(ingredient,1); need(Items.COAL,1);
            oven.setItem(0,new ItemStack(ingredient)); oven.setItem(1,new ItemStack(Items.COAL));
        }
        fillPress(3,AEItems.LOGIC_PROCESSOR_PRESS.stack(),ItemStack.EMPTY,new ItemStack(Items.GOLD_INGOT));
        fillPress(4,AEItems.LOGIC_PROCESSOR_PRINT.stack(),AEItems.SILICON_PRINT.stack(),new ItemStack(Items.REDSTONE));
        feedMek(5,Items.COBBLESTONE);
        feedMek(6,Items.MOSSY_COBBLESTONE);
        feedMek(7,Items.CLAY_BALL);
        feedMek(9,Items.GRAVEL);
        var charger=(appeng.blockentity.misc.ChargerBlockEntity)world.getBlockEntity(line(8));
        need(AEItems.CERTUS_QUARTZ_CRYSTAL.asItem(),1);
        check(charger.getInternalInventory().insertItem(0,AEItems.CERTUS_QUARTZ_CRYSTAL.stack(),false).isEmpty(),"Charger slot");
        test.runAfterDelay(340,this::training);
    }
    private BlockPos line(int i) { return root.offset(3+i%4*4,0,25+i/4*4); }
    private void fillPress(int index,ItemStack... slots) {
        var inv=((InscriberBlockEntity)world.getBlockEntity(line(index))).getInternalInventory();
        for (int i=0;i<slots.length;i++) if (!slots[i].isEmpty()) {
            need(slots[i].getItem(),1); check(inv.insertItem(i,slots[i],false).isEmpty(),"Press slot "+i);
        }
    }
    private void feedMek(int index,Item input) {
        var pos=line(index);
        var device=(TileEntityMekanism)world.getBlockEntity(pos);
        var energy=device.getEnergyContainers(null).getFirst();
        var conversion=IEnergyConversionHelper.INSTANCE.feConversion();
        int transferred=0;
        for (int i=0;i<64 && transferred<24000;i++) {
            fuel();
            var source=generator.getMainNode().getGrid().getEnergyService();
            double ae=source.extractAEPower(2048,Actionable.MODULATE,PowerMultiplier.ONE);
            long joules=conversion.convertFrom((long)PowerUnit.AE.convertTo(PowerUnit.FE,ae));
            transferred+=conversion.convertToAsInt(joules-energy.insert(joules,Action.EXECUTE,AutomationType.INTERNAL));
        }
        fe+=transferred;
        check(transferred>0,"Mek power");
        var slots=device.getInventorySlots(null);
        var targets=index==9 ? slots.stream().filter(mekanism.common.inventory.slot.FactoryInputInventorySlot.class::isInstance).toList():slots.subList(0,1);
        check(targets.size()==(index==9?3:1),"Mek process count "+targets);
        for (var slot:targets) {
            need(input,1);
            check(slot.insertItem(new ItemStack(input),Action.EXECUTE,AutomationType.MANUAL).isEmpty(),"No Mek input "+input);
        }
    }
    private Item target(int i) { return i==6 ? Items.WRITTEN_BOOK : i==5 ? Items.CAKE : i==4 ? Items.DIAMOND_BLOCK:item("mekanism:mekasuit_"+SUIT.get(i)); }
    private ItemStack[] grid(int i) {
        var cells=new ItemStack[9];
        if (i==6) {
            Arrays.fill(cells,ItemStack.EMPTY);
            cells[4]=new ItemStack(Items.WRITTEN_BOOK);
            cells[4].set(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT,
                    new net.minecraft.world.item.component.WrittenBookContent(net.minecraft.server.network.Filterable.passThrough("IFN"),"Workshop",0,List.of(),true));
            cells[5]=new ItemStack(Items.WRITABLE_BOOK);
        }
        else if (i==5) Arrays.setAll(cells,k->new ItemStack(switch(k) {
            case 0,1,2 -> Items.MILK_BUCKET;
            case 3,5 -> Items.SUGAR;
            case 4 -> Items.EGG;
            default -> Items.WHEAT;
        }));
        else if (i==4) Arrays.setAll(cells,k->new ItemStack(Items.DIAMOND));
        else {
            String armor=List.of("helmet","chestplate","leggings","boots").get(i);
            for (int k=0;k<9;k++) cells[k]=new ItemStack(item(switch(k) {
                case 1 -> "mekanism:ultimate_control_circuit";
                case 4 -> "minecraft:netherite_"+armor;
                case 6,8 -> "mekanism:pellet_polonium";
                case 7 -> "mekanism:basic_induction_cell";
                default -> "mekanism:hdpe_sheet";
            }));
        }
        return cells;
    }
    private void training() {
        for (var name:List.of("equipment","process","craft")) {
            var room=machine.panel().shape().layout().at(halls.get(name).getBlockPos());
            var hub=room.devices().stream().map(world::getBlockEntity).filter(com.covalent.ifn.display.DisplayHub.class::isInstance)
                    .map(com.covalent.ifn.display.DisplayHub.class::cast).findFirst().orElseThrow();
            check(hub.online() && hub.granted()==hub.factoryChannels() && hub.frame().type().equals(halls.get(name).kind().name()),"Display "+name);
            System.out.println("IFN_DISPLAY "+name+" "+hub.online()+" "+hub.granted()+"/"+hub.factoryChannels()+" "+hub.frame().type());
        }
        var report=call("equipment","status","");
        System.out.println("IFN_SAMPLES "+report);
        for (var assembler:assemblers) System.out.println("IFN_ASSEMBLER "+assembler.getMainNode().isActive()+" "+world.getBlockEntity(assembler.getBlockPos().west()));
        for (int i=3;i<5;i++) {
            var ins=(InscriberBlockEntity)world.getBlockEntity(line(i));
            System.out.println("IFN_PRESS "+ins.getInternalInventory().getStackInSlot(3)+" "+ins.getTask()+" "+ins.getProcessingTime()+" "+ins.getAECurrentPower()+" "+ins.getMainNode().isActive());
        }
        try {
            var disk=machine.mount("/samples");
            for (var name:disk.volume().list(disk.name())) System.out.println("IFN_EXAMPLE "+disk.volume().read(disk.name()+"/"+name));
            check(disk.volume().list(disk.name()).size()==19,"Missing SNBT samples");
        } catch (IOException e) { throw new IllegalStateException(e); }
        try {
            var path="/home/industrial.ls";
            machine.mount("/").volume().save(path,"""
                    import "std/industrial" as ind;
                    ind.train("%s",32);
                    return 42;
                    """.formatted(ip(halls.get("equipment").getBlockPos())));
            var pid=machine.router().kernel().submit(machine,path,null,operator,()->false);
            awaitK0(pid,0);
        } catch (IOException e) { throw new IllegalStateException(e); }
    }
    private void awaitK0(int pid,int attempt) {
        test.runAfterDelay(20,()->{
            try {
                var status=ScriptJobs.status(machine,Integer.toString(pid),false,operator,true);
                if (status.contains("DONE K0 exit=42")) {
                    System.out.println("IFN_INDUSTRIAL_LS_PASS "+status);
                    test.runAfterDelay(20,this::deploy); return;
                }
                check(attempt<50 && !status.contains("FAIL"),"K0 train "+status);
                for (int t=0;t<40;t++) fuel();
                awaitK0(pid,attempt+1);
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
    }
    private long stock(Item i) {
        long total=0;
        for (var row:machine.mainGrid().getStorageService().getInventory().getAvailableStacks())
            if (row.getKey() instanceof AEItemKey key && key.getItem()==i) total+=row.getLongValue();
        return total;
    }
    private void supply(Item i,int n) {
        need(i,n);
        long accepted=machine.mainGrid().getStorageService().getInventory().insert(AEItemKey.of(i),n,Actionable.MODULATE,IActionSource.ofMachine(machine.router()));
        check(accepted==n,"ME full "+i+" "+accepted+"/"+n);
    }
    private void submit(String hall,Item target,int count) {
        for (int t=0;t<80;t++) fuel();
        call(hall,"submit","{\"target\":\""+id(target)+"\",\"count\":"+count+"}");
    }
    private void expect(String hall,String state) {
        String status=call(hall,"status","");
        System.out.println("IFN_ORDER "+hall+" "+status.replace('\n',' '));
        check(status.contains("   "+state+"\n"),status);
    }
    private void deploy() {
        String endpoint=ip(halls.get("equipment").getBlockPos())+" ";
        String key=call("equipment","deploy","");
        try { call("process","connect",endpoint+"wrong"); throw new AssertionError("Bad key"); }
        catch (IllegalStateException e) { check(e.getMessage().contains("E_API_KEY"),"Key error "+e); }
        for (String hall:List.of("craft","process")) call(hall,"connect",endpoint+key);
        for (int i=0;i<4;i++) check(stock(target(i))==0,"Preexisting suit");
        var eq=halls.get("equipment");
        var rack=machine.panel().shape().layout().at(eq.getBlockPos()).devices().stream().map(world::getBlockEntity)
                .filter(RackBlockEntity.class::isInstance).map(RackBlockEntity.class::cast).filter(r->r.running(0)).findFirst().orElseThrow();
        var card=rack.eject(0);
        try { submit("process",Items.GLASS,16); throw new AssertionError("Offline submission"); }
        catch (IllegalStateException e) { check(e.getMessage().contains("E_SERVICE_OFFLINE"),"Service fault "+e); }
        check(stock(Items.GLASS)==0 && stock(IfnItems.FAILURE_DATA.get())==0,"Fault charged");
        check(rack.mount(0,card)==0,"Remount");
        var saved=eq.saveWithoutMetadata(world.registryAccess());
        eq.loadWithComponents(saved,world.registryAccess());
        call("equipment","hosts","");
        supply(Items.SAND,16); submit("process",Items.GLASS,16);
        test.runAfterDelay(14,()->{
            expect("process","SUCCESS");
            check(stock(Items.GLASS)==16 && stock(Items.SAND)==0,"Smelt");
            supply(AEItems.CERTUS_QUARTZ_CRYSTAL.asItem(),8);
            submit("process",AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED.asItem(),8);
            test.runAfterDelay(16,()->{
                expect("process","SUCCESS");
                check(stock(AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED.asItem())==8,"Charge");
                supply(Items.GRAVEL,8);
                submit("process",Items.SAND,8);
                test.runAfterDelay(16,()->{
                    expect("process","SUCCESS");
                    check(stock(Items.SAND)==8 && stock(Items.GRAVEL)==0,"Crushing factory");
                    verifyLine(0);
                });
            });
        });
    }
    private void verifyLine(int i) {
        var template=AEItems.LOGIC_PROCESSOR_PRESS.asItem();
        var printed=AEItems.LOGIC_PROCESSOR_PRINT.asItem();
        if (i==8) {
            check(stock(template)==1 && stock(printed)==0 && stock(Items.BUCKET)==24 && stock(Items.MILK_BUCKET)==0,"Template or milk loss");
            System.out.println("IFN_RETURN_PASS 1 retained press, 64 processors, 24 empty buckets");
            var original=grid(6)[4];
            need(Items.WRITABLE_BOOK,1);
            var store=machine.mainGrid().getStorageService().getInventory();
            check(store.insert(AEItemKey.of(original),1,Actionable.MODULATE,IActionSource.ofMachine(machine.router()))==1,"Original");
            supply(Items.WRITABLE_BOOK,16);
            submit("craft",Items.WRITTEN_BOOK,16);
            test.runAfterDelay(16,()->{
                expect("craft","SUCCESS");
                check(store.getAvailableStacks().get(AEItemKey.of(original))==1 && stock(Items.WRITTEN_BOOK)==17 && stock(Items.WRITABLE_BOOK)==0,"Original book retained");
                System.out.println("IFN_ORIGINAL_PASS 1 signed original, 16 copies");
                submit("process",printed,64);
                test.runAfterDelay(16,()->{
                    expect("process","WAIT_MATERIAL");
                    check(stock(template)==0,"Missing template reservation");
                    call("process","cancel","");
                    test.runAfterDelay(8,()->{
                        check(stock(template)==1,"Missing template refund");
                        suit(0);
                    });
                });
            });
            return;
        }
        var product=List.of(Items.IRON_INGOT,Items.COOKED_BEEF,Items.GRAVEL,Items.COBBLESTONE,Items.BRICK,
                printed,AEItems.LOGIC_PROCESSOR.asItem(),Items.CAKE).get(i);
        int runs=i==5 || i==6 ? 64 : 8;
        if (i<5) supply(List.of(Items.RAW_IRON,Items.BEEF,Items.COBBLESTONE,Items.MOSSY_COBBLESTONE,Items.CLAY_BALL).get(i),runs);
        if (i==5) { supply(template,1); supply(Items.GOLD_INGOT,runs); }
        if (i==6) { supply(AEItems.SILICON_PRINT.asItem(),runs); supply(Items.REDSTONE,runs); }
        if (i==7) for (var cell:grid(5)) supply(cell.getItem(),runs);
        String hall=i==7?"craft":"process";
        submit(hall,product,runs);
        test.runAfterDelay(16,()->{
            expect(hall,"SUCCESS");
            check(stock(product)==runs,"Wrong amount for "+product);
            if (i==5) check(stock(template)==1 && stock(Items.GOLD_INGOT)==0,"Reused press");
            if (i==6) check(stock(printed)==0 && stock(AEItems.SILICON_PRINT.asItem())==0 && stock(Items.REDSTONE)==0,"Consumed plates");
            verifyLine(i+1);
        });
    }
    private void suit(int index) {
        if (index==4) {
            System.out.println("IFN_MEKASUIT 4/4 "+call("equipment","status",""));
            supply(Items.DIAMOND,123);
            submit("craft",Items.DIAMOND_BLOCK,256);
            test.runAfterDelay(15,this::cancel);
            return;
        }
        for (var s:grid(index)) supply(s.getItem(),1);
        submit("process",target(index),1);
        test.runAfterDelay(12,()->{
            expect("process","SUCCESS");
            check(stock(target(index))==1,"Missing suit "+index);
            for (var s:grid(index)) check(stock(s.getItem())==0,"Unconsumed "+s);
            var input=CraftingInput.of(3,3,List.of(grid(index)));
            var expected=world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,world).orElseThrow().value().assemble(input,world.registryAccess());
            check(machine.mainGrid().getStorageService().getInventory().getAvailableStacks().get(AEItemKey.of(expected))==1,"Suit components");
            suit(index+1);
        });
    }
    private void cancel() {
        expect("craft","WAIT_MATERIAL");
        check(stock(Items.DIAMOND)==0,"No reservation");
        var controller=halls.get("craft");
        var tag=controller.saveWithoutMetadata(world.registryAccess());
        controller.loadWithComponents(tag,world.registryAccess());
        call("craft","cancel","");
        test.runAfterDelay(8,()->{
            expect("craft","CANCELLED");
            check(stock(Items.DIAMOND)==123,"Refund after reload");
            supply(Items.DIAMOND,9*1024-123);
            submit("craft",Items.DIAMOND_BLOCK,1024);
            test.runAfterDelay(40,this::bulk);
        });
    }
    private void bulk() {
        expect("craft","SUCCESS");
        check(stock(Items.DIAMOND)==0 && stock(Items.DIAMOND_BLOCK)==1024,"Bulk conservation");
        supply(Items.EMERALD,9*64); submit("craft",Items.EMERALD_BLOCK,64);
        test.runAfterDelay(16,()->{
            expect("craft","SUCCESS");
            check(stock(Items.EMERALD_BLOCK)==64 && stock(Items.EMERALD)==0,"Zero shot");
            supply(Items.QUARTZ,9*64); submit("process",Items.QUARTZ_BLOCK,64);
            test.runAfterDelay(20,()->{
                expect("process","FAILED");
                check(stock(Items.QUARTZ)==0 && stock(Items.QUARTZ_BLOCK)==0 && stock(IfnItems.STRANGE_PROCESS.get())==1
                        && stock(IfnItems.FAILURE_DATA.get())==1,"Whole batch failure");
                System.out.println("IFN_INDUSTRIAL_PASS "+operations+" operations, FE="+fe+" coal="+supplied.get(Items.COAL));
                if (world.getServer().getPlayerCount()==0) test.succeed();
                else preview();
            });
        });
    }
    static volatile String scene="";
    static volatile boolean photographed;
    private int view;
    private void preview() {
        var player=world.getServer().getPlayerList().getPlayers().getFirst();
        player.closeContainer();
        if (view==7) { test.succeed(); return; }
        var c=halls.get(List.of("equipment","equipment","assembly","assembly","equipment","craft","process").get(view));
        var room=machine.panel().shape().layout().at(c.getBlockPos());
        var pos=switch(view) {
            case 0 -> room.min().offset(16,2,4);
            case 1 -> room.min().offset(16,9,4);
            case 2 -> room.min().offset(2,1,1);
            default -> c.getBlockPos().south();
        };
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        player.connection.teleport(pos.getX()+.5,pos.getY()+.25,pos.getZ()+.5,view==1 ? -25 : 0,view==0?7:0);
        test.runAfterDelay(35,()->{
            if (view>=3) {
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                appeng.menu.MenuOpener.open(WorkshopMenu.TYPE,player,appeng.menu.locator.MenuLocators.forBlockEntity(c));
            }
            photographed=false;
            scene=view<3?List.of("control","racks","line").get(view):c.kind().name();
            awaitFrame();
        });
    }
    private void awaitFrame() {
        test.runAfterDelay(4,()->{
            if (!photographed) { awaitFrame(); return; }
            scene="";
            view++;
            preview();
        });
    }
    @GameTest(template="workshop_lab",batch="industrial_survival",timeoutTicks=4000)
    public static void survival(GameTestHelper test) {
        check(net.neoforged.fml.ModList.get().isLoaded("mekanism"),"Industrial survival requires Mekanism");
        new IndustrialSurvival(test).start();
    }
}
