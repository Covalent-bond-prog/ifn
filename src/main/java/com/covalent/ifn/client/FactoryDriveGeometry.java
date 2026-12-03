package com.covalent.ifn.client;

import appeng.api.client.StorageCellModels;
import appeng.client.render.model.DriveBakedModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

import java.util.IdentityHashMap;
import java.util.function.Function;

record FactoryDriveGeometry(ResourceLocation casing) implements IUnbakedGeometry<FactoryDriveGeometry> {
    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                           Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        var inserts = new IdentityHashMap<Item, BakedModel>();
        StorageCellModels.models().forEach((item, model) -> inserts.put(item, baker.bake(model, state)));
        inserts.put(Items.AIR, baker.bake(ResourceLocation.parse("ae2:block/drive/drive_cell_empty"), state));
        return new DriveBakedModel(state.getRotation(), baker.bake(casing, state), inserts,
                baker.bake(StorageCellModels.getDefaultModel(), state));
    }
}
