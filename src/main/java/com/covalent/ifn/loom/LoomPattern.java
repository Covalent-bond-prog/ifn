package com.covalent.ifn.loom;

import appeng.api.crafting.*;
import appeng.api.stacks.*;
import com.covalent.ifn.registry.IfnItems;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

public record LoomPattern(AEItemKey definition, AEItemKey target, Map<AEItemKey,Long> materials) implements IPatternDetails {
    private static final String KEY="ifn:loom_pattern_v1";

    static LoomPattern create(HolderLookup.Provider registry,UUID version,LoomProgram.Export export,AEItemKey target) {
        var data=new CompoundTag();
        data.putUUID("version",version);
        data.putString("handler",export.handler());
        data.putBoolean("exact",export.exact());
        data.put("target",target.toTag(registry));
        var materials=new LinkedHashMap<AEItemKey,Long>();
        var inputs=new ListTag();
        export.inputs().entrySet().stream().sorted(Comparator.comparing(e->AEItemKey.of(e.getKey()).getId())).forEach(e->{
            var key=AEItemKey.of(e.getKey());
            var part=new CompoundTag();
            part.put("key",key.toTag(registry));
            if (e.getValue() <= Integer.MAX_VALUE) part.putInt("amount",e.getValue().intValue());
            else part.putLong("amount",e.getValue());
            inputs.add(part); materials.put(key,e.getValue());
        });
        data.put("inputs",inputs);
        var stack=new ItemStack(IfnItems.PROGRAM_DATA.get());
        var root=new CompoundTag(); root.put(KEY,data);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return new LoomPattern(AEItemKey.of(stack),target,Collections.unmodifiableMap(materials));
    }
    public static final IPatternDetailsDecoder DECODER=new IPatternDetailsDecoder() {
        public boolean isEncodedPattern(ItemStack stack) {
            return stack.is(IfnItems.PROGRAM_DATA.get()) && stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(KEY);
        }
        public IPatternDetails decodePattern(AEItemKey what,Level level) {
            if(what==null || !isEncodedPattern(what.toStack())) return null;
            var data=what.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(KEY);
            var target=AEItemKey.fromTag(level.registryAccess(),data.getCompound("target"));
            if(target==null || !data.hasUUID("version")) return null;
            var materials=new LinkedHashMap<AEItemKey,Long>();
            var parts=data.getList("inputs",Tag.TAG_COMPOUND);
            if(parts.size()>16) return null;
            for(var part:parts) {
                var p=(CompoundTag)part;
                var key=AEItemKey.fromTag(level.registryAccess(),p.getCompound("key"));
                long amount=p.getLong("amount");
                if(key==null || amount<=0 || materials.put(key,amount)!=null) return null;
            }
            return new LoomPattern(what,target,Collections.unmodifiableMap(materials));
        }
    };
    public AEItemKey getDefinition() { return definition; }
    public List<GenericStack> getOutputs() { return List.of(new GenericStack(target,1)); }
    public IInput[] getInputs() { return materials.entrySet().stream().map(e->new Input(e.getKey(),e.getValue())).toArray(IInput[]::new); }

    private record Input(AEItemKey key,long amount) implements IInput {
        public GenericStack[] getPossibleInputs() { return new GenericStack[]{new GenericStack(key,1)}; }
        public long getMultiplier() { return amount; }
        public boolean isValid(AEKey other,Level level) { return key.equals(other); }
        public AEKey getRemainingKey(AEKey template) { return null; }
    }
}
