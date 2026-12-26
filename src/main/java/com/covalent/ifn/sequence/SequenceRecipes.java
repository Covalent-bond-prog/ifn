package com.covalent.ifn.sequence;

import com.covalent.ifn.item.ComputerNetworksItem;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.*;
import java.util.function.Supplier;

public final class SequenceRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"ifn");
    public static final DeferredRegister<RecipeType<?>> TYPES=DeferredRegister.create(Registries.RECIPE_TYPE,"ifn");
    public static final Supplier<RecipeType<Assembly>> TYPE=TYPES.register("sequence",()->new RecipeType<Assembly>(){
        @Override public String toString(){return "ifn:sequence";}
    });
    public static final Supplier<RecipeSerializer<Assembly>> SERIALIZER=SERIALIZERS.register("sequence",Serializer::new);
    private static final List<String> NAMES=List.of("alpha","beta","gamma","delta","epsilon","omega");
    private static final List<String> FACE_LABELS = List.of("α", "β", "γ", "δ", "ε", "Ω");
    public static String faceLabel(int face) {
        return face >= 1 && face <= FACE_LABELS.size() ? FACE_LABELS.get(face - 1) : Integer.toString(face);
    }
    public static int face(String name){
        if ("α".equals(name)) return 1;
        int i=NAMES.indexOf(name);
        if(i>=0)return i+1;
        try{return Integer.parseInt(name);}catch(NumberFormatException ex){return 0;}
    }
    private static final Codec<Integer> FACE=Codec.either(Codec.INT,Codec.STRING).comapFlatMap(
            e->{int n=e.map(i->i,SequenceRecipes::face);return n>=1 && n<=128?DataResult.success(n):DataResult.error(()->"Expected face 1..128 or alpha..omega");},Either::left);
    private static final Codec<SequenceBlock.Kind> TIER=Codec.STRING.comapFlatMap(s->{
        try{var k=SequenceBlock.Kind.valueOf(s.toUpperCase(Locale.ROOT));if(k.faces>0)return DataResult.success(k);}catch(IllegalArgumentException ignored){}
        return DataResult.error(()->"Unknown assembler tier "+s);
    },k->k.name().toLowerCase(Locale.ROOT));
    public record Step(int face,Item item,int count){
        public Step(int face,Item item){this(face,item,1);}
        static final Codec<Step> CODEC=RecordCodecBuilder.create(b->b.group(FACE.fieldOf("face").forGetter(Step::face),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Step::item),
                Codec.intRange(1,64).optionalFieldOf("count",1).forGetter(Step::count)).apply(b,Step::new));
    }
    public record Assembly(SequenceBlock.Kind tier,List<Step> steps,Step output) implements Recipe<RecipeInput>{
        public Assembly {steps=List.copyOf(steps);}
        public boolean supports(SequenceBlock.Kind machine) {
            if (output.item() instanceof com.covalent.ifn.workshop.Platform) return false;
            return machine == tier || machine == SequenceBlock.Kind.OVERLOAD && tier == SequenceBlock.Kind.LIGHTNING;
        }
        public boolean matches(RecipeInput input,Level level){return false;}
        public boolean canCraftInDimensions(int width,int height){return false;}
        public boolean isSpecial(){return true;}
        public ItemStack getResultItem(HolderLookup.Provider registry) {
            if (output.item() instanceof ComputerNetworksItem book) return book.edition(registry, false);
            return new ItemStack(output.item(), output.count());
        }
        public ItemStack assemble(RecipeInput input,HolderLookup.Provider registry){return getResultItem(registry);}
        public RecipeType<?> getType(){return TYPE.get();}
        public RecipeSerializer<?> getSerializer(){return SERIALIZER.get();}
    }
    private static final class Serializer implements RecipeSerializer<Assembly>{
        private static final MapCodec<Assembly> CODEC=RecordCodecBuilder.<Assembly>mapCodec(b->b.group(
                TIER.fieldOf("tier").forGetter(Assembly::tier),Step.CODEC.listOf(1,128).fieldOf("steps").forGetter(Assembly::steps),
                Step.CODEC.fieldOf("output").forGetter(Assembly::output)).apply(b,Assembly::new)).validate(r->
                r.output.item()!=Items.AIR && r.output.count()<=r.output.item().getDefaultMaxStackSize() && r.output.face()<=(r.output.item() instanceof com.covalent.ifn.workshop.Platform ? 128 : r.tier.faces) &&
                r.steps.stream().allMatch(s->s.face()<=(r.output.item() instanceof com.covalent.ifn.workshop.Platform ? 128 : r.tier.faces) && s.item()!=Items.AIR)
                ?DataResult.success(r):DataResult.error(()->"Invalid sequence item, output count, or face for tier "+r.tier));
        public MapCodec<Assembly> codec(){return CODEC;}
        public StreamCodec<RegistryFriendlyByteBuf,Assembly> streamCodec(){return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());}
    }
    private record Index(Collection<RecipeHolder<?>> generation,List<RecipeHolder<Assembly>> valid){}
    private static final Map<RecipeManager,Index> indexes=new WeakHashMap<>();
    public static synchronized List<RecipeHolder<Assembly>> available(RecipeManager manager){
        var generation=manager.getRecipes();
        var cached=indexes.get(manager);
        if(cached!=null && cached.generation==generation)return cached.valid;
        var all=manager.getAllRecipesFor(TYPE.get());
        var invalid=new HashSet<RecipeHolder<Assembly>>();
        for(int i=0;i<all.size();i++)for(int j=i+1;j<all.size();j++){
            var a=all.get(i);var b=all.get(j);
            if(conflict(a.value(),b.value())){
                com.mojang.logging.LogUtils.getLogger().error("Ambiguous sequence recipes {} and {}. Both disabled.",a.id(),b.id());
                invalid.add(a);invalid.add(b);
            }
        }
        var valid=all.stream().filter(h->!invalid.contains(h)).toList();
        indexes.put(manager,new Index(generation,valid));return valid;
    }

    public static boolean conflict(Assembly a,Assembly b){
        if ((a.tier().lightning() || b.tier().lightning()) && !a.supports(b.tier()) && !b.supports(a.tier())) return false;
        for(int i=0;i<Math.min(a.steps.size(),b.steps.size());i++){
            var x=a.steps.get(i);var y=b.steps.get(i);
            if(x.face()!=y.face() || x.item()!=y.item())return false;
            if(x.count()!=y.count())return true;
        }
        return true;
    }
    public static ResourceLocation migrateId(ResourceLocation id){
        if(id==null)return null;
        String p=id.getPath();
        return p.startsWith("ifn_sequence/") && p.endsWith(".json")?
            id.withPath("sequence/"+p.substring("ifn_sequence/".length(),p.length()-5)):id;
    }
}
