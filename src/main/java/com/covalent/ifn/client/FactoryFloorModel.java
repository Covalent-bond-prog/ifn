package com.covalent.ifn.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

final class FactoryFloorModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> EDGES = new ModelProperty<>();
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private final List<List<BakedQuad>> tops;

    private FactoryFloorModel(BakedModel base, TextureAtlasSprite atlas, ModelState transform) {
        super(base);
        var bakery = new FaceBakery();
        tops = new ArrayList<>(16);
        for (int mask = 0; mask < 16; mask++) {
            int u = (mask % 4) * 4, v = (mask / 4) * 4;
            var uv = new BlockFaceUV(new float[]{u, v, u + 4, v + 4}, 0);
            var face = new BlockElementFace(Direction.UP, -1, "#edges", uv);
            tops.add(List.of(bakery.bakeQuad(new Vector3f(), new Vector3f(16), face, atlas, Direction.UP, transform, null, true)));
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData data) {
        int mask = 0;
        for (int i = 0; i < SIDES.length; i++) {
            if (!world.getBlockState(pos.relative(SIDES[i])).is(state.getBlock())) mask |= 1 << i;
        }
        return data.derive().with(EDGES, mask).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType layer) {
        if (side == Direction.UP && data.has(EDGES)) return tops.get(data.get(EDGES));
        return super.getQuads(state, side, random, data, layer);
    }

    record Geometry(ResourceLocation base) implements IUnbakedGeometry<Geometry> {
        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                               ModelState transform, ItemOverrides overrides) {
            return new FactoryFloorModel(baker.bake(base, transform), sprites.apply(context.getMaterial("edges")), transform);
        }
    }
}
