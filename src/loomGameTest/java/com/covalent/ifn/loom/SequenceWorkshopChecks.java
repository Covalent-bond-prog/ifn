package com.covalent.ifn.loom;

import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.sequence.SequenceRecipes;
import com.covalent.ifn.workshop.WorkshopController;
import java.io.IOException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class SequenceWorkshopChecks {
    static void run(GameTestHelper test,WorkshopController pool,Runnable refresh) throws IOException {
        var service=pool.assemblyService();
        var level=test.getLevel();
        var registry=level.registryAccess();
        var item=IfnItems.IGK.values().iterator().next().get();
        var recipe=SequenceRecipes.available(level.getRecipeManager()).stream()
                .map(holder->holder.value()).filter(r->r.output().item()==item).findFirst().orElseThrow();
        test.assertTrue(service.parallel()==2 && !recipe.supports(recipe.tier()),"Assembly-only IGK");
        try { service.put(129,new ItemStack(Items.STONE),1,false); test.fail("Invalid port"); }
        catch (IOException ex) { test.assertTrue(ex.getMessage().equals("E_SEQUENCE_INPUT"),"Port rejection"); }
        for (var step:recipe.steps()) {
            int n=step.count()*2;
            var before=service.save(registry);
            service.put(step.face(),new ItemStack(step.item()),n,true);
            test.assertTrue(before.equals(service.save(registry)),"Simulation mutated batch");
            test.assertTrue(service.put(step.face(),new ItemStack(step.item()),n,false).isEmpty(),"First part");
            var saved=service.save(registry);
            service.clear();
            service.load(saved,registry);
            test.assertTrue(service.put(step.face(),new ItemStack(step.item(),n-1),n-1,false).isEmpty(),"Restored partial step");
            for (int tick=0;tick<16;tick++) service.tick();
            test.assertTrue(!service.busy(),"Pending step");
        }
        test.assertTrue(service.available(127)==0 && service.available(128)==2,"Delivery port");
        test.assertTrue(service.take(128,item,1,true).getCount()==1 && service.take(128,item,2,false).getCount()==2
                && service.take(128,item,1,false).isEmpty(),"Deliver each item once");
        refresh.run();
    }
}
