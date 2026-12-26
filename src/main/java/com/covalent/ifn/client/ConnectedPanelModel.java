package com.covalent.ifn.client;

import java.util.ArrayList;
import java.util.EnumMap;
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

final class ConnectedPanelModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> EDGES = new ModelProperty<>();
    private static final Direction[] ALL = Direction.values();
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private final Direction[] neighbors;
    private final EnumMap<Direction, List<List<BakedQuad>>> faces = new EnumMap<>(Direction.class);

    private ConnectedPanelModel(BakedModel base, TextureAtlasSprite atlas, ModelState transform, boolean topOnly) {
        super(base);
        neighbors = topOnly ? HORIZONTAL : ALL;
        var bakery = new FaceBakery();
        for (Direction side : ALL) {
            if (topOnly && side != Direction.UP) continue;
            var tiles = new ArrayList<List<BakedQuad>>(16);
            for (int mask = 0; mask < 16; mask++) {
                int u = (mask % 4) * 4, v = (mask / 4) * 4;
                var uv = new BlockFaceUV(new float[]{u, v, u + 4, v + 4}, 0);
                var face = new BlockElementFace(side, -1, "#edges", uv);
                tiles.add(List.of(bakery.bakeQuad(new Vector3f(), new Vector3f(16), face, atlas, side, transform, null, true)));
            }
            Direction top = switch (side) {
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                default -> Direction.UP;
            };
            Direction right = side.getAxis().isVertical() ? Direction.EAST : side.getCounterClockWise();
            var lookup = new ArrayList<List<BakedQuad>>(64);
            for (int mask = 0; mask < 64; mask++) {
                int tile = edge(mask, top) | edge(mask, right) << 1
                        | edge(mask, top.getOpposite()) << 2 | edge(mask, right.getOpposite()) << 3;
                lookup.add(tiles.get(tile));
            }
            faces.put(side, lookup);
        }
    }

    private static int edge(int mask, Direction side) {
        return (mask >> side.get3DDataValue()) & 1;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData data) {
        int mask = 0;
        var cursor = new BlockPos.MutableBlockPos();
        for (Direction side : neighbors) {
            if (!world.getBlockState(cursor.setWithOffset(pos, side)).is(state.getBlock())) {
                mask |= 1 << side.get3DDataValue();
            }
        }
        return data.derive().with(EDGES, mask).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType layer) {
        var variants = faces.get(side);
        if (variants != null && data.has(EDGES)) return variants.get(data.get(EDGES));
        return super.getQuads(state, side, random, data, layer);
    }

    record Geometry(ResourceLocation base, boolean topOnly) implements IUnbakedGeometry<Geometry> {
        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                               ModelState transform, ItemOverrides overrides) {
            return new ConnectedPanelModel(baker.bake(base, transform), sprites.apply(context.getMaterial("edges")), transform, topOnly);
        }
    }
}
