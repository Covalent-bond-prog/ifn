package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.blockentity.storage.DriveBlockEntity;
import com.covalent.ifn.sequence.SequenceBlock.Kind;
import com.covalent.ifn.sequence.SequenceMachine;
import com.covalent.ifn.sequence.SequenceRecipes;
import java.util.ArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;

final class LightningChecks {
    private static ItemStack item(String name) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("ae2lt:" + name)).orElseThrow().getDefaultInstance();
    }
    private static AEKey bolt(String name) throws Exception {
        var tier = Class.forName("com.moakiee.ae2lt.api.lightning.LightningTier");
        return (AEKey)Class.forName("com.moakiee.ae2lt.api.lightning.LightningApi")
                .getMethod("keyOf",tier).invoke(null,tier.getField(name).get(null));
    }
    private static void supply(MEStorage grid, AEKey key, long amount) {
        if (grid.insert(key, amount, Actionable.MODULATE, IActionSource.empty()) != amount)
            throw new AssertionError("Could not store " + amount + " " + key);
    }
    private static long stored(MEStorage grid, AEKey key) {
        return grid.extract(key, 100000, Actionable.SIMULATE, IActionSource.empty());
    }
    private static void feed(SequenceMachine machine, int face, ItemStack stack, int count) {
        int left = count;
        while (left > 0) {
            var part = stack.copyWithCount(Math.min(stack.getMaxStackSize(), left));
            if (!machine.insertStep(face, part, left, true).isEmpty() || !machine.insertStep(face, part, left, false).isEmpty())
                throw new AssertionError("Refused " + part + " on face " + face + " due=" + machine.lightningDue());
            left -= part.getCount();
        }
    }
    private static int collect(SequenceMachine machine, ItemStack target) {
        int n = machine.available(36);
        if (n <= 0 || machine.available(35) != 0 || !machine.extract(35,64,false).isEmpty())
            throw new AssertionError("Missing product or wrong face");
        int taken = 0;
        while (taken < n) {
            var stack = machine.extract(36, 1000, false);
            if (!stack.is(target.getItem()) || stack.getCount() > stack.getMaxStackSize()) throw new AssertionError("Illegal stack");
            taken += stack.getCount();
        }
        if (taken != n || machine.available() != 0) throw new AssertionError("Output accounting");
        return taken;
    }
    static void station(GameTestHelper test, SequenceMachine station, DriveBlockEntity drive, SequenceMachine core) throws Exception {
        var level = test.getLevel();
        var high = bolt("HIGH_VOLTAGE");
        var extreme = bolt("EXTREME_HIGH_VOLTAGE");
        var grid = drive.getMainNode().getGrid().getStorageService().getInventory();
        drive.getInternalInventory().setItemDirect(0, item("bulk_lightning_storage_component"));
        var raw = item("unoverloaded_circuit_board");
        var dust = item("overload_crystal_dust");
        var board = item("overload_circuit_board");
        var collapse = item("lightning_collapse_matrix");
        var recipes = SequenceRecipes.available(level.getRecipeManager());
        var special = recipes.stream().map(h -> h.value()).filter(r -> r.tier() == Kind.LIGHTNING).toList();
        test.assertTrue(special.size()==4 && special.stream().allMatch(r -> r.supports(Kind.OVERLOAD)
                && r.supports(Kind.LIGHTNING) && !r.supports(Kind.FLUIX) && !r.supports(Kind.UNIVERSAL)), "Recipe scope");
        var root = recipes.stream().map(h -> h.value()).filter(r -> r.tier()==Kind.OVERLOAD).findFirst().orElseThrow();
        var first = root.steps().getFirst();
        test.assertTrue(!root.supports(Kind.LIGHTNING) && !station.insert(first.face(),new ItemStack(first.item()),false).isEmpty()
                && station.available() == 0 && station.collapseSlot() == null, "Matrix-only recipe used by hall");
        for (var pos : core.structure()) test.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,null)==null,"FE capability");
        test.assertTrue(core.receiveEnergy(65536,false)==0 && station.receiveEnergy(65536,false)==0
                && core.parallelLimit()==16 && station.parallelLimit()==16, "Wrong power or base limit");
        supply(grid,extreme,5);
        feed(core,1,raw,1);
        test.assertTrue(core.working() && core.lightningDue()==1 && stored(grid,extreme)==5
                && !core.insert(9,dust,false).isEmpty() && !core.collapseSlot().isItemValid(0,collapse), "Wrong tier or unpaid step lost");
        var suspended = new SequenceMachine(core.getBlockPos(),core.getBlockState());
        suspended.loadWithComponents(core.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
        test.assertTrue(suspended.working() && suspended.lightningDue()==1 && !suspended.finalPulse(), "Lost unpaid feed on reload");
        supply(grid,high,2);
        core.tick();
        test.assertTrue(!core.working() && stored(grid,high)==1 && core.insert(9,dust,true).isEmpty()
                && stored(grid,high)==1, "Simulation drew lightning");
        feed(core,9,dust,1);
        test.assertTrue(core.finalPulse() && core.lightningDue()==3 && core.remainingTicks()==0, "Final press price");
        supply(grid,high,2);
        core.tick();
        test.assertTrue(core.available()==0 && stored(grid,high)==2,"Premature press");
        suspended.loadWithComponents(core.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
        test.assertTrue(suspended.finalPulse() && suspended.lightningDue()==3 && suspended.available()==0, "Lost unpaid press on reload");
        supply(grid,high,1);
        core.tick();
        test.assertTrue(collect(core,board)==2 && stored(grid,high)==0,"High voltage settlement");
        test.assertTrue(!core.collapseSlot().isItemValid(0,dust) && core.collapseSlot().addItems(collapse.copy()).isEmpty()
                && core.parallelLimit()==320 && core.collapseSlot().getSlotLimit(0)==1, "Collapse slot");
        feed(core,1,raw,320);
        test.assertTrue(stored(grid,extreme)==4 && core.collapseSlot().extractItem(0,1,false).isEmpty(),"Upgrade lock");
        feed(core,9,dust,320);
        var restored = new SequenceMachine(core.getBlockPos(),core.getBlockState());
        restored.loadWithComponents(core.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
        var drops = new ArrayList<ItemStack>();
        restored.addAdditionalDrops(level,core.getBlockPos(),drops);
        test.assertTrue(restored.collapsed() && restored.available()==640 && restored.displayedBatch()==320
                && drops.stream().filter(s->s.is(board.getItem())).mapToInt(ItemStack::getCount).sum()==640
                && drops.stream().filter(s->s.is(collapse.getItem())).count()==1,"Reload or break lost products");
        test.assertTrue(collect(core,board)==640 && stored(grid,extreme)==0
                && core.collapseSlot().extractItem(0,1,false).is(collapse.getItem()),"Collapsed payout");
        int price = 0;
        for (var recipe : special) {
            int bolts = recipe.steps().size() + 3;
            supply(grid,high,bolts);
            for (var step : recipe.steps()) feed(core,step.face(),new ItemStack(step.item()),step.count());
            test.assertTrue(collect(core,new ItemStack(recipe.output().item()))==recipe.output().count()
                    && stored(grid,high)==0,"Special recipe " + recipe.output());
            price += bolts;
        }
        int trials = 64;
        supply(grid,high,10L*trials);
        int doubled = 0;
        for (int n=0; n<trials; n++) {
            feed(station,1,raw,16);
            test.assertTrue(stored(grid,high)==10L*(trials-n)-2,"Hall input price");
            feed(station,9,dust,16);
            int amount = collect(station,board);
            test.assertTrue(amount>=32 && amount<=64 && amount%2==0 && stored(grid,high)==10L*(trials-n-1), "Hall charge / yield");
            doubled += amount/2-16;
        }
        test.assertTrue(doubled>155 && doubled<360,"Unexpected double rolls " + doubled);
        var parts = java.util.List.copyOf(core.structure());
        var center = core.getBlockPos();
        test.assertTrue(parts.size()==27 && core.collapseSlot().addItems(collapse.copy()).isEmpty(), "Root test setup");
        int roots = 65;
        supply(grid, extreme, root.steps().size()+3);
        var rule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
        boolean previous = rule.get();
        try {
            rule.set(true, level.getServer());
            for (var step : root.steps()) feed(core,step.face(),new ItemStack(step.item()),step.count()*roots);
        } finally {
            rule.set(previous, level.getServer());
        }
        var items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(center).inflate(3)).stream().map(e -> e.getItem()).toList();
        int payout = items.stream().filter(i -> i.is(root.output().item())).mapToInt(ItemStack::getCount).sum();
        int returned = items.stream().filter(i -> i.is(collapse.getItem())).mapToInt(ItemStack::getCount).sum();
        test.assertTrue(parts.stream().allMatch(level::isEmptyBlock) && stored(grid,extreme)==0
                && items.stream().allMatch(i -> i.getCount() <= i.getMaxStackSize())
                && payout==roots && returned==1,"Matrix destruction, roots="+payout+" returned="+returned);
        System.out.println("IFN_MATRIX_DESTRUCTION_OK parts=27 roots="+payout+" collapse="+returned);
        System.out.println("IFN_LIGHTNING_OK matrix=320x outputs=640 recipes="+special.size()+" hv="+price
                +" station=1024 doubles="+doubled+" no_fe=true");
    }
}
