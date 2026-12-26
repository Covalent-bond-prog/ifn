package com.covalent.ifn.workshop;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

final class IndustrialModel {
    record Example(long time, String operation, List<ItemStack> inputs, List<ItemStack> returns, ItemStack output, long runs) {
        Example(long time,String operation,List<ItemStack> inputs,ItemStack output,long runs) {
            this(time,operation,inputs,Collections.nCopies(inputs.size(),ItemStack.EMPTY),output,runs);
        }
        int retained(int i) {
            var in=inputs.get(i);
            var back=returns.get(i);
            return !in.isEmpty() && ItemStack.isSameItemSameComponents(in,back)
                    ? Math.min(in.getCount(),back.getCount()) : 0;
        }
        long required(int i,long batches) {
            int fixed=retained(i);
            return fixed+(inputs.get(i).getCount()-fixed)*batches;
        }
        Example {
            inputs=inputs.stream().map(ItemStack::copy).toList();
            if (returns.size()!=inputs.size()) throw new IllegalArgumentException("Missing slot returns");
            returns=returns.stream().map(ItemStack::copy).toList();
            output=output.copy();
        }
        String target() { return id(output.getItem()); }
        boolean same(Example other) {
            if (!operation.equals(other.operation) || !ItemStack.matches(output,other.output) || inputs.size()!=other.inputs.size()) return false;
            for (int i=0;i<inputs.size();i++) if (!ItemStack.matches(inputs.get(i),other.inputs.get(i)) || !ItemStack.matches(returns.get(i),other.returns.get(i))) return false;
            return true;
        }
        CompoundTag save(HolderLookup.Provider registry) {
            var tag=new CompoundTag();
            tag.putLong("timestamp",time); tag.putString("operation",operation); tag.putLong("runs",runs);
            tag.put("output",output.save(registry));
            var in=new ListTag();
            for (var s : inputs) in.add(s.saveOptional(registry));
            tag.put("inputs",in);
            var back=new ListTag();
            int[] consumed=new int[inputs.size()];
            for (int i=0;i<inputs.size();i++) {
                back.add(returns.get(i).saveOptional(registry));
                consumed[i]=inputs.get(i).getCount()-retained(i);
            }
            tag.put("returns",back);
            tag.putIntArray("consumed",consumed);
            return tag;
        }
        static Example read(CompoundTag tag, HolderLookup.Provider registry) {
            var in=new ArrayList<ItemStack>();
            for (var s : tag.getList("inputs",Tag.TAG_COMPOUND)) in.add(ItemStack.parseOptional(registry,(CompoundTag)s));
            var back=new ArrayList<ItemStack>();
            for (var s : tag.getList("returns",Tag.TAG_COMPOUND)) back.add(ItemStack.parseOptional(registry,(CompoundTag)s));
            if (back.size()!=in.size()) back=new ArrayList<>(Collections.nCopies(in.size(),ItemStack.EMPTY));
            return new Example(tag.getLong("timestamp"),tag.getString("operation"),in,back,
                    ItemStack.parseOptional(registry,tag.getCompound("output")),tag.getLong("runs"));
        }
    }

    private static String id(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }
    final List<Example> samples=new ArrayList<>();
    private final List<Example> classes=new ArrayList<>();
    private final List<Double> weights=new ArrayList<>();
    int epochs, cursor, remaining, size;
    double loss, epochError;
    long success, failures;
    void record(Example e) {
        if (samples.size()==256) {
            if (remaining>0) return;
            samples.removeFirst();
        }
        samples.add(e);
    }
    void train(int rounds) {
        size=samples.size();
        epochs=cursor=0; remaining=rounds; loss=epochError=0;
        classes.clear(); weights.clear();
    }
    void advance(int budget) {
        for (int n=0;n<budget && remaining>0 && size>0;n++) {
            var sample=samples.get(cursor++);
            if (!sample.operation.equals("sequence")) {
                int label=-1;
                for (int i=0;i<classes.size();i++) if (sample.same(classes.get(i))) { label=i; break; }
                if (label<0) { label=classes.size(); classes.add(sample); weights.add(0.0); }
                for (int i=0;i<classes.size();i++) {
                    if (!classes.get(i).target().equals(sample.target())) continue;
                    double delta=(i==label?1:0)-weights.get(i);
                    epochError+=delta*delta;
                    weights.set(i,weights.get(i)+delta*.25);
                }
            }
            if (cursor==size) { cursor=0; epochs++; remaining--; loss=epochError/size; epochError=0; }
        }
    }
    int learned() { return classes.size(); }
    Example predict(String target,boolean processing) {
        int best=-1;
        for (int i=0;i<classes.size();i++) if ((processing || classes.get(i).operation.equals("craft")) && target.equals(classes.get(i).target())
                && (best<0 || weights.get(i)>weights.get(best))) best=i;
        if (best>=0) return classes.get(best);

        if (!target.endsWith("_block")) return null;
        String stem=target.substring(0,target.length()-6);
        for (var e : classes) {
            if (!e.operation.equals("craft") || e.returns.stream().anyMatch(s->!s.isEmpty()) || !e.target().endsWith("_block") || e.inputs.size()!=9 || e.inputs.getFirst().isEmpty()
                    || !e.inputs.stream().allMatch(s->ItemStack.matches(e.inputs.getFirst(),s))) continue;
            String base=e.target().substring(0,e.target().length()-6);
            String source=id(e.inputs.getFirst().getItem());
            if (!source.startsWith(base)) continue;
            var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(stem+source.substring(base.length())));
            if (item!=Items.AIR) return new Example(0,"craft",Collections.nCopies(9,new ItemStack(item)),
                    new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(target))),1);
        }
        return null;
    }
    CompoundTag save(HolderLookup.Provider reg) {
        var tag=new CompoundTag();
        for (var group:List.of("samples","classes")) {
            var list=new ListTag();
            for (var e : group.equals("samples") ? samples : classes) {
                var data=e.save(reg);
                if (group.equals("classes")) data.putDouble("weight",weights.get(list.size()));
                list.add(data);
            }
            tag.put(group,list);
        }
        tag.putInt("epochs",epochs); tag.putInt("size",size); tag.putInt("cursor",cursor);
        tag.putInt("remaining",remaining); tag.putDouble("loss",loss); tag.putDouble("error",epochError);
        tag.putLong("success",success); tag.putLong("failures",failures);
        return tag;
    }
    void load(CompoundTag tag,HolderLookup.Provider reg) {
        samples.clear(); classes.clear(); weights.clear();
        for (var s : tag.getList("samples",Tag.TAG_COMPOUND)) samples.add(Example.read((CompoundTag)s,reg));
        for (var s : tag.getList("classes",Tag.TAG_COMPOUND)) {
            classes.add(Example.read((CompoundTag)s,reg)); weights.add(((CompoundTag)s).getDouble("weight"));
        }
        epochs=tag.getInt("epochs"); size=tag.getInt("size"); cursor=tag.getInt("cursor");
        remaining=tag.getInt("remaining"); loss=tag.getDouble("loss"); epochError=tag.getDouble("error");
        success=tag.getLong("success"); failures=tag.getLong("failures");
    }
}
