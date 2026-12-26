package com.covalent.ifn.loom;

import appeng.api.stacks.AEItemKey;
import com.covalent.ifn.item.FactoryDiskItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.util.*;

record LoomScriptModule(String path,String source,UUID machine,UUID boot,UUID disk,UUID revision,UUID publisher,ItemStack sample,
                        LoomProgram program,List<Entry> entries) {
    record Entry(LoomProgram.Export export,LoomPattern pattern,List<LoomProgram.Op> ops) {
        int requiredBytes() { return com.covalent.ifn.factory.FactoryNumbers.MEMORY_BASE_USED+128+32*ops.size()+32*export.inputs().size(); }
    }
    static LoomScriptModule build(String path,String source,UUID machine,UUID boot,UUID disk,UUID revision,
                                  UUID publisher,ItemStack sample,HolderLookup.Provider registry) throws IOException {
        var program=LoomProgram.compile(source);
        var entries=new ArrayList<Entry>();
        for(var export:program.exports()) {
            if(export.sample() && !sample.is(export.item())) throw new IOException("E_SAMPLE · hold "+AEItemKey.of(export.item()).getId());
            var target=export.sample()?AEItemKey.of(sample):AEItemKey.of(export.item());
            var pattern=LoomPattern.create(registry,revision,export,target);
            entries.add(new Entry(export,pattern,program.functions().get(export.handler())));
        }
        return new LoomScriptModule(path,source,machine,boot,disk,revision,publisher,sample.copyWithCount(1),program,List.copyOf(entries));
    }
    boolean mounted(LoomMachine host) {
        var slots=host.drive().getInternalInventory();
        return machine.equals(host.panel().machine()) && boot.equals(FactoryDiskItem.id(slots.getStackInSlot(0)))
                && disk.equals(FactoryDiskItem.id(slots.getStackInSlot(path.startsWith("/data/")?1:0)));
    }
    CompoundTag save(HolderLookup.Provider registry) {
        var tag=new CompoundTag();
        tag.putString("path",path); tag.putString("source",source);
        tag.putUUID("machine",machine); tag.putUUID("boot",boot); tag.putUUID("disk",disk); tag.putUUID("revision",revision);
        if (publisher != null) tag.putUUID("publisher", publisher);
        if(!sample.isEmpty()) tag.put("sample",sample.save(registry));
        return tag;
    }
    static LoomScriptModule load(CompoundTag tag,HolderLookup.Provider registry) throws IOException {
        var sample=ItemStack.parseOptional(registry,tag.getCompound("sample"));
        return build(tag.getString("path"),tag.getString("source"),tag.getUUID("machine"),tag.getUUID("boot"),
                tag.getUUID("disk"),tag.getUUID("revision"),tag.hasUUID("publisher") ? tag.getUUID("publisher") : null,sample,registry);
    }
}
