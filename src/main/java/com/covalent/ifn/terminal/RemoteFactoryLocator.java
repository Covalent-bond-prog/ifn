package com.covalent.ifn.terminal;

import appeng.menu.AEBaseMenu;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.locator.MenuLocators;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.item.FactoryWirelessTerminal;
import com.covalent.ifn.loom.LoomLogin;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.io.IOException;

@EventBusSubscriber(modid=IfnMod.MODID)
public final class RemoteFactoryLocator implements MenuHostLocator {
    private final int slot;
    private FactoryWirelessTerminal.Host terminal;
    private FactoryRouterBlockEntity target;
    private RemoteFactoryLocator(int slot){this.slot=slot;}
    public static void register(){
        MenuLocators.register(RemoteFactoryLocator.class,(l,buf)->buf.writeVarInt(l.slot),buf->new RemoteFactoryLocator(buf.readVarInt()));
    }
    public static RemoteFactoryLocator forPlayer(Player player){
        var session=LoomLogin.session(player.getUUID());
        if(session==null)return null;
        for(int slot=0;slot<player.getInventory().getContainerSize();slot++){
            var stack=player.getInventory().getItem(slot);
            if(stack.getItem() instanceof FactoryWirelessTerminal && FactoryWirelessTerminal.mac(stack)==session.terminal()){
                var locator=new RemoteFactoryLocator(slot);
                if(locator.resolve(player)!=null)return locator;
            }
        }
        return null;
    }
    public appeng.menu.locator.ItemMenuHostLocator phone(){return MenuLocators.forInventorySlot(slot);}
    private FactoryRouterBlockEntity resolve(Player player){
        if(slot<0 || slot>=player.getInventory().getContainerSize())return null;
        if(player.level().isClientSide){
            if(target==null){
                target=new FactoryRouterBlockEntity(BlockPos.ZERO,IfnBlocks.FACTORY_ROUTER_L3.get().defaultBlockState());
                target.setLevel(player.level());
            }
            return target;
        }
        var session=LoomLogin.session(player.getUUID());
        if(session==null)return null;
        if(terminal==null && player.getInventory().getItem(slot).getItem() instanceof FactoryWirelessTerminal item)
            terminal=item.getMenuHost(player,phone(),null);
        if(terminal==null || !terminal.isValid() || terminal.mac()!=session.terminal())return null;
        try{
            var current=LoomLogin.find(terminal.network(),session.address());
            if(target!=null && current!=target || !LoomMachine.at(current).panel().machine().equals(session.machine()))return null;
            target=current;
            return current;
        }catch(IOException e){return null;}
    }
    public <T> T locate(Player player,Class<T> expected){
        var router=resolve(player);
        return expected.isInstance(router)?expected.cast(router):null;
    }
    public static boolean valid(AEBaseMenu menu,Player player){
        return !(menu.getLocator() instanceof RemoteFactoryLocator l) || l.resolve(player)==menu.getTarget();
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Pre event){
        var p=event.getEntity();
        if(p.level().isClientSide || !(p.containerMenu instanceof AEBaseMenu menu) || !(menu.getLocator() instanceof RemoteFactoryLocator l))return;
        if(l.resolve(p)==null){p.closeContainer();return;}
        l.terminal.tick();
        if(!l.terminal.isValid())p.closeContainer();
    }
}
