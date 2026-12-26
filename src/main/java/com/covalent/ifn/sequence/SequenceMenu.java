package com.covalent.ifn.sequence;
import appeng.menu.*;
import appeng.menu.slot.AppEngSlot;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.core.Direction;

public final class SequenceMenu extends AEBaseMenu {
    public static final MenuType<SequenceMenu> TYPE=MenuTypeBuilder.create(SequenceMenu::new,SequenceMachine.class)
        .withMenuTitle(m->m.getBlockState().getBlock().getName()).buildUnregistered(ResourceLocation.parse("ifn:sequence"));
    public final SequenceMachine machine;
    @GuiSync(10) public int mapping;
    @GuiSync(11) public int faceCount;
    @GuiSync(12) public int energy;
    @GuiSync(13) public int delay;
    @GuiSync(14) public boolean ready;
    @GuiSync(15) public boolean canConfigure;
    @GuiSync(16) public int batch;
    @GuiSync(17) public int batchLimit;
    @GuiSync(18) public boolean batchConfigurable;

    @GuiSync(19) public boolean collapsed;
    @GuiSync(20) public int lightningDue;
    @GuiSync(21) public boolean finalPulse;
    @GuiSync(22) public int available;

    public void cycleBatch(boolean backwards) {
        sendClientAction("batch", Math.floorMod(batch + (backwards ? -1 : 1), batchLimit + 1));
    }

    public SequenceMenu(MenuType<SequenceMenu> type,int id,Inventory inv,SequenceMachine m){
        super(type,id,inv,m);machine=m;
        registerClientAction("batch", Integer.class, value -> {
            if (stillValid(getPlayer())) machine.selectBatch(value);
        });
        registerClientAction("face",Integer.class,i->{if(stillValid(getPlayer()) && getPlayer().distanceToSqr(m.getBlockPos().getCenter())<=64)m.configure(i);});
        if (m.collapseSlot() != null) {
            var slot = new AppEngSlot(m.collapseSlot(), 0) {
                private boolean editable() { return isServerSide() ? machine.batchConfigurable() : batchConfigurable; }
                @Override public boolean mayPickup(net.minecraft.world.entity.player.Player player) {
                    return editable() && super.mayPickup(player);
                }
                @Override public boolean mayPlace(net.minecraft.world.item.ItemStack item) {
                    return editable() && super.mayPlace(item);
                }
            };
            slot.setEmptyTooltip(() -> java.util.List.of(net.minecraft.network.chat.Component.translatable("gui.ifn.sequence.collapse")));
            addSlot(slot, SlotSemantics.UPGRADE);
        } else if (!m.kind().lightning()) {
            for(int i=0;i<m.getUpgrades().size();i++)addSlot(new AppEngSlot(m.getUpgrades(),i),SlotSemantics.UPGRADE);
        }
        createPlayerInventorySlots(inv);
    }
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player){
        return super.stillValid(player) && !machine.isRemoved() && player.distanceToSqr(machine.getBlockPos().getCenter())<=64;
    }
    public void face(int i){sendClientAction("face",i);}
    public void broadcastChanges(){if(isServerSide()){
        collapsed = machine.collapsed();
        finalPulse = machine.finalPulse();
        lightningDue = machine.lightningDue();
        available = machine.available();
        batch=machine.displayedBatch();batchLimit=machine.parallelLimit();batchConfigurable=machine.batchConfigurable();canConfigure=machine.canConfigure();ready=machine.ready();energy=machine.getEnergyStored();faceCount=machine.faces();delay=machine.remainingTicks();mapping=0;for(var d:Direction.values())mapping|=machine.physical(d)<<(3*d.ordinal());}super.broadcastChanges();}
}
