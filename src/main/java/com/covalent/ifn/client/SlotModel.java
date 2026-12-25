package com.covalent.ifn.client;

import com.covalent.ifn.workshop.RackBlockEntity;
import com.covalent.ifn.workshop.RackSwitchItem;
import com.covalent.ifn.workshop.SlotFaces;
import java.util.*;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.*;

final class SlotModel extends BakedModelWrapper<BakedModel> {
    private static final String[] DIMMS = {"1k","4k","16k","64k","256k"};
    private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.cutout());
    private static final ChunkRenderTypeSet GLAZED = ChunkRenderTypeSet.of(RenderType.cutout(), RenderType.translucent());
    private final List<List<BakedQuad>> rows = new ArrayList<>();
    private final List<BakedQuad> glass;
    private final int count;

    private static Map<Integer, String> faces(boolean rack) {
        Map<Integer, String> faces = new LinkedHashMap<>();
        if (rack) {
            for (var model : RackSwitchItem.Model.values()) faces.put(model.ordinal() + 1, model.id());
            faces.put(RackBlockEntity.LEGACY, "rack_switch_legacy");
            for (var entry : Map.copyOf(faces).entrySet())
                faces.put(entry.getKey() | RackBlockEntity.LIVE, entry.getValue() + "_on");
            faces.put(RackBlockEntity.PASSIVE, "rack_passive");
            faces.put(8, "igk");
            faces.put(14, "igk_on");
        } else {
            for (int i = 0; i < DIMMS.length; i++) faces.put(i + 1, "dimm_" + DIMMS[i]);
        }
        return faces;
    }
    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("ifn", "block/workshop/" + name);
    }
    static void register(ModelEvent.RegisterAdditional event) {
        for (boolean rack : new boolean[]{true,false}) for (var name : faces(rack).values())
            event.register(ModelResourceLocation.standalone(id(name)));
        event.register(ModelResourceLocation.standalone(id("memory_glass")));
    }
    private SlotModel(BakedModel base, ModelBaker baker, ModelState transform, boolean rack) {
        super(base);
        count = rack ? RackBlockEntity.UNITS : com.covalent.ifn.block.MemorySlotBlockEntity.SLOT_COUNT;
        var random = RandomSource.create(0);
        glass = rack ? List.of() : baker.bake(id("memory_glass"), transform).getQuads(null,null,random);
        for (int i = 0; i < count * 16; i++) rows.add(List.of());
        faces(rack).forEach((code, name) -> {
            var source = baker.bake(id(name), transform).getQuads(null, null, random);
            for (int i = 0; i < count; i++) {
                float dy = (rack ? 2 * i : 12 - 4 * i) / 16F;
                rows.set(i * 16 + code, source.stream().map(quad -> shift(quad, dy)).toList());
            }
        });
    }
    private static BakedQuad shift(BakedQuad quad, float y) {
        var data = quad.getVertices().clone();
        for (int i = 1; i < data.length; i += data.length / 4)
            data[i] = Float.floatToRawIntBits(Float.intBitsToFloat(data[i]) + y);
        return new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return glass.isEmpty() ? SOLID : GLAZED;
    }
    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
        if (layer == RenderType.translucent()) return side == null ? glass : List.of();
        var base = super.getQuads(state, side, random, data, layer);
        if (side != null) return base;
        var bits = data.get(SlotFaces.CONTENTS);
        if ((bits == null || bits == 0) && (layer != null || glass.isEmpty())) return base;
        var result = new ArrayList<>(base);
        if (bits != null) for (int i = 0; i < count; i++) result.addAll(rows.get(i * 16 + ((bits >>> (4 * i)) & 15)));
        if (layer == null) result.addAll(glass);
        return result;
    }
    record Geometry(ResourceLocation casing, boolean rack) implements IUnbakedGeometry<Geometry> {
        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
            return new SlotModel(baker.bake(casing, state), baker, state, rack);
        }
    }
}
