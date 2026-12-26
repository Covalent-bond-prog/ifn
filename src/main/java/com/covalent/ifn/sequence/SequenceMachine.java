package com.covalent.ifn.sequence;

import appeng.api.config.*;
import appeng.api.inventories.InternalInventory;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import appeng.util.inv.filter.IAEItemFilter;
import appeng.api.networking.GridFlags;
import appeng.api.upgrades.*;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.core.definitions.AEItems;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.registry.*;
import com.covalent.ifn.workshop.WorkshopController;
import com.covalent.ifn.workshop.WorkshopController.AssemblyBoost;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.energy.IEnergyStorage;
import java.util.*;

public final class SequenceMachine extends AENetworkedBlockEntity implements IFactoryDevice,IEnergyStorage,IUpgradeableObject,InternalInventoryHost {
    private final AppEngInternalInventory collapseSlot;
    private boolean unpaidStep;
    private int pulsePaid;
    private boolean finalFlash;
    private final IUpgradeInventory cards;
    private final int[] map=new int[6];
    private final List<SequenceRecipes.Step> prefix=new ArrayList<>();
    private int energy,delay,outFace,partialCount;
    private int selectedBatch;
    private int batch = 1;
    private int outputRemaining;
    private SequenceRecipes.Step partial;
    private boolean assembling;
    private ResourceLocation pending;
    private ItemStack output=ItemStack.EMPTY;
    private long animationStart,animationEnd;
    private int phaseTicks;
    private boolean motionPaused;
    private BlockPos motionCore;
    private BlockPos workshop;
    private long clientMotionEnd;
    private int clientDuration;
    private boolean clientAssembly;
    private long shapeTick=Long.MIN_VALUE;
    private long nextVisualCheck = Long.MIN_VALUE;
    private List<BlockPos> group=List.of();
    private final IItemHandler[] ports=new IItemHandler[6];
    public SequenceMachine(BlockPos pos,BlockState state) {
        super(IfnBlockEntities.SEQUENCE.get(),pos,state);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(1);
        cards=UpgradeInventories.forMachine(state.getBlock(),4,this::setChanged);
        collapseSlot = kind() == SequenceBlock.Kind.OVERLOAD ? new AppEngInternalInventory(this, 1, 1, new IAEItemFilter() {
            @Override public boolean allowInsert(InternalInventory inv, int index, ItemStack stack) {
                return idle() && LightningPower.collapse(stack);
            }
            @Override public boolean allowExtract(InternalInventory inv, int index, int amount) {
                return idle();
            }
        }) : null;
    }

    @Override public void saveChangedInventory(AppEngInternalInventory inventory) { setChanged(); }
    public InternalInventory collapseSlot() { return collapseSlot; }
    public boolean collapsed() { return collapseSlot != null && LightningPower.collapse(collapseSlot.getStackInSlot(0)); }
    public boolean finalPulse() { return !unpaidStep && pending != null && !assembling; }
    public int lightningDue() {
        if (!kind().lightning() || !unpaidStep && !finalPulse()) return 0;
        return kind().lightningCost(finalPulse()) - pulsePaid;
    }
    public SequenceBlock.Kind kind(){return ((SequenceBlock)getBlockState().getBlock()).kind;}
    private SequenceBlock.Kind at(BlockPos p){
        if(!level.isLoaded(p)) return null;
        return level.getBlockState(p).getBlock() instanceof SequenceBlock b?b.kind:null;
    }
    public List<BlockPos> structure() {
        if(level==null)return List.of();
        long now=level.getGameTime();
        if(now==shapeTick) return group;
        shapeTick=now;var kind=kind();
        if(kind.matrix()) {
            group=List.of();
            for(var p:BlockPos.betweenClosed(worldPosition.offset(-1,-1,-1),worldPosition.offset(1,1,1))) {
                if(at(p)!=SequenceBlock.Kind.OVERLOAD)continue;
                var parts=new ArrayList<BlockPos>();parts.add(p.immutable());boolean valid=true;
                for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
                    if(x==0 && y==0 && z==0)continue;
                    var pos=p.offset(x,y,z);var expected=(Math.abs(x)+Math.abs(y)+Math.abs(z))%2==1?SequenceBlock.Kind.FRAME:SequenceBlock.Kind.SUPPLY;
                    if(at(pos)!=expected)valid=false;parts.add(pos);
                }
                if(valid) {group=List.copyOf(parts);break;}
            }
        } else if(kind==SequenceBlock.Kind.UNIVERSAL) {
            var found=new TreeSet<BlockPos>();var todo=new ArrayDeque<BlockPos>();todo.add(worldPosition);found.add(worldPosition);
            while(!todo.isEmpty() && found.size()<=32) {
                var pos=todo.removeFirst();
                for(var dir:Direction.values()) {var n=pos.relative(dir);if(at(n)==kind && found.add(n))todo.add(n);}
            }
            group=List.of();
            if(found.size()>32){
                for(var p:found)if(level.getBlockEntity(p) instanceof SequenceMachine member){member.shapeTick=now;member.group=List.of();}
            }else{
                var parts=new ArrayList<>(found);BlockPos active=null;boolean conflict=false;
                for(var p:parts)if(level.getBlockEntity(p) instanceof SequenceMachine m && (m.partial!=null || !m.prefix.isEmpty() || !m.output.isEmpty())){
                    if(active!=null)conflict=true;
                    active=p;
                }
                if(!conflict){if(active!=null){parts.remove(active);parts.addFirst(active);}group=List.copyOf(parts);}
            }
        } else group=List.of(worldPosition);
        if(kind.logical())for(var p:group)if(level.getBlockEntity(p) instanceof SequenceMachine m){m.shapeTick=now;m.group=group;}
        return group;
    }
    public SequenceMachine controller() {
        var list=structure();
        return !list.isEmpty() && level.getBlockEntity(list.getFirst()) instanceof SequenceMachine core?core:null;
    }
    public String factoryDeviceName(){return getBlockState().getBlock().getName().getString();}
    public boolean needsFactoryAddress(){return controller()==this;}
    public IUpgradeInventory getUpgrades(){return cards;}
    public int faces(){return kind()==SequenceBlock.Kind.UNIVERSAL?structure().size():kind().faces;}
    public int physical(Direction side){return side==null?0:map[side.ordinal()];}
    public boolean canConfigure() {
        return !kind().logical() && idle();
    }

    public void bindWorkshop(BlockPos pos) { workshop = pos.immutable(); }

    private AssemblyBoost boost() {
        if (workshop == null || level == null || !level.isLoaded(workshop)
                || !(level.getBlockEntity(workshop) instanceof WorkshopController controller)) return AssemblyBoost.NONE;
        return controller.boostFor(structure());
    }

    private int baseLimit() {
        return kind() == SequenceBlock.Kind.UNIVERSAL ? faces() : kind().maxParallel;
    }

    private int boostedLimit(int base, int extra) {
        if (base == 0) return 0;
        return Math.min(64, base + extra) * (collapsed() ? LightningPower.COLLAPSE_FACTOR : 1);
    }

    public int parallelLimit() {
        return boostedLimit(baseLimit(), boost().parallel());
    }

    private boolean overLimit() {
        int base = baseLimit();
        return batch > base && batch > boostedLimit(base, boost().parallel());
    }

    private boolean idle() {
        return partial == null && prefix.isEmpty() && !working() && output.isEmpty();
    }

    public boolean batchConfigurable() { return idle() && controller() == this; }
    public int displayedBatch() { return idle() ? Math.min(selectedBatch, parallelLimit()) : batch; }

    public void selectBatch(int n) {
        if (batchConfigurable() && n >= 0 && n <= parallelLimit()) {
            selectedBatch = n;
            setChanged();
        }
    }

    public void configure(int side) {
        if(side<0 || side>=6 || !canConfigure())return;
        int next=(map[side]+1)%(faces()+1);

        if(map[side]==0){
            for(int label=1;label<=faces();label++){
                boolean used=false;
                for(int existing:map)if(existing==label)used=true;
                if(!used){next=label;break;}
            }
        }
        for(int i=0;i<6;i++)if(next!=0 && map[i]==next)map[i]=map[side];
        map[side]=next;setChanged();
    }
    public boolean ready(){
        if(controller()!=this)return false;
        if(kind().lightning()) {
            if (!LightningPower.online(this)) return false;
            if (kind() == SequenceBlock.Kind.LIGHTNING) {
                return workshop != null && level.isLoaded(workshop)
                        && level.getBlockEntity(workshop) instanceof WorkshopController hall && hall.lightningReady(this);
            }
        }
        if(kind().logical())return true;
        for(int n=1;n<=faces();n++){boolean found=false;for(int f:map)if(f==n)found=true;if(!found)return false;}
        return true;
    }
    private int speed(int ticks) {
        if (ticks == 0) return 0;
        int rate = (100 + boost().speedPercent()) << cards.getInstalledUpgrades(AEItems.SPEED_CARD);
        return (ticks * 100 + rate - 1) / rate;
    }
    @Override public boolean triggerEvent(int id,int data){
        if(id==47 && level!=null){
            long now=level.getGameTime();
            if(now>=animationEnd)animationStart=now;
            animationEnd=animationStart+10*((now-animationStart)/10+1);
            return true;
        }
        return super.triggerEvent(id,data);
    }
    public float spin(float partial){
        if(level==null || level.getGameTime()>=animationEnd)return 0;
        long elapsed=level.getGameTime()-animationStart;
        return (elapsed%10+partial)*36;
    }
    private void startMotion(int ticks) {
        phaseTicks = delay = ticks;
        if (ticks > 0) markForClientUpdate();
    }

    public SequenceMachine motionSource() {
        if (!kind().logical()) return this;
        if (!getBlockState().getValue(SequenceStructureBlock.FORMED) || motionCore == null) return null;
        if (motionCore.equals(worldPosition)) return this;
        return level.getBlockEntity(motionCore) instanceof SequenceMachine source ? source : null;
    }

    public float motionProgress(float partialTick) {
        if (clientDuration <= 0) return -1;
        float remaining = clientMotionEnd - level.getGameTime() - partialTick;
        return remaining <= 0 ? -1 : Math.clamp(1 - remaining / clientDuration, 0, 1);
    }

    public boolean assemblyMotion() { return clientAssembly; }

    @Override
    protected void writeToStream(RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeNullable(motionCore, (buf, pos) -> buf.writeBlockPos(pos));
        boolean flash = kind().lightning() && animationEnd > level.getGameTime();
        boolean running = flash || !motionPaused && delay > 0;
        data.writeVarInt(running ? phaseTicks : 0);
        if (running) {
            data.writeLong(flash ? animationEnd : level.getGameTime() + delay);
            data.writeBoolean(flash ? finalFlash : assembling);
        }
        if (kind() == SequenceBlock.Kind.PIGMEE) {
            data.writeLong(animationEnd);
        }
    }

    @Override
    protected boolean readFromStream(RegistryFriendlyByteBuf data) {
        boolean needsMeshUpdate = super.readFromStream(data);
        motionCore = data.readNullable(buf -> buf.readBlockPos());
        clientDuration = data.readVarInt();
        if (clientDuration > 0) {
            clientMotionEnd = data.readLong();
            clientAssembly = data.readBoolean();
        }
        if (kind() == SequenceBlock.Kind.PIGMEE) {
            animationEnd = data.readLong();
            animationStart = animationEnd - 10;
        }
        return needsMeshUpdate;
    }
    public boolean working(){return unpaidStep || delay>0 || pending!=null;}

    private boolean pulse() {
        int due = lightningDue();
        int drawn = LightningPower.draw(this, due);
        if (drawn == 0) return false;
        setChanged();
        if (drawn < due) {
            pulsePaid += drawn;
            return false;
        }
        pulsePaid = 0;
        finalFlash = finalPulse();
        phaseTicks = finalFlash ? 14 : 8;
        animationEnd = level.getGameTime() + phaseTicks;
        markForClientUpdate();
        return true;
    }
    public int remainingTicks(){return delay;}
    private void fail() {unpaidStep=false;pulsePaid=0;energy=0;partial=null;partialCount=0;prefix.clear();pending=null;assembling=false;delay=0;outFace=0;batch=1;outputRemaining=1;output=new ItemStack(IfnItems.STRANGE_ASSEMBLY.get());setChanged();}
    private void advance(){
        if (unpaidStep) {
            if (!pulse()) return;
            unpaidStep = false;
        }
        if(pending==null || delay>0)return;
        var holder=level.getRecipeManager().byKey(pending).orElse(null);
        var recipe=holder!=null && holder.value() instanceof SequenceRecipes.Assembly a && a.supports(kind())?a:null;
        if(recipe==null || !recipe.steps().equals(prefix)) {fail();return;}
        if(!assembling) {
            if (kind().lightning()) {
                if (!pulse()) return;
            } else {
                if(energy<kind().cost * batch)return;
                energy-=kind().cost * batch;
                startMotion(speed(kind().assembly));
            }
            assembling=true;
        }
        if (delay != 0) return;
        output = recipe.getResultItem(level.registryAccess());
        int copies = batch;
        if (kind() == SequenceBlock.Kind.LIGHTNING) {
            for (int i = 0; i < batch; i++) if (level.random.nextInt(4) == 0) copies++;
        }
        outputRemaining = output.getCount() * copies;
        if (com.covalent.ifn.workshop.ServiceNode.watched(this) && !kind().lightning())
            com.covalent.ifn.workshop.ServiceNode.capture(this,prefix.stream()
                    .map(s->new ItemStack(s.item(),s.count())).toList(),output,"sequence",batch);
        outFace = recipe.output().face();
        pending = null;
        assembling = false;
        prefix.clear();
        if (kind() == SequenceBlock.Kind.OVERLOAD && com.covalent.ifn.registry.IfnBlocks.LIGHTNING
                && output.is(com.covalent.ifn.registry.IfnBlocks.OVERLOAD_ROOT.get().asItem())) {
            var parts = List.copyOf(structure());
            var products = new ArrayList<ItemStack>();
            addAdditionalDrops(level, worldPosition, products);
            clearContent();
            for (var part : parts) level.destroyBlock(part, false);
            var center = worldPosition.getCenter();
            level.explode(null, center.x, center.y, center.z, 0.0f, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
            if (level instanceof net.minecraft.server.level.ServerLevel server)
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                        center.x, center.y, center.z, 1, 0, 0, 0, 0);
            for (var product : products) net.minecraft.world.level.block.Block.popResource(level, worldPosition, product);
        }
        setChanged();
    }
    public ItemStack insert(int face,ItemStack stack,boolean simulate) {
        return insert(face, stack, stack.getCount(), simulate, false);
    }

    public ItemStack insertStep(int face, ItemStack stack, long remaining, boolean simulate) {
        return insert(face, stack, remaining, simulate, true);
    }

    private static boolean hasStoredContents(ItemStack stack) {
        return !stack.getOrDefault(appeng.api.ids.AEComponents.STORAGE_CELL_INV, List.of()).isEmpty();
    }

    private ItemStack insert(int face, ItemStack stack, long remaining, boolean simulate, boolean scripted) {
        if(stack.isEmpty() || hasStoredContents(stack) || !ready() || working() || !output.isEmpty() || overLimit()
                || com.covalent.ifn.factory.ChannelGate.blocksWork(getMainNode().getNode()))return stack;
        var recipes=SequenceRecipes.available(level.getRecipeManager());
        net.minecraft.world.item.crafting.RecipeHolder<SequenceRecipes.Assembly> match=null;
        var index=prefix.size();
        for(var holder:recipes){
            var recipe=holder.value();
            if(!recipe.supports(kind()) || recipe.output().face()>faces() || recipe.steps().size()<=index ||
                    !recipe.steps().subList(0,index).equals(prefix) || recipe.steps().stream().anyMatch(s->s.face()>faces()))continue;
            var step=recipe.steps().get(index);
            if(step.face()!=face || step.item()!=stack.getItem() || partial!=null && !step.equals(partial))continue;
            match=holder;
            break;
        }
        int consumed=1;
        if(match==null){
            if (kind().lightning()) return stack;
            consumed = SequenceBatch.accepted(stack.getCount(), remaining, 1, scripted);
            if(!simulate)fail();
        }else{
            var step=match.value().steps().get(index);
            int multiplier = batch;
            if (index == 0 && partial == null) {
                multiplier = SequenceBatch.firstMultiplier(remaining, step.count(), selectedBatch, parallelLimit());
            }
            int cost = kind().cost * multiplier;
            if (energy < cost) return stack;
            int required = step.count() * multiplier;
            consumed = SequenceBatch.accepted(stack.getCount(), remaining, required - partialCount, scripted);
            if(!simulate){
                batch=multiplier;partial=step;partialCount+=consumed;
                if(partialCount==required){
                    energy -= cost;
                    prefix.add(step);
                    if (kind().lightning()) unpaidStep = true;
                    else startMotion(speed(kind().step));
                    partial = null;
                    partialCount = 0;
                    if(match.value().steps().size()==prefix.size())pending=match.id();
                    if(kind()==SequenceBlock.Kind.PIGMEE)level.blockEvent(worldPosition,getBlockState().getBlock(),47,0);
                    advance();
                }
                setChanged();
            }
        }
        return stack.copyWithCount(stack.getCount()-consumed);
    }
    public int available() { return outputRemaining; }
    public int available(int face) { return outFace == 0 || face == outFace ? outputRemaining : 0; }
    public ItemStack extract(int face,int count,boolean simulate) {
        if(count<=0 || controller()!=this || output.isEmpty() || outFace!=0 && face!=outFace)return ItemStack.EMPTY;
        var result = output.copyWithCount(Math.min(outputRemaining, Math.min(count, output.getMaxStackSize())));
        if (!simulate) {
            outputRemaining -= result.getCount();
            if (outputRemaining == 0) { output = ItemStack.EMPTY; batch = 1; }
            setChanged();
        }
        return result;
    }
    public IItemHandler port(Direction side){
        if(side==null || kind().logical())return null;
        int idx=side.ordinal();
        if(ports[idx]==null)ports[idx]=new IItemHandler(){
            public int getSlots(){return 1;}
            public int getSlotLimit(int i){return 64;}
            public boolean isItemValid(int i,ItemStack s){return i==0 && !hasStoredContents(s);}
            public ItemStack getStackInSlot(int i){return i==0?extract(physical(side),64,true):ItemStack.EMPTY;}
            public ItemStack extractItem(int i,int n,boolean sim){return i==0?extract(physical(side),n,sim):ItemStack.EMPTY;}
            public ItemStack insertItem(int i,ItemStack s,boolean sim){return i==0?insert(physical(side),s,sim):s;}
        };return ports[idx];
    }

    private void refreshStructureVisuals(long now) {
        var parts = structure();
        long next = now + 20;
        if (parts.isEmpty()) {
            updateSeams(Set.of(), null, next);
            return;
        }
        var members = Set.copyOf(parts);
        for (var pos : parts) {
            if (level.getBlockEntity(pos) instanceof SequenceMachine part) {
                part.updateSeams(members, parts.getFirst(), next);
            }
        }
    }

    private void updateSeams(Set<BlockPos> members, BlockPos core, long next) {
        nextVisualCheck = next;
        if (!Objects.equals(motionCore, core)) {
            motionCore = core;
            markForClientUpdate();
        }
        var oldState = getBlockState();
        var state = oldState.setValue(SequenceStructureBlock.FORMED, !members.isEmpty());
        for (var side : Direction.values()) {
            state = state.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side),
                    members.contains(worldPosition.relative(side)));
        }
        if (state != oldState) {
            level.setBlock(worldPosition, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                    | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
        }
    }

    public void tick(){
        if (level.isClientSide) return;
        if (kind().logical() && level.getGameTime() >= nextVisualCheck) {
            refreshStructureVisuals(level.getGameTime());
        }
        if(kind().faces==0)return;
        if (kind().lightning()) {
            if (working() && ready() && !overLimit() && !com.covalent.ifn.factory.ChannelGate.blocksWork(getMainNode().getNode()))
                advance();
            return;
        }
        if(controller()!=this || overLimit()
                || com.covalent.ifn.factory.ChannelGate.blocksWork(getMainNode().getNode())) {
            if(delay>0 && !motionPaused) { motionPaused=true;markForClientUpdate(); }
            return;
        }
        if(motionPaused) { motionPaused=false;markForClientUpdate(); }
        if(energy<getMaxEnergyStored() && getMainNode().isActive()) {
            var service=getMainNode().getGrid().getEnergyService();
            int room=Math.min(2048,getMaxEnergyStored()-energy);
            double ae=service.extractAEPower(PowerUnit.FE.convertTo(PowerUnit.AE,room),Actionable.MODULATE,PowerMultiplier.ONE);
            receiveEnergy((int)PowerUnit.AE.convertTo(PowerUnit.FE,ae),false);
        }
        if(delay>0){delay--;setChanged();if(delay==0)markForClientUpdate();} advance();
    }
    public int receiveEnergy(int n,boolean sim){if(!canReceive())return 0;var c=controller();if(c==null)return 0;if(c!=this)return c.receiveEnergy(n,sim);
        int accepted=Math.clamp(n,0,getMaxEnergyStored()-energy);if(accepted>0 && !sim){energy+=accepted;setChanged();}return accepted;}
    public int getEnergyStored(){var c=controller();return c==null?0:c.energy;}
    public int getMaxEnergyStored(){return canReceive() ? 65536 : 0;}
    public boolean canExtract(){return false;}
    public boolean canReceive(){return !kind().matrix() && !kind().lightning();}
    public int extractEnergy(int n,boolean s){return 0;}
    public void saveAdditional(CompoundTag t,HolderLookup.Provider r){super.saveAdditional(t,r);cards.writeToNBT(t,"cards",r);
        if (collapseSlot != null) collapseSlot.writeToNBT(t, "collapse", r);
        if (unpaidStep) t.putBoolean("unpaidStep", true);
        if (pulsePaid > 0) t.putInt("pulsePaid", pulsePaid);
        t.putInt("selectedBatch",selectedBatch);t.putInt("batch",batch);t.putInt("outputRemaining",outputRemaining);
        t.putIntArray("faces",map);t.putInt("fe",energy);t.putInt("delay",delay);t.putInt("outFace",outFace);t.putBoolean("assembling",assembling);
        if(delay>0)t.putInt("phaseTicks",phaseTicks);
        if(!output.isEmpty())t.put("product",output.save(r));if(pending!=null)t.putString("recipe",pending.toString());
        if(partial!=null){t.putInt("partialFace",partial.face());t.putString("partialItem",BuiltInRegistries.ITEM.getKey(partial.item()).toString());
            t.putInt("partialGoal",partial.count());t.putInt("partialCount",partialCount);}
        var list=new ListTag();for(var s:prefix){var v=new CompoundTag();v.putInt("f",s.face());v.putInt("n",s.count());v.putString("i",BuiltInRegistries.ITEM.getKey(s.item()).toString());list.add(v);}t.put("prefix",list);}
    public void loadTag(CompoundTag t,HolderLookup.Provider r){super.loadTag(t,r);cards.readFromNBT(t,"cards",r);var f=t.getIntArray("faces");
        if(f.length==6)System.arraycopy(f,0,map,0,6);energy=Math.clamp(t.getInt("fe"),0,getMaxEnergyStored());delay=t.getInt("delay");outFace=t.getInt("outFace");
        assembling=t.getBoolean("assembling");output=ItemStack.parseOptional(r,t.getCompound("product"));pending=t.contains("recipe")?SequenceRecipes.migrateId(ResourceLocation.tryParse(t.getString("recipe"))):null;
        if (collapseSlot != null) collapseSlot.readFromNBT(t, "collapse", r);
        if (kind().lightning()) {

            delay = 0;
            unpaidStep = t.getBoolean("unpaidStep");
            pulsePaid = Math.clamp(t.getInt("pulsePaid"), 0, kind().lightningCost(finalPulse()) - 1);
        }

        int maxBatch = Math.max(1, boostedLimit(kind().maxParallel, AssemblyBoost.MAX_PARALLEL_BONUS));
        selectedBatch=Math.clamp(t.getInt("selectedBatch"),0,maxBatch);
        batch=Math.clamp(t.getInt("batch"),1,maxBatch);
        outputRemaining = output.getCount();
        if (!output.isEmpty() && t.contains("outputRemaining")) {
            outputRemaining = Math.clamp(t.getInt("outputRemaining"), 1, output.getMaxStackSize() * maxBatch * (kind() == SequenceBlock.Kind.LIGHTNING ? 2 : 1));
        }
        phaseTicks=t.contains("phaseTicks")?Math.max(delay,t.getInt("phaseTicks")):Math.max(delay,speed(assembling?kind().assembly:kind().step));
        partialCount=t.getInt("partialCount");partial=partialCount>0?new SequenceRecipes.Step(t.getInt("partialFace"),BuiltInRegistries.ITEM.get(ResourceLocation.parse(t.getString("partialItem"))),t.getInt("partialGoal")):null;
        prefix.clear();for(var raw:t.getList("prefix",10)){var v=(CompoundTag)raw;prefix.add(new SequenceRecipes.Step(v.getInt("f"),BuiltInRegistries.ITEM.get(ResourceLocation.parse(v.getString("i"))),Math.max(1,v.getInt("n"))));}}
    @Override
    public void addAdditionalDrops(Level world, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(world, pos, drops);
        int stackLimit = output.getMaxStackSize();
        for (int left = outputRemaining; left > 0; left -= stackLimit) {
            drops.add(output.copyWithCount(Math.min(left, stackLimit)));
        }
        if (collapsed()) drops.add(collapseSlot.getStackInSlot(0).copy());
        for (var card : cards) if (!card.isEmpty()) drops.add(card.copy());
    }
    public void clearContent(){super.clearContent();output=ItemStack.EMPTY;outputRemaining=0;cards.clear();if(collapseSlot!=null)collapseSlot.clear();}
}
