package com.covalent.ifn.item;

import appeng.api.config.*;
import appeng.api.features.IGridLinkableHandler;
import appeng.api.networking.IGrid;
import appeng.core.definitions.AEItems;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.menu.locator.ItemMenuHostLocator;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.pool.PoolConnectorBlockEntity;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

public final class FactoryWirelessTerminal extends WirelessTerminalItem {
    public FactoryWirelessTerminal(){super(()->160000,new Item.Properties().stacksTo(1));}
    public MenuType<?> getMenuType(){return FactoryLoomShellMenu.TYPE;}
    public Host getMenuHost(Player player,ItemMenuHostLocator locator,BlockHitResult hit){return new Host(this,player,locator);}
    private static CompoundTag data(ItemStack stack){return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
    public static long mac(ItemStack stack){return data(stack).getLong("mac");}
    public static final IGridLinkableHandler LINK=new IGridLinkableHandler(){
        public boolean canLink(ItemStack s){return s.getItem() instanceof FactoryWirelessTerminal;}
        public void link(ItemStack s,GlobalPos pos){WirelessTerminalItem.LINKABLE_HANDLER.link(s,pos);
            var t=data(s);if(!t.contains("mac"))t.putLong("mac",DeviceAddress.randomMac());t.remove("ip");s.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}
        public void unlink(ItemStack s){WirelessTerminalItem.LINKABLE_HANDLER.unlink(s);var t=data(s);t.remove("ip");s.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}
    };
    @Override public InteractionResult useOn(UseOnContext ctx){
        var p=ctx.getPlayer();var s=ctx.getItemInHand();
        if(p!=null && p.isShiftKeyDown() && ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof appeng.blockentity.networking.WirelessAccessPointBlockEntity) {
            if(!ctx.getLevel().isClientSide)LINK.link(s,GlobalPos.of(ctx.getLevel().dimension(),ctx.getClickedPos()));
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }
        if(p!=null && p.isShiftKeyDown() && ctx.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND) {
            var other=p.getOffhandItem();var t=data(s);var card=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(PoolConnectorBlockEntity.BRIDGE_CARD);
            if(card.isPresent() && other.is(card.get()) && !t.getBoolean("quantum")) {
                if(!ctx.getLevel().isClientSide){other.shrink(1);t.putBoolean("quantum",true);s.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}return InteractionResult.SUCCESS;
            }
            if(t.getBoolean("quantum") && !t.contains("pair") && appeng.blockentity.qnb.QuantumBridgeBlockEntity.isValidEntangledSingularity(other)){
                if(!ctx.getLevel().isClientSide){t.put("pair",other.copyWithCount(1).save(ctx.getLevel().registryAccess()));other.shrink(1);s.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}return InteractionResult.SUCCESS;
            }
            if(other.isEmpty() && t.getBoolean("quantum") && card.isPresent()){
                if(!ctx.getLevel().isClientSide){if(t.contains("pair")){p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.parseOptional(ctx.getLevel().registryAccess(),t.getCompound("pair")));t.remove("pair");}
                    else{p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(card.get()));t.remove("quantum");}s.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}return InteractionResult.SUCCESS;
            }
        }
        return super.useOn(ctx);
    }
    @Override public void inventoryTick(ItemStack stack,net.minecraft.world.level.Level level,net.minecraft.world.entity.Entity entity,int slot,boolean selected){
        super.inventoryTick(stack,level,entity,slot,selected);
        if(!level.isClientSide && entity instanceof ServerPlayer && (level.getGameTime()+slot)%80==0 && getLinkedPosition(stack)!=null)
            updateLease(stack,getLinkedGrid(stack,level,null));
    }
    public static void clearLease(ItemStack stack) {
        var tag = data(stack);
        tag.remove("ip");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static int updateLease(ItemStack stack,IGrid grid){
        var tag=data(stack);
        long mac=tag.getLong("mac");
        if(mac==0 && grid!=null){mac=DeviceAddress.randomMac();tag.putLong("mac",mac);}
        int address=0;
        if(grid!=null && mac!=0)for(var node:grid.getMachineNodes(DhcpBlockEntity.class)){
            if(node.isActive() && node.getOwner() instanceof DhcpBlockEntity dhcp){address=dhcp.mobileLease(mac);if(address!=0)break;}
        }
        if(address != tag.getInt("ip") || mac != data(stack).getLong("mac")){
            tag.putInt("ip",address);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        }
        return address;
    }
    public static final class Host extends WirelessTerminalMenuHost<FactoryWirelessTerminal> {
        public static final int MEMORY=1024, STORAGE=1024;
        public Host(FactoryWirelessTerminal item,Player p,ItemMenuHostLocator l){super(item,p,l,(player,sub)->{});}
        public long mac(){return data(getItemStack()).getLong("mac");}
        public int ip(){return data(getItemStack()).getInt("ip");}
        public IGrid network(){
            if(!isValid() || !(getPlayer() instanceof ServerPlayer player))return null;
            var stack=getItemStack();var grid=getItem().getLinkedGrid(stack,player.level(),null);
            if(grid==null || !getItem().hasPower(player,1,stack) && !player.isCreative())return null;
            var node=getActionableNode();
            if(node!=null && node.isActive() && node.getGrid()==grid)return grid;
            var t=data(stack);
            if(!t.getBoolean("quantum") || !t.contains("pair"))return null;
            var singularity=ItemStack.parseOptional(player.registryAccess(),t.getCompound("pair"));
            long key=singularity.getOrDefault(appeng.api.ids.AEComponents.ENTANGLED_SINGULARITY_ID,0L);
            if(key!=0) for(var q:grid.getMachines(appeng.blockentity.qnb.QuantumBridgeBlockEntity.class))
                if(q.isFormed() && q.isPowered() && q.getQEFrequency()==key)return grid;
            return null;
        }
        public int lease(IGrid grid){return updateLease(getItemStack(),grid);}
        public String hosts(){return data(getItemStack()).getString("knownHosts");}
        public void remember(int address){
            var names=new java.util.LinkedHashSet<String>();
            names.add("root@"+DeviceAddress.text(address));
            for(String line:hosts().split("\\n"))if(!line.isBlank())names.add(line);
            StringBuilder disk=new StringBuilder();
            for(String line:names){
                if(disk.length()+line.length()+1>STORAGE)break;
                disk.append(line).append('\n');
            }
            var stack=getItemStack();var t=data(stack);t.putString("knownHosts",disk.toString());
            stack.set(DataComponents.CUSTOM_DATA,CustomData.of(t));
        }
        @Override protected double getPowerDrainPerTick(){
            double normal=super.getPowerDrainPerTick();
            return normal>0?normal:data(getItemStack()).getBoolean("quantum")?2:0;
        }
    }
}
