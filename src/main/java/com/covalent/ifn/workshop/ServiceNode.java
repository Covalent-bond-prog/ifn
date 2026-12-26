package com.covalent.ifn.workshop;

import com.covalent.ifn.block.*;
import com.covalent.ifn.display.DisplayFrame;
import com.covalent.ifn.factory.FactoryPattern;
import com.covalent.ifn.loom.*;
import com.covalent.ifn.net.*;
import com.covalent.ifn.registry.IfnItems;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

public final class ServiceNode {
    private final WorkshopController host;
    private final IndustrialModel model=new IndustrialModel();
    private final ProductionOrder order=new ProductionOrder();
    private String key="", credential="", path="/samples", fault="";
    private int endpoint, rate, platforms, used;
    private long lastBudget=-1, refreshed=-100, serial;
    private boolean collecting;
    private final Map<String,Long> sources=new LinkedHashMap<>();
    private final List<String> addresses=new ArrayList<>();
    private static final Map<BlockEntity,Set<ServiceNode>> listeners=new WeakHashMap<>();
    private final Map<String,BlockEntity> bound=new HashMap<>();
    private long animation;
    private final Set<RackBlockEntity> liveRacks=new HashSet<>();
    private long rackRevision=-1;
    private void shutdown() {
        disconnect();
        rate=platforms=0;
        addresses.clear();
        for (var rack:liveRacks) if (!rack.isRemoved()) rack.computing(false);
        liveRacks.clear();
        rackRevision=-1;
    }
    public void unload() { shutdown(); refreshed=-100; }
    private int signal;
    public ServiceNode(WorkshopController host) { this.host=host; }
    public static boolean watched(BlockEntity be) { return listeners.containsKey(be); }
    public static void capture(BlockEntity device,List<ItemStack> inputs,ItemStack output,String operation,long runs) {
        if (watched(device)) capture(device,inputs,Collections.nCopies(inputs.size(),ItemStack.EMPTY),output,operation,runs);
    }
    public static void capture(BlockEntity device,List<ItemStack> inputs,List<ItemStack> returns,ItemStack output,String operation,long runs) {
        var nodes=listeners.get(device);
        if (nodes==null || output.isEmpty() || runs<=0) return;
        for (var n:List.copyOf(nodes)) {
            try { n.accept(device,new IndustrialModel.Example(device.getLevel().getGameTime(),operation,inputs,returns,output,runs)); }
            catch (IOException | RuntimeException ex) { n.fault="E_CAPTURE "+ex.getMessage(); }
        }
    }
    private LoomMachine machine() throws IOException {
        var panel=host.panel();
        if (panel!=null && !host.isRemoved() && panel.power().powered() && panel.bus().locallyAddressable(host.getBlockPos())) {
            var shape=panel.shape();
            for (var pos:FactoryPattern.parts(shape.origin(),shape.rotation()))
                if (host.getLevel().getBlockEntity(pos) instanceof FactoryRouterBlockEntity router) return LoomMachine.at(router);
        }
        throw new IOException("E_WORKSHOP_OFFLINE");
    }
    private static BlockEntity device(LoomMachine m,int ip) throws IOException {
        var bus=m.panel().bus();
        var level=m.panel().getLevel();
        for (var member:bus.members()) if (member.address()==ip && bus.locallyAddressable(member)
                && level.isLoaded(member.pos()) && level.getBlockEntity(member.pos())!=null)
            return level.getBlockEntity(member.pos());
        throw new IOException("E_DEVICE_OFFLINE");
    }
    private static WorkshopController node(LoomMachine m,int ip) throws IOException {
        if (device(m,ip) instanceof WorkshopController c && c.panel()==m.panel() && c.kind().service()) return c;
        throw new IOException("E_WORKSHOP");
    }
    private BlockEntity resolve(LoomMachine m,String source) throws IOException {
        var pair=source.split("/",-1);
        if (pair.length==2) {
            var remote=LoomLogin.find(m.mainGrid(),LoomPing.ipv4(pair[0]));
            if (!remote.scriptNetwork().allows(m.panel().machine(),"collector",1,"read")) throw new IOException("E_MIRROR_DENIED");
            m=LoomMachine.at(remote);
            m.status().requireReady();
        } else if (pair.length!=1) throw new IOException("E_ADDRESS");
        return device(m,LoomPing.ipv4(pair[pair.length-1]));
    }
    private boolean collector(LoomMachine m) {
        for (var pos:m.panel().shape().layout().at(host.getBlockPos()).devices())
            if (host.getLevel().getBlockEntity(pos) instanceof CollectorBlock.Device && m.panel().bus().locallyAddressable(pos)) return true;
        return false;
    }
    private void accept(BlockEntity device,IndustrialModel.Example sample) throws IOException {
        if (!collecting || device.isRemoved()) return;
        var m=machine();
        if (!collector(m)) throw new IOException("E_COLLECTOR");
        for (var link:bound.entrySet()) if (link.getValue()==device && resolve(m,link.getKey())==device
                && NetworkIdentity.mac(device)==sources.get(link.getKey())) {
            var file=m.mount(path+"/"+Long.toUnsignedString(host.getBlockPos().asLong())+"-"+sample.time()+"-"+(++serial)+".snbt");
            file.volume().save(file.name(),sample.save(host.getLevel().registryAccess()).toString());
            model.record(sample); host.setChanged(); fault=""; event(1);
            return;
        }
    }
    public void disconnect() {
        for (var device:bound.values()) {
            var nodes=listeners.get(device);
            if (nodes!=null) { nodes.remove(this); if (nodes.isEmpty()) listeners.remove(device); }
        }
        bound.clear();
    }
    private void bind(LoomMachine m) {
        disconnect();
        if (!collecting) return;
        for (var e:sources.entrySet()) try {
            var be=resolve(m,e.getKey());
            if (NetworkIdentity.mac(be)!=e.getValue()) { fault="E_DEVICE_CHANGED"; continue; }
            listeners.computeIfAbsent(be,k->new HashSet<>()).add(this);
            bound.put(e.getKey(),be);
        } catch (IOException ex) { fault=ex.getMessage(); }
    }
    private void refresh(LoomMachine m) {
        refreshed=host.getLevel().getGameTime();
        rate=platforms=0; addresses.clear();
        rackRevision=RackBlockEntity.revision;
        var active=new HashSet<RackBlockEntity>();
        var room=m.panel().shape().layout().at(host.getBlockPos());
        int slot=0;
        for (var pos:room.devices()) if (host.getLevel().getBlockEntity(pos) instanceof RackBlockEntity rack) {
            if (pos.getY()<room.min().getY()+8) continue;
            int units=0;
            for (var stack:rack.getInternalInventory()) {
                slot++;
                if (!(stack.getItem() instanceof Platform p)) continue;
                units++; platforms++; rate+=p.rate;
                addresses.add("10.64."+(slot/254)+"."+(1+slot%254)+"  "+stack.getHoverName().getString()+"  "+pos.toShortString());
            }
            rack.computing(units>0);
            if (units>0) active.add(rack);
        }
        for (var old:liveRacks) if (!old.isRemoved() && !active.contains(old)) old.computing(false);
        liveRacks.clear(); liveRacks.addAll(active);
        bind(m);
    }
    private int budget(LoomMachine m,int requested) {
        long now=host.getLevel().getGameTime();
        if (now!=lastBudget) { lastBudget=now; used=0; }
        int grant=Math.min(requested,Math.max(0,rate-used));
        if (grant==0 || !m.panel().power().consume(4L*grant)) return 0;
        used+=grant;
        return grant;
    }
    private ServiceNode server(LoomMachine m) throws IOException {
        var c=node(m,endpoint);
        if (c.kind()!=Kind.EQUIPMENT || credential.isEmpty() || !credential.equals(c.service().key)) throw new IOException("E_API_KEY");
        var service=c.service();
        if (service.rackRevision!=RackBlockEntity.revision) service.refresh(m);
        if (service.model.remaining>0 || service.model.learned()==0 || service.rate==0) throw new IOException("E_SERVICE_OFFLINE");
        return service;
    }
    public void tick() {
        long now=host.getLevel().getGameTime();
        if (host.kind()==Kind.CRAFTING && !host.assemblyService().busy() && !order.active()) return;
        if (host.kind().inference() && !order.active()) return;
        if (host.kind()==Kind.EQUIPMENT && rackRevision==RackBlockEntity.revision && now-refreshed<20 && model.remaining==0) return;
        try {
            var m=machine();
            if (host.kind()==Kind.CRAFTING) {
                host.assemblyService().tick();
                if (order.active()) { order.transfer(m,host,model); host.setChanged(); }
                return;
            }
            if (host.kind()==Kind.EQUIPMENT) {
                if (rackRevision!=RackBlockEntity.revision || now-refreshed>=200) refresh(m);
                else if (now%20==0 && collecting) bind(m);
                if (model.remaining>0) {
                    int grant=budget(m,Math.min(512,model.remaining*model.size-model.cursor));
                    if (grant>0) { model.advance(grant); host.setChanged(); if (now%8==0) event(4); }
                }
                return;
            }
            var service=order.work>0 || order.prediction!=null ? server(m) : this;
            if (order.work>0) {
                int grant=service.budget(m,(int)order.work);
                if (grant==0) return;
                order.infer(service.model,grant,host.kind().processing());
                if (now%8==0) event(1);
            }
            if (order.work==0) {
                boolean pending=order.prediction!=null;
                order.transfer(m,host,service.model);
                if (pending && order.prediction==null) order.duration=(int)Math.clamp(now-order.started,1L,2147483647L);
            }
            fault=""; host.setChanged(); service.host.setChanged();
        } catch (IOException ex) {
            fault=ex.getMessage();
            if (host.kind()==Kind.EQUIPMENT) { shutdown(); refreshed=now; rackRevision=RackBlockEntity.revision; }
        }
    }
    private void event(int code) { host.getLevel().blockEvent(host.getBlockPos(),host.getBlockState().getBlock(),88,code); }
    public boolean pulse(int code) { signal=code; animation=host.getLevel().getGameTime()+16; return true; }
    public long animation() { return animation; }
    public int signal() { return signal; }
    public String summary() {
        if (host.kind()==Kind.CRAFTING) return host.assemblyService().status();
        if (host.kind()==Kind.EQUIPMENT) return "IGK ×"+platforms+"   "+rate+" op/t\nCollector "+(collecting?"ON":"OFF")+"   "+bound.size()+" / "+sources.size()+"   "+path+
                "\nSamples "+model.samples.size()+"   epoch "+model.epochs+"   loss "+String.format(Locale.ROOT,"%.4f",model.loss)+
                "\n"+(key.isEmpty()?"UNPUBLISHED":"ONLINE")+"   OK "+model.success+"   FAIL "+model.failures+"\n"+fault;
        return (endpoint==0?"UNBOUND":DeviceAddress.text(endpoint))+"   "+order.state+"\n"+order.target+" ×"+order.count+
                "\nWork "+order.work+"   stock "+order.reserved.values().stream().mapToLong(Long::longValue).sum()+
                "   out "+order.delivery.size()+"\n"+fault;
    }
    public DisplayFrame frame() {
        if (host.kind()==Kind.EQUIPMENT) return new DisplayFrame("EQUIPMENT","",
                model.remaining>0?"TRAINING":key.isEmpty()?"STANDBY":"DEPLOYED",model.samples.size(),
                model.epochs+model.remaining,model.epochs,platforms,rate,0,"");
        return new DisplayFrame(host.kind().name(),order.target,order.state,order.count,order.initial,
                order.initial-order.work,0,order.duration,order.started,"");
    }
    public static String collection(LoomMachine m,String address,boolean enabled) throws IOException {
        var c=node(m,LoomPing.ipv4(address));
        if (c.kind()!=Kind.EQUIPMENT) throw new IOException("E_WORKSHOP");
        var n=c.service();
        n.machine();
        if (enabled) {
            if (!n.collector(m)) throw new IOException("E_COLLECTOR");
            n.directory(m,n.path);
        }
        n.collecting=enabled;
        n.refresh(m);
        c.setChanged();
        return n.summary();
    }
    public static String command(LoomMachine m,String address,String action,String arg) throws IOException {
        var c=node(m,LoomPing.ipv4(address));
        var n=c.service();
        n.machine();
        c.setChanged();
        if (action.equals("status")) return n.summary();
        if (c.kind()==Kind.EQUIPMENT) {
            switch (action) {
                case "hosts" -> {
                    n.refresh(m);
                    int page;
                    try { page=arg.isBlank()?1:Integer.parseInt(arg); } catch (NumberFormatException e) { throw new IOException("E_PAGE"); }
                    int pages=Math.max(1,Math.ceilDiv(n.addresses.size(),32));
                    if (page<1 || page>pages) throw new IOException("E_PAGE");
                    return page+"/"+pages+"\n"+String.join("\n",n.addresses.subList((page-1)*32,Math.min(page*32,n.addresses.size())));
                }
                case "sources" -> { return String.join("\n",n.sources.keySet()); }
                case "data" -> n.directory(m,arg);
                case "watch" -> {
                    if (!n.collecting || n.sources.size()>=32) throw new IOException("E_COLLECTOR_LIMIT");
                    var device=n.resolve(m,arg);
                    n.sources.put(arg,NetworkIdentity.mac(device)); n.bind(m);
                }
                case "clear" -> { n.sources.clear(); n.disconnect(); }
                case "train" -> {
                    int rounds;
                    try { rounds=Integer.parseInt(arg); } catch (NumberFormatException ex) { throw new IOException("E_EPOCHS"); }
                    n.refresh(m);
                    if (rounds<1 || rounds>4096 || n.rate==0 || n.model.samples.stream().noneMatch(s->!s.operation().equals("sequence")))
                        throw new IOException("E_TRAIN_INPUT");
                    n.key=""; n.model.train(rounds);
                }
                case "deploy" -> {
                    n.refresh(m);
                    if (n.model.remaining>0 || n.model.learned()==0 || n.rate==0) throw new IOException("E_MODEL");
                    n.key=UUID.randomUUID().toString();
                    return n.key;
                }
                default -> throw new IOException("E_OPERATION");
            }
        } else if (c.kind().inference()) {
            switch (action) {
                case "connect" -> {
                    if (n.order.active()) throw new IOException("E_BUSY");
                    var parts=arg.split(" ",2);
                    if (parts.length!=2) throw new IOException("E_ENDPOINT");
                    int endpoint=LoomPing.ipv4(parts[0]);
                    var remote=node(m,endpoint);
                    if (remote.kind()!=Kind.EQUIPMENT || parts[1].isBlank() || !parts[1].equals(remote.service().key)) throw new IOException("E_API_KEY");
                    n.endpoint=endpoint; n.credential=parts[1];
                }
                case "submit" -> { var server=n.server(m); n.order.submit(arg,c.getLevel().getGameTime(),server.model); n.event(1); }
                case "cancel" -> n.order.cancel();
                default -> throw new IOException("E_OPERATION");
            }
        } else throw new IOException("E_OPERATION");
        return n.summary();
    }
    private void directory(LoomMachine m,String dir) throws IOException {
        LoomVolume.requireTextTarget(dir+"/sample");
        var location=m.mount(dir);
        location.volume().mkdir(location.name(),true);
        path=dir;
    }
    public void recover(ItemStack stack) { if (!stack.isEmpty()) order.add(stack,1); }
    public static void drop(List<ItemStack> list,ItemStack sample,long count) {
        if (count<=0 || sample.isEmpty()) return;
        if (count>sample.getMaxStackSize()*64L) { list.add(StockParcel.pack(sample,count)); return; }
        while (count>0) {
            int n=(int)Math.min(count,sample.getMaxStackSize());
            list.add(sample.copyWithCount(n)); count-=n;
        }
    }
    public void drops(List<ItemStack> drops) { order.drops(drops); }
    public void clear() { disconnect(); order.reserved.clear(); order.delivery.clear(); order.prediction=null; order.work=0; }
    CompoundTag save(HolderLookup.Provider reg) {
        var t=new CompoundTag();
        t.putString("key",key); t.putString("credential",credential); t.putInt("endpoint",endpoint);
        t.putString("path",path); t.putBoolean("collecting",collecting); t.putLong("serial",serial);
        var links=new CompoundTag(); sources.forEach(links::putLong); t.put("sources",links);
        t.put("model",model.save(reg)); t.put("order",order.save(reg)); return t;
    }
    void load(CompoundTag t,HolderLookup.Provider reg) {
        unload(); sources.clear(); key=t.getString("key"); credential=t.getString("credential"); endpoint=t.getInt("endpoint");
        if (t.contains("path")) path=t.getString("path");
        collecting=t.getBoolean("collecting"); serial=t.getLong("serial");
        var links=t.getCompound("sources"); for (var k:links.getAllKeys()) sources.put(k,links.getLong(k));
        model.load(t.getCompound("model"),reg); order.load(t.getCompound("order"),reg);
    }
}
