package com.covalent.ifn.sequence;

import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.workshop.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;

public final class AssemblyService {
    private final WorkshopController host;
    private final List<ItemStack> prefix = new ArrayList<>();
    private final List<Integer> ports = new ArrayList<>();
    private long copies, partial, left;
    private int delay, outputFace;
    private ItemStack output = ItemStack.EMPTY;

    public AssemblyService(WorkshopController host) { this.host=host; }
    public int parallel() {
        var panel=host.panel();
        if (panel==null) return 0;
        var room=panel.shape().layout().at(host.getBlockPos());
        long n=2;
        for (var corner : List.of(room.min().offset(1,2,1),room.max().offset(-1,0,-1).atY(room.min().getY()+2)).stream().distinct().toList()) {
            for (int y=0;y<3 && y+2<room.height();y++)
                if (host.getLevel().getBlockState(corner.above(y)).is(IfnBlocks.PARALLEL_MODULE.get()))
                    n=Math.min(Integer.MAX_VALUE,n*64);
        }
        return (int)n;
    }
    public String status() {
        return "128 ports   ×"+parallel()+"\nStep "+prefix.size()+"   batch "+copies+"\nDelay "+delay+"   output "+left+" @"+outputFace;
    }
    private boolean matches(SequenceRecipes.Assembly r) {
        if (r.tier().lightning() || r.steps().size()<prefix.size()) return false;
        for (int i=0;i<prefix.size();i++) {
            var s=r.steps().get(i);
            if (s.face()!=ports.get(i) || !prefix.get(i).is(s.item()) || prefix.get(i).getCount()!=s.count()) return false;
        }
        return true;
    }
    public ItemStack put(int face,ItemStack stack,long remaining,boolean simulate) throws IOException {
        if (face<1 || face>128 || stack.isEmpty() || remaining<=0 || !ItemStack.isSameItemSameComponents(stack,stack.getItem().getDefaultInstance()))
            throw new IOException("E_SEQUENCE_INPUT");
        if (delay>0 || left>0) return stack;
        if (partial>0 && (!partialItem.is(stack.getItem()) || partialFace!=face)) throw new IOException("E_SEQUENCE_STEP");
        int step=prefix.size();
        for (var holder : SequenceRecipes.available(host.getLevel().getRecipeManager())) {
            var recipe=holder.value();
            if (!matches(recipe) || recipe.steps().size()<=step) continue;
            var input=recipe.steps().get(step);
            if (input.face()!=face || !stack.is(input.item())) continue;
            long batch=copies==0 ? remaining/input.count() : copies;
            if (batch<1 || batch>parallel() || remaining!=batch*input.count()-partial) continue;
            int moved=(int)Math.min(stack.getCount(),remaining);
            if (!simulate) {
                copies=batch;
                partial+=moved;
                if (partial==batch*input.count()) {
                    partial=0;
                    prefix.add(new ItemStack(input.item(),input.count()));
                    ports.add(face);
                    delay=recipe.steps().size()==prefix.size()?12:4;
                    host.getLevel().blockEvent(host.getBlockPos(),host.getBlockState().getBlock(),87,face);
                }
                partialFace=face; partialItem=stack.copyWithCount(1);
                host.setChanged();
            }
            return stack.copyWithCount(stack.getCount()-moved);
        }
        throw new IOException("E_SEQUENCE_STEP");
    }
    private int partialFace;
    private ItemStack partialItem=ItemStack.EMPTY;
    public boolean busy() { return delay>0; }
    public void tick() {
        if (delay<=0 || copies>parallel() || !host.panel().power().consume(8+copies/4096)) return;
        host.setChanged();
        if (--delay!=0) return;
        for (var holder : SequenceRecipes.available(host.getLevel().getRecipeManager())) {
            var recipe=holder.value();
            if (recipe.steps().size()!=prefix.size() || !matches(recipe)) continue;
            output=recipe.getResultItem(host.getLevel().registryAccess());
            outputFace=recipe.output().face();
            left=copies*output.getCount();
            ServiceNode.capture(host,prefix,output,"sequence",copies);
            prefix.clear(); ports.clear(); copies=0;
            return;
        }
    }
    public int available(int face) { return face==outputFace?(int)Math.min(Integer.MAX_VALUE,left):0; }
    public ItemStack take(int face,Item item,int count,boolean simulate) {
        if (count<=0 || !output.is(item) || available(face)==0) return ItemStack.EMPTY;
        var result=output.copyWithCount(Math.min(count,available(face)));
        if (!simulate) {
            left-=result.getCount();
            if (left==0) output=ItemStack.EMPTY;
            host.setChanged();
        }
        return result;
    }
    public boolean motion(int face) { return host.service().pulse(face); }
    public void drops(List<ItemStack> drops) {
        for (var stack : prefix) ServiceNode.drop(drops,stack,stack.getCount()*copies);
        ServiceNode.drop(drops,partialItem,partial);
        ServiceNode.drop(drops,output,left);
    }
    public void clear() {
        prefix.clear(); ports.clear(); copies=partial=left=delay=outputFace=0;
        output=partialItem=ItemStack.EMPTY;
    }
    public CompoundTag save(HolderLookup.Provider registry) {
        var tag=new CompoundTag();
        tag.putInt("partialFace",partialFace); tag.putLong("batch",copies); tag.putLong("partial",partial); tag.putLong("left",left);
        tag.putInt("delay",delay); tag.putInt("face",outputFace);
        tag.put("out",output.saveOptional(registry)); tag.put("input",partialItem.saveOptional(registry));
        tag.putIntArray("ports",ports);
        for (int i=0;i<prefix.size();i++) tag.put("step"+i,prefix.get(i).save(registry));
        return tag;
    }
    public void load(CompoundTag tag,HolderLookup.Provider registry) {
        clear();
        partialFace=tag.getInt("partialFace"); copies=tag.getLong("batch"); partial=tag.getLong("partial"); left=tag.getLong("left");
        delay=tag.getInt("delay"); outputFace=tag.getInt("face");
        output=ItemStack.parseOptional(registry,tag.getCompound("out"));
        partialItem=ItemStack.parseOptional(registry,tag.getCompound("input"));
        for (int face : tag.getIntArray("ports")) {
            prefix.add(ItemStack.parseOptional(registry,tag.getCompound("step"+ports.size())));
            ports.add(face);
        }
    }
}
