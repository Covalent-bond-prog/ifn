package com.covalent.ifn.workshop;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.registry.IfnItems;
import com.google.gson.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import com.covalent.ifn.api.workshop.IndustrialProcesses;
import net.minecraft.world.level.Level;

final class ProductionOrder {
    String target="", state="IDLE";
    long count, started, work, batches, initial;
    int duration;
    IndustrialModel.Example prediction;
    final Map<AEItemKey,Long> reserved=new LinkedHashMap<>(), delivery=new LinkedHashMap<>();
    boolean active() { return work>0 || prediction!=null || !delivery.isEmpty(); }
    void submit(String json,long time,IndustrialModel model) throws IOException {
        if (active()) throw new IOException("E_BUSY");
        try {
            if (json.length()>512) throw new IllegalArgumentException();
            var o=JsonParser.parseString(json).getAsJsonObject();
            if (!o.keySet().equals(Set.of("target","count")) || !o.getAsJsonPrimitive("target").isString()
                    || !o.getAsJsonPrimitive("count").isNumber()) throw new IllegalArgumentException();
            var id=ResourceLocation.parse(o.get("target").getAsString());
            long n=o.get("count").getAsBigDecimal().longValueExact();
            if (n<1 || n>Integer.MAX_VALUE || BuiltInRegistries.ITEM.get(id)==Items.AIR) throw new IllegalArgumentException();
            target=id.toString(); count=n;
        } catch (RuntimeException e) { throw new IOException("E_REQUEST"); }
        state="INFERENCE"; started=time; int scale=Math.min(8,1+(int)(Math.log1p(model.epochs)/Math.log(2)/(1+model.loss)));
        work=Math.ceilDiv(512+256L*(64-Long.numberOfLeadingZeros(count)),scale);
        initial=work; duration=0;
    }
    void cancel() throws IOException {
        if (!active()) throw new IOException("E_NO_ORDER");
        if (!delivery.isEmpty()) throw new IOException("E_DELIVERY");
        delivery.putAll(reserved); reserved.clear(); prediction=null; work=0; state="CANCELLED";
    }
    void infer(IndustrialModel model,int budget,boolean processing) {
        work=Math.max(0,work-budget);
        if (work!=0) return;
        prediction=model.predict(target,processing);
        if (prediction==null || prediction.output().isEmpty()) { state="E_NO_PREDICTION"; prediction=null; return; }
        if (count%prediction.output().getCount()!=0) { state="E_BATCH_SIZE"; prediction=null; return; }
        batches=count/prediction.output().getCount();
        state="WAIT_MATERIAL";
    }
    void transfer(LoomMachine machine, WorkshopController controller, IndustrialModel model) {
        var grid=machine.mainGrid();
        if (grid==null) return;
        var inv=grid.getStorageService().getInventory();
        var energy=grid.getEnergyService();
        var actor=IActionSource.ofMachine(machine.router());
        if (prediction!=null) {
            var needs=new LinkedHashMap<AEItemKey,Long>();
            for (int i=0;i<prediction.inputs().size();i++) {
                var s=prediction.inputs().get(i);
                if (!s.isEmpty()) needs.merge(AEItemKey.of(s),prediction.required(i,batches),Math::addExact);
            }
            if (needs.isEmpty()) { prediction=null; state="E_EMPTY_PLAN"; return; }
            for (var entry:needs.entrySet()) {
                var key=entry.getKey();
                long due=entry.getValue()-reserved.getOrDefault(key,0L);
                if (due<=0) continue;
                long got=StorageHelper.poweredExtraction(energy,inv,key,due,actor);
                if (got>0) reserved.merge(key,got,Long::sum);
                if (got<due) return;
            }

            var example=prediction;
            prediction=null;
            boolean ok=false;
            try { ok=execute(controller.getLevel(),example,controller.kind().processing()); }
            catch (RuntimeException ex) {
                delivery.clear(); delivery.putAll(reserved); reserved.clear();
                state="E_RECIPE_ERROR"; return;
            }
            reserved.clear();
            if (!ok) {
                state="FAILED"; model.failures++;
                add(new ItemStack((controller.kind().processing()?IfnItems.STRANGE_PROCESS:IfnItems.STRANGE_CRAFT).get()),1);
                var data=new ItemStack(IfnItems.FAILURE_DATA.get());
                var report=example.save(controller.getLevel().registryAccess());
                report.putLong("runs",batches); report.putString("requested",target); report.putLong("count",count);
                report.putLong("executed",controller.getLevel().getGameTime());
                data.set(DataComponents.CUSTOM_DATA,CustomData.of(report)); add(data,1);
            } else {
                state="SUCCESS"; model.success++;
                ServiceNode.capture(controller,example.inputs(),example.returns(),example.output(),example.operation(),batches);
            }
            controller.account(batches);
            controller.getLevel().blockEvent(controller.getBlockPos(),controller.getBlockState().getBlock(),88,ok?2:3);
        }
        for (var it=delivery.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            long due=entry.getValue();
            long sent=StorageHelper.poweredInsert(energy,inv,entry.getKey(),due,actor);
            if (sent==due) it.remove(); else { entry.setValue(due-sent); break; }
        }
    }
    private boolean execute(Level level,IndustrialModel.Example example,boolean processing) {
        var slots=example.inputs().stream().map(ItemStack::copy).toList();
        var actual=IndustrialProcesses.resolve(level,example.operation(),slots,processing);
        boolean ok=actual!=null && !actual.output().isEmpty() && target.equals(example.target())
                && ItemStack.matches(actual.output(),example.output()) && actual.returns().size()==slots.size()
                && (long)actual.output().getCount()*batches==count;
        for (int i=0;ok && i<slots.size();i++)
            ok=ItemStack.matches(actual.returns().get(i),example.returns().get(i));
        if (!ok) {

            for (int i=0;i<slots.size();i++) {
                var original=example.inputs().get(i);
                if (original.isEmpty()) continue;
                int held=example.retained(i);
                if (actual!=null && i<actual.returns().size()) {
                    var real=actual.returns().get(i);
                    if (ItemStack.isSameItemSameComponents(real,original))
                        held=Math.max(held,Math.min(real.getCount(),original.getCount()));
                }
                if (held==0) continue;
                var key=AEItemKey.of(original);
                int borrowed=example.retained(i);
                long release=Math.min(reserved.getOrDefault(key,0L),borrowed+(held-borrowed)*batches);
                if (release>0) {
                    reserved.merge(key,-release,Long::sum);
                    delivery.merge(key,release,Long::sum);
                }
            }
            return false;
        }
        add(actual.output(),batches);
        for (int i=0;i<slots.size();i++) {
            var remainder=actual.returns().get(i);
            if (remainder.isEmpty()) continue;
            int held=example.retained(i);
            long amount=held+(remainder.getCount()-held)*batches;
            delivery.merge(AEItemKey.of(remainder),amount,Math::addExact);
        }
        return true;
    }
    void add(ItemStack stack,long runs) { delivery.merge(AEItemKey.of(stack),runs*stack.getCount(),Long::sum); }
    void drops(List<ItemStack> drops) {
        for (var map:List.of(reserved,delivery)) map.forEach((k,v)->ServiceNode.drop(drops,k.toStack(),v));
    }
    CompoundTag save(HolderLookup.Provider reg) {
        var t=new CompoundTag();
        t.putLong("initial",initial); t.putInt("duration",duration);
        t.putString("target",target); t.putString("state",state); t.putLong("count",count);
        t.putLong("started",started); t.putLong("work",work); t.putLong("batches",batches);
        if (prediction!=null) t.put("prediction",prediction.save(reg));
        for (String name:List.of("reserved","delivery")) {
            var list=new ListTag();
            (name.equals("reserved")?reserved:delivery).forEach((key,n)->{
                var row=new CompoundTag(); row.put("item",key.toStack().save(reg)); row.putLong("n",n); list.add(row);
            });
            t.put(name,list);
        }
        return t;
    }
    void load(CompoundTag t,HolderLookup.Provider reg) {
        initial=t.getLong("initial"); duration=t.getInt("duration");
        target=t.getString("target"); state=t.contains("state")?t.getString("state"):"IDLE";
        count=t.getLong("count"); started=t.getLong("started"); work=t.getLong("work"); batches=t.getLong("batches");
        prediction=t.contains("prediction")?IndustrialModel.Example.read(t.getCompound("prediction"),reg):null;
        reserved.clear(); delivery.clear();
        for (String name:List.of("reserved","delivery")) for (var row:t.getList(name,Tag.TAG_COMPOUND)) {
            var data=(CompoundTag)row;
            var stack=ItemStack.parseOptional(reg,data.getCompound("item"));
            if (!stack.isEmpty()) (name.equals("reserved")?reserved:delivery).put(AEItemKey.of(stack),data.getLong("n"));
        }
    }
}
