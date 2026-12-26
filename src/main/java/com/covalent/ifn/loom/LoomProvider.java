package com.covalent.ifn.loom;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.*;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.pool.PoolIp;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.util.*;

public final class LoomProvider implements ICraftingProvider {
    private final FactoryRouterBlockEntity router;
    private final Map<String,LoomScriptModule> modules=new LinkedHashMap<>();
    private List<IPatternDetails> visible=List.of();
    private PoolControllerBlockEntity pool;
    private LoomOrder job;
    private CompoundTag unreadable;
    private String last="";
    private long refreshAt;
    private final com.covalent.ifn.workshop.WorkshopBridge workshops;
    public com.covalent.ifn.workshop.WorkshopBridge workshops() { return workshops; }
    public LoomProvider(FactoryRouterBlockEntity router) {
        this.router=router;
        workshops = new com.covalent.ifn.workshop.WorkshopBridge(router);
    }

    public void publish(LoomMachine host,String path,Player player) throws IOException {
        owner(host,player);
        host.status().requireReady();
        var file=host.mount(path);
        String source=file.volume().read(file.name());
        if(source==null) throw new IOException("E_NOENT "+path);
        var old=modules.get(path);
        if(old==null && modules.size()>=16) throw new IOException("E_MODULE_LIMIT");
        var boot=FactoryDiskItem.id(host.drive().getInternalInventory().getStackInSlot(0));
        var sample=player.getMainHandItem();
        var program=LoomProgram.compile(source);
        if(program.exports().stream().noneMatch(LoomProgram.Export::sample)) sample=ItemStack.EMPTY;
        var module=LoomScriptModule.build(path,source,host.panel().machine(),boot,file.id(),
                old!=null && old.source().equals(source) && old.mounted(host) && ItemStack.isSameItemSameComponents(sample,old.sample())
                        ?old.revision():UUID.randomUUID(),player.getUUID(),sample,router.getLevel().registryAccess());
        var targets=new ArrayList<LoomScriptModule.Entry>();
        modules.values().stream().filter(m->m!=old && m.machine().equals(host.panel().machine())).forEach(m->targets.addAll(m.entries()));
        for(var entry:module.entries()) {
            for(var prior:targets) if(prior.export().item()==entry.export().item() && (!prior.export().exact()
                    || !entry.export().exact() || prior.pattern().target().equals(entry.pattern().target())))
                throw new IOException("E_TARGET_CONFLICT "+entry.pattern().target().getId());
            targets.add(entry);
        }
        modules.put(path,module); router.setChanged(); update(host);
    }
    public void unpublish(LoomMachine host,String path,Player player) throws IOException {
        owner(host,player);
        var module=modules.get(path);
        if(module==null || !module.machine().equals(host.panel().machine())) throw new IOException("E_NO_MODULE");
        modules.remove(path); router.setChanged(); update(host);
    }
    private void owner(LoomMachine host,Player player) throws IOException {
        if(!host.canWrite(player.getUUID()) && !(player.containerMenu instanceof com.covalent.ifn.menu.FactoryLoomShellMenu shell && shell.authorized(host))) throw new IOException("E_PERM");
        if(unreadable!=null) throw new IOException("E_LOOM_DATA");
    }
    public String status() {
        var lines=new ArrayList<String>();
        if(unreadable!=null) lines.add(LoomFault.tagged("E_LOOM_DATA"));
        for(var m:modules.values()) for(var e:m.entries())
            lines.add((visible.contains(e.pattern())?"online ":"offline ")+e.pattern().target().getId()+" · "+m.path()+"#"+e.export().handler());
        if(job!=null) lines.addFirst(job.id+" "+job.state+" "+job.detail+" · pc "+job.pc+" · input "+job.input+" · transit "+job.transit+" · output "+job.output+" "+job.message);
        if(!last.isEmpty()) lines.add(last);
        return lines.isEmpty()?"0":String.join("\n",lines);
    }
    public void finishDelivery(LoomMachine host,Player player,String id) throws IOException {
        owner(host,player);
        if(job==null || !job.id.toString().equals(id) || !job.module.mounted(host)
                || !job.state.equals("DELIVER")) throw new IOException("E_ORDER");
        var target=job.entry.pattern().target();
        var held=player.getMainHandItem();
        if(job.output.getOrDefault(target,0L)>0 || !target.equals(AEItemKey.of(held))) throw new IOException("E_DELIVERY_ITEM");
        held.shrink(1);player.getInventory().setChanged();
        job.output.put(target,1L);router.setChanged();
    }
    public void recover(LoomMachine host,Player player,String id) throws IOException {
        owner(host,player);
        if(job==null || !job.id.toString().equals(id) || !job.module.machine().equals(host.panel().machine())) throw new IOException("E_ORDER");
        var stacks=new ArrayList<ItemStack>(); job.drops(stacks);
        last="recovered "+job.id;job=null;router.setChanged();
        for(var stack:stacks) player.getInventory().placeItemBackInInventory(stack);
    }
    public List<IPatternDetails> getAvailablePatterns() { return pool==null?visible:List.of(); }
    public List<IPatternDetails> forPool(PoolControllerBlockEntity head) { return head==pool?visible:List.of(); }
    public boolean isBusy() { return job!=null || unreadable!=null; }
    public int reservedBytes(LoomMachine host) {
        if (job == null || !job.state.equals("RUN") || !job.module.mounted(host)
                || job.entry.requiredBytes() > host.memory()) return 0;
        return job.entry.requiredBytes() - com.covalent.ifn.factory.FactoryNumbers.MEMORY_BASE_USED;
    }
    public boolean pushPattern(IPatternDetails pattern,KeyCounter[] inputs) {
        return accept(pattern,inputs,null);
    }
    public boolean accept(IPatternDetails pattern,KeyCounter[] inputs,PoolControllerBlockEntity from) {
        if(isBusy() || from!=pool || !visible.contains(pattern)) return false;
        try {
            var host=LoomMachine.at(router);
            var grid=host.mainGrid();
            if(grid==null || !host.status().ready() || PoolIp.findPoolController(router)!=from) return false;
            var anchor=LoomOrder.anchor(grid);
            if(anchor==null) return false;
            for(var module:modules.values()) if(module.mounted(host)) for(var entry:module.entries()) {
                if(!entry.pattern().equals(pattern) || host.memory()-ScriptJobs.reservedBytes(host)-router.hardware().shellBytes()<entry.requiredBytes()) continue;
                var offered=new KeyCounter();
                for(var item:inputs) offered.addAll(item);
                offered.removeZeros();
                if(offered.size()!=entry.pattern().materials().size()) return false;
                for(var e:entry.pattern().materials().entrySet()) if(offered.get(e.getKey())!=e.getValue()) return false;
                UUID session=LoomSession.enter(router.getLevel().getServer(),null);
                job=new LoomOrder(UUID.randomUUID(),module,entry,anchor.getLevel().dimension().location().toString(),anchor.getBlockPos());
                job.sessionId=session;
                job.anchorId=anchor.getData(com.covalent.ifn.registry.IfnAttachments.LOOM_NETWORK_ANCHOR);
                anchor.setChanged();
                job.input.putAll(entry.pattern().materials());
                router.setChanged();return true;
            }
        } catch(IOException offline) { return false; }
        return false;
    }
    private void update(LoomMachine host) {
        var next=new ArrayList<IPatternDetails>();
        var nextPool=host==null?null:PoolIp.findPoolController(router);
        if(host!=null && router.getMainNode().isActive() && host.status().ready())
            for(var module:modules.values()) if(module.mounted(host)) for(var e:module.entries())
                if(host.memory()>=e.requiredBytes()) next.add(e.pattern());
        boolean changed = workshops.refresh(host != null && router.getMainNode().isActive() && host.status().ready() ? host : null);
        next.addAll(workshops.patterns());
        if(!changed && next.equals(visible) && nextPool==pool) return;
        var oldPool=pool;
        pool=nextPool; visible=List.copyOf(next);
        if(oldPool!=null && oldPool!=pool) oldPool.loomPrograms().remove(this);
        if(pool!=null) pool.loomPrograms().changed(this);
        ICraftingProvider.requestUpdate(router.getMainNode());
    }
    public void detach() { update(null); }
    public void tick() {
        workshops.flush();
        if(unreadable!=null) return;
        if (modules.isEmpty() && job == null && visible.isEmpty() && !workshops.active()
                && !router.getBlockState().getValue(com.covalent.ifn.factory.FactoryPartBlock.FORMED)) return;
        long now=router.getLevel().getGameTime();
        boolean refresh=now>=refreshAt;
        if(!refresh && (job==null || job.state.equals("FAILED") || job.state.equals("DONE"))) return;
        LoomMachine host;
        try { host=LoomMachine.at(router); }
        catch(IOException offline) {
            if(refresh) { update(null);refreshAt=now+20; }
            if(job!=null && (job.state.equals("RUN") || job.state.equals("DELIVER")))
                job.detail="WAIT_HARDWARE " + LoomFault.OFFLINE.code;
            return;
        }
        if(refresh) { update(host);refreshAt=now+20; }
        if(job==null || job.state.equals("FAILED") || job.state.equals("DONE")) return;
        try {
            var hardware = host.status();
            var fault = hardware.fault();
            if (fault == null && !job.module.mounted(host)) fault = LoomFault.CHANGED;
            if (fault == null && hardware.memory() - router.hardware().shellBytes() < job.entry.requiredBytes())
                fault = LoomFault.ALLOCATION;
            if (fault != null) {
                job.detail = "WAIT_HARDWARE " + fault.code;
                return;
            }
            IGrid grid=host.mainGrid();
            if(grid==null || !job.onOriginalGrid(grid)) { job.detail="WAIT_NETWORK";return; }
            List<LoomCompute.Source> sources=job.state.equals("RUN") ? host.compute().selected() : List.of();
            job.sessionId=LoomSession.enter(router.getLevel().getServer(),job.sessionId);
            job.step(host,grid,sources);
            if(job.state.equals("DONE") && job.input.isEmpty() && job.transit.isEmpty() && job.output.isEmpty()) {
                last="delivered "+job.entry.pattern().target().getId()+" · "+job.id+" "+job.message;job=null;
            }
            router.setChanged();
        } catch(IOException | RuntimeException ex) {
            job.state="FAILED"; job.detail=LoomFault.tagged(ex.getMessage());
            router.setChanged();
        }
    }
    public CompoundTag save(HolderLookup.Provider registry) {
        if(unreadable!=null) return unreadable.copy();
        var tag=new CompoundTag();var list=new ListTag();
        for(var module:modules.values()) list.add(module.save(registry));
        tag.put("modules",list);tag.putString("last",last);
        if(job!=null) tag.put("job",job.save(registry));
        return tag;
    }
    public void load(CompoundTag tag,HolderLookup.Provider registry) {
        modules.clear();job=null;unreadable=null;refreshAt=0;
        try {
            for(var raw:tag.getList("modules",Tag.TAG_COMPOUND)) {
                var module=LoomScriptModule.load((CompoundTag)raw,registry);
                modules.put(module.path(),module);
            }
            if(tag.contains("job")) job=LoomOrder.load(tag.getCompound("job"),registry);
            last=tag.getString("last");
        } catch(IOException | RuntimeException e) {
            unreadable=tag.copy();modules.clear();job=null;
            com.mojang.logging.LogUtils.getLogger().error("Unable to load Loom program on {}",router.getBlockPos(),e);
        }
    }
    public void drops(List<ItemStack> drops) { if(job!=null) job.drops(drops); }
    public void clear() { modules.clear();job=null;last="";router.hardware().invalidate();detach(); }
}
