package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.net.DeviceAddress;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

final class LoomOrder {
    final UUID id;
    final LoomScriptModule module;
    final LoomScriptModule.Entry entry;
    final Map<AEItemKey,Long> input=new LinkedHashMap<>(),output=new LinkedHashMap<>(),transit=new LinkedHashMap<>();
    final Map<String,Integer> numbers=new HashMap<>();
    final Map<String,BlockPos> devices=new HashMap<>();
    final String networkDimension;
    final BlockPos networkAnchor;
    UUID anchorId,sessionId;
    int pc, attempts, paid;
    long moved;
    String state="RUN", detail="", message="";
    LoomOrder(UUID id,LoomScriptModule module,LoomScriptModule.Entry entry,String dimension,BlockPos anchor) {
        this.id=id; this.module=module; this.entry=entry; networkDimension=dimension; networkAnchor=anchor;
    }
    static BlockEntity anchor(IGrid grid) {
        BlockEntity alternate=null;
        for(var node:grid.getNodes()) {
            if (!(node.getOwner() instanceof BlockEntity be) || be instanceof com.covalent.ifn.pool.PoolConnectorBlockEntity) continue;
            if(be instanceof appeng.me.cluster.IAEMultiBlock<?> part && part.getCluster() instanceof appeng.api.networking.crafting.ICraftingCPU cpu && cpu.isBusy()) return be;
            if(alternate==null && !(be instanceof com.covalent.ifn.block.FactoryRouterBlockEntity)) alternate=be;
        }
        return alternate;
    }
    boolean onOriginalGrid(IGrid grid) {
        for(var n:grid.getNodes()) if(n.getOwner() instanceof BlockEntity be && be.getBlockPos().equals(networkAnchor)
                && n.getLevel().dimension().location().toString().equals(networkDimension)
                && (anchorId==null || be.hasData(com.covalent.ifn.registry.IfnAttachments.LOOM_NETWORK_ANCHOR)
                    && anchorId.equals(be.getData(com.covalent.ifn.registry.IfnAttachments.LOOM_NETWORK_ANCHOR)))) return true;
        return false;
    }
    void step(LoomMachine host,IGrid grid,List<LoomCompute.Source> sources) throws IOException {
        if(state.equals("DELIVER")) {
            var key=entry.pattern().target();
            if(output.getOrDefault(key,0L)<1) {
                boolean wrongVariant=output.keySet().stream().anyMatch(k->k.getItem()==key.getItem());
                detail=(wrongVariant?"WAIT_COMPONENTS ":"WAIT_OUTPUT ")+key.getId();return;
            }
            if(!grid.getCraftingService().isRequesting(key)) { detail="WAIT_ME"; return; }
            long accepted=grid.getStorageService().getInventory().insert(key,1,Actionable.MODULATE,IActionSource.ofMachine(host.router()));
            if(accepted==1) { debit(output,key,1);state="DONE";detail=""; }
            return;
        }
        if(!state.equals("RUN")) return;
        var op=entry.ops().get(pc);
        int cost=switch(op.code()) { case RETURN -> 1; case PRINT -> 2; case BIND -> 4; default -> 8; };
        IItemHandler port=null;
        if(op.face()!=null) {
            var pos=devices.get(op.variable());
            var level=host.router().getLevel();
            if(pos==null || !level.isLoaded(pos) || !host.panel().bus().locallyAddressable(pos)) {
                detail="WAIT_DEVICE"; return;
            }
            port=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,op.face());
            if(port==null) throw new IOException("E_NO_PORT "+op.variable());
            cost=Math.addExact(cost,port.getSlots());
        }
        paid=Math.min(paid,cost);
        paid+=LoomBudget.spend(host.router().getLevel().getServer(),sources,cost-paid);
        if(paid<cost) { detail="WAIT_COMPUTE"; return; }
        paid=0; detail="";
        if (pc == 0 && attempts == 0 && module.publisher() != null) {
            var players = host.router().getLevel().getServer().getPlayerList();
            com.covalent.ifn.IfnAdvancement.COFFEE_LOGIC.award(players.getPlayer(module.publisher()));
        }
        switch(op.code()) {
            case PRINT -> message=switch(op.variable()) {
                case "id" -> id.toString();
                case "target" -> entry.pattern().target().toStack().getHoverName().getString();
                default -> op.selector();
            };
            case SEQUENCE_FACES,SEQUENCE_PHYSICAL,SEQUENCE_PUT,SEQUENCE_TAKE -> {
                var pos=devices.get(op.variable());
                if(pos==null || !host.router().getLevel().isLoaded(pos) || !host.panel().bus().locallyAddressable(pos)) {detail="WAIT_DEVICE";return;}
                if(!(host.router().getLevel().getBlockEntity(pos) instanceof com.covalent.ifn.sequence.SequenceMachine machine) || !machine.ready())
                    throw new IOException("E_SEQUENCE_CONFIG");
                int face=op.selector().startsWith("$")?numbers.getOrDefault(op.selector().substring(1),0):com.covalent.ifn.sequence.SequenceRecipes.face(op.selector());
                switch(op.code()) {
                    case SEQUENCE_FACES -> { if(op.result().isEmpty()) message="1.."+machine.faces();else numbers.put(op.result(),machine.faces()); }
                    case SEQUENCE_PHYSICAL -> {
                        int mapped=machine.physical(Direction.byName(op.selector()));
                        if(op.result().isEmpty()) message=Integer.toString(mapped);else numbers.put(op.result(),mapped);
                    }
                    case SEQUENCE_PUT,SEQUENCE_TAKE -> {
                        if(face<1 || face>machine.faces())throw new IOException("E_SEQUENCE_FACE");
                        var key=AEItemKey.of(op.item());
                        long before=moved;
                        long needed=op.count()-moved;
                        var memory=host.memorySlot();
                        if(memory==null) throw new IOException("E_NO_MEMORY");
                        int batch=Math.toIntExact(memory.transferAllowance(needed,true));
                        if(batch == 0) {
                            if(++attempts>=op.timeout()) throw new IOException("E_SEQUENCE_TIMEOUT");
                            detail="WAIT_BANDWIDTH"; return;
                        }
                        if(op.code()==LoomProgram.Code.SEQUENCE_PUT) {
                            if(input.getOrDefault(key,0L)<needed)throw new IOException("E_ORDER_INPUT");
                            var offered = key.toStack(batch);
                            int accepted = batch - machine.insertStep(face, offered, needed, false).getCount();
                            memory.recordTransfer(accepted,true);
                            if (accepted > 0) {
                                debit(input, key, accepted);
                                moved += accepted;
                            }
                        } else {
                            var sample=machine.extract(face,batch,true);
                            if(!sample.isEmpty() && sample.is(op.item()) && (!entry.export().exact() || entry.export().item()!=op.item() || AEItemKey.of(sample).equals(entry.pattern().target()))) {
                                int room=(int)Math.min(batch,Long.MAX_VALUE-output.getOrDefault(AEItemKey.of(sample),0L));
                                if(room == 0) throw new IOException("E_OUTPUT_FULL");
                                var actual=machine.extract(face,room,false);
                                if(!actual.isEmpty()){
                                    output.merge(AEItemKey.of(actual),(long)actual.getCount(),Math::addExact);
                                    memory.recordTransfer(actual.getCount(),true);
                                    moved+=actual.getCount();
                                }
                            }
                        }
                        if(moved<op.count()){
                            if(moved>before) attempts=0;
                            else if(++attempts>=op.timeout()) throw new IOException("E_SEQUENCE_TIMEOUT");
                            detail="WAIT_SEQUENCE";return;
                        }
                    }
                    default -> throw new IllegalStateException();
                }
            }
            case BIND -> {
                var bus=host.panel().bus();
                Integer named=op.selector().startsWith("dns:") ? com.covalent.ifn.block.DnsServerBlockEntity.resolve(host.mainGrid(),op.selector().substring(4)) : null;
                BlockPos match=null;
                for(var member:bus.members()) {
                    if(member.role()!=FactoryBus.Role.DEVICE || !bus.locallyAddressable(member.pos())) continue;
                    var level=host.router().getLevel();
                    if(!level.isLoaded(member.pos())) continue;
                    if(level.getBlockEntity(member.pos()) instanceof com.covalent.ifn.sequence.SequenceMachine seq && seq.controller()!=seq)continue;
                    var type=BuiltInRegistries.BLOCK.getKey(level.getBlockState(member.pos()).getBlock());
                    if(!(op.selector().equals("type:"+type) || op.selector().equals("name:"+member.name())
                            || named!=null && named==member.address() || op.selector().equals("ip:"+DeviceAddress.text(member.address())))) continue;
                    if(match!=null) throw new IOException("E_AMBIGUOUS "+op.selector());
                    match=member.pos();
                }
                if(match==null) throw new IOException("E_NO_DEVICE "+op.selector());
                devices.put(op.variable(),match);
            }
            case SEND, COLLECT, STAGE, FORWARD, WAIT -> {
                long before=moved;
                if(!transfer(host,op,port)) {
                    if(moved>before) attempts=0;
                    else if(++attempts>=op.timeout()) throw new IOException("E_TIMEOUT "+op.code());
                    detail=op.code()==LoomProgram.Code.WAIT?"WAIT_CONDITION":"WAIT_"+op.code(); return;
                }
            }
            case RETURN -> {
                state=op.count()==1?"DELIVER":"FAILED";
                if(op.count()!=1) detail="return "+op.count();
            }
        }
        pc++; moved=0; attempts=0;
    }
    private boolean transfer(LoomMachine host,LoomProgram.Op op,IItemHandler port) throws IOException {
        long needed=op.count()-moved;
        var key=AEItemKey.of(op.item());
        if(op.code()==LoomProgram.Code.SEND && input.getOrDefault(key,0L)<needed) throw new IOException("E_ORDER_INPUT");
        var memory=host.memorySlot();
        if(memory==null) throw new IOException("E_NO_MEMORY");
        long seen=0;
        for(int i=0;i<port.getSlots();i++) {
            int allowance=Math.toIntExact(memory.transferAllowance(needed,true));
            if(allowance==0 && op.code()!=LoomProgram.Code.WAIT) break;
            if(op.code()==LoomProgram.Code.FORWARD) {
                for(var actual:List.copyOf(transit.keySet())) {
                    if(actual.getItem()!=op.item()) continue;
                    int batch=(int)Math.min(allowance,Math.min(transit.get(actual),actual.getMaxStackSize()));
                    int accepted=batch-port.insertItem(i,actual.toStack(batch),false).getCount();
                    if(accepted>0) { debit(transit,actual,accepted);memory.recordTransfer(accepted,true);allowance-=accepted;moved+=accepted;needed-=accepted; }
                    if(allowance==0) break;
                }
            } else if(op.code()==LoomProgram.Code.SEND) {
                int batch=Math.min(allowance,op.item().getDefaultMaxStackSize());
                int n=batch-port.insertItem(i,key.toStack(batch),false).getCount();
                if(n>0) { debit(input,key,n); memory.recordTransfer(n,true); moved+=n; needed-=n; }
            } else {
                var stack=port.getStackInSlot(i);
                if(!stack.is(op.item())) continue;
                var found=AEItemKey.of(stack);
                if(op.code()!=LoomProgram.Code.STAGE && op.item()==entry.export().item() && entry.export().exact() && !found.equals(entry.pattern().target())) continue;
                if(op.code()==LoomProgram.Code.WAIT) {
                    seen+=Math.min(stack.getCount(),op.count()-seen);
                    if(seen>=op.count()) return true;
                } else {
                    var bag=op.code()==LoomProgram.Code.STAGE?transit:output;
                    if(!bag.containsKey(found) && bag.size()>=32) throw new IOException("E_OUTPUT_FULL");
                    int room=(int)Math.min(allowance,Long.MAX_VALUE-bag.getOrDefault(found,0L));
                    if(room==0) throw new IOException("E_OUTPUT_FULL");
                    var actual=port.extractItem(i,room,false);
                    if(!actual.isEmpty()) {
                        var received=AEItemKey.of(actual);
                        bag.merge(received,(long)actual.getCount(),Math::addExact);
                        memory.recordTransfer(actual.getCount(),true);
                        if(!received.equals(found)) throw new IOException("E_PORT_CHANGED");
                        moved+=actual.getCount(); needed-=actual.getCount();
                    }
                }
            }
            if(needed==0) return true;
        }
        return false;
    }
    private static void debit(Map<AEItemKey,Long> items,AEItemKey key,int n) {
        long rest=items.get(key)-n;
        if(rest==0) items.remove(key); else items.put(key,rest);
    }
    void drops(List<ItemStack> dest) {
        for(var bag:List.of(input,transit,output)) for(var e:bag.entrySet()) {
            long remaining=e.getValue();
            if(remaining > (long)e.getKey().getMaxStackSize()*36) {
                dest.add(com.covalent.ifn.storage.OrderRecoveryCell.pack(e.getKey(),remaining));
                continue;
            }
            while(remaining>0) {
                int count=(int)Math.min(remaining,e.getKey().getMaxStackSize());
                dest.add(e.getKey().toStack(count)); remaining-=count;
            }
        }
    }
    private static ListTag pack(Map<AEItemKey,Long> items,HolderLookup.Provider registry) {
        var list=new ListTag();
        items.forEach((key,n)->{var t=new CompoundTag(); t.put("key",key.toTag(registry)); t.putLong("n",n); list.add(t);});
        return list;
    }
    private static void unpack(ListTag list,Map<AEItemKey,Long> bag,HolderLookup.Provider registry) throws IOException {
        for(var raw:list) {
            var t=(CompoundTag)raw; var key=AEItemKey.fromTag(registry,t.getCompound("key")); long n=t.getLong("n");
            if(key==null || n<1) throw new IOException("E_ORDER_DATA");
            bag.put(key,n);
        }
    }
    CompoundTag save(HolderLookup.Provider registry) {
        var tag=new CompoundTag();
        if(anchorId!=null) tag.putUUID("anchorId",anchorId);
        if(sessionId!=null) tag.putUUID("session",sessionId);
        tag.putUUID("id",id); tag.put("module",module.save(registry)); tag.putInt("entry",module.entries().indexOf(entry));
        tag.putString("dimension",networkDimension); tag.putLong("anchor",networkAnchor.asLong());
        tag.putInt("pc",pc); tag.putLong("moved",moved); tag.putInt("attempts",attempts); tag.putInt("paid",paid);
        tag.putString("message",message); tag.putString("state",state); tag.putString("detail",detail);
        tag.put("transit",pack(transit,registry)); tag.put("input",pack(input,registry)); tag.put("output",pack(output,registry));
        var values=new CompoundTag();numbers.forEach(values::putInt);tag.put("numbers",values);
        var binds=new CompoundTag(); devices.forEach((k,pos)->binds.putLong(k,pos.asLong())); tag.put("devices",binds);
        return tag;
    }
    static LoomOrder load(CompoundTag tag,HolderLookup.Provider registry) throws IOException {
        var module=LoomScriptModule.load(tag.getCompound("module"),registry);
        var order=new LoomOrder(tag.getUUID("id"),module,module.entries().get(tag.getInt("entry")),
                tag.getString("dimension"),BlockPos.of(tag.getLong("anchor")));
        if(tag.hasUUID("anchorId")) order.anchorId=tag.getUUID("anchorId");
        if(tag.hasUUID("session")) order.sessionId=tag.getUUID("session");
        order.pc=tag.getInt("pc"); order.moved=tag.getLong("moved"); order.attempts=tag.getInt("attempts"); order.paid=tag.getInt("paid");
        order.message=tag.getString("message"); order.state=tag.getString("state"); order.detail=tag.getString("detail");
        if(order.pc<0 || order.pc>order.entry.ops().size() || order.pc==order.entry.ops().size() && order.state.equals("RUN")) throw new IOException("E_ORDER_PC");
        unpack(tag.getList("transit",Tag.TAG_COMPOUND),order.transit,registry);
        unpack(tag.getList("input",Tag.TAG_COMPOUND),order.input,registry); unpack(tag.getList("output",Tag.TAG_COMPOUND),order.output,registry);
        var values=tag.getCompound("numbers");for(String name:values.getAllKeys())order.numbers.put(name,values.getInt(name));
        var binds=tag.getCompound("devices");
        for(String name:binds.getAllKeys()) order.devices.put(name,BlockPos.of(binds.getLong(name)));
        return order;
    }
}
