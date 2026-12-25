package com.covalent.ifn.client;

import appeng.api.client.AEKeyRendering;
import appeng.api.client.StorageCellModels;
import appeng.client.render.tesr.DriveLedBlockEntityRenderer;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.item.NetworkBookEffects;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.registry.IfnKeyTypes;
import com.covalent.ifn.storage.StorageDataKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

@EventBusSubscriber(modid = IfnMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class IfnClientSetup {

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(NetworkBookEffects.STORM_GLYPH.get(), LinkStormParticle::provider);
    }

    @SubscribeEvent
    public static void registerGuidePacks(net.neoforged.neoforge.event.AddPackFindersEvent event) {
        for (String mod : java.util.List.of("ae2lt", "mekanism", "immersiveengineering", "oritech")) {
            if (ModList.get().isLoaded(mod)) {
                event.addPackFinders(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "resourcepacks/guide_" + mod),
                        net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                        net.minecraft.network.chat.Component.literal("IFN Guide (" + mod + ")"),
                        net.minecraft.server.packs.repository.PackSource.BUILT_IN, true,
                        net.minecraft.server.packs.repository.Pack.Position.BOTTOM);
            }
        }
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            AEKeyRendering.register(IfnKeyTypes.STORAGE_DATA.get(), StorageDataKey.class, new StorageDataKeyRenderer());
            if (ModList.get().isLoaded("ftblibrary")) {
                dev.ftb.mods.ftblibrary.api.client.FTBLibraryClientApi.get()
                        .addSidebarScreenBlacklist(FactoryLoomShellScreen.class.getName());
            }
        });
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        SlotModel.register(event);
        WorkshopDoorRenderer.register(event);
    }

    @SubscribeEvent
    public static void registerGeometry(ModelEvent.RegisterGeometryLoaders event) {
        IGeometryLoader<SlotModel.Geometry> slots = (json, context) -> new SlotModel.Geometry(
                ResourceLocation.parse(json.get("parent").getAsString()), json.get("rack").getAsBoolean());
        event.register(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "slots"), slots);
        IGeometryLoader<ConnectedPanelModel.Geometry> floor =
                (json, context) -> new ConnectedPanelModel.Geometry(ResourceLocation.parse(json.get("parent").getAsString()), true);
        event.register(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "factory_floor"), floor);
        IGeometryLoader<ConnectedPanelModel.Geometry> wall =
                (json, context) -> new ConnectedPanelModel.Geometry(ResourceLocation.parse(json.get("parent").getAsString()), false);
        event.register(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "workshop_wall"), wall);
        IGeometryLoader<FactoryDriveGeometry> loader =
                (json, context) -> new FactoryDriveGeometry(ResourceLocation.parse(json.get("parent").getAsString()));
        event.register(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "factory_drive"), loader);
        for (var entry : IfnItems.ALL) {
            if (entry.get() instanceof FactoryDiskItem disk && StorageCellModels.model(disk) == null) {
                String path = BuiltInRegistries.ITEM.getKey(disk).getPath();
                StorageCellModels.registerModel(disk,
                        ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "block/drive/cells/" + path));
            }
        }
    }

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "goggles"),
                NetworkGogglesOverlay::render);
    }

    @SubscribeEvent
    public static void registerRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.FACTORY_DRIVE.get(), DriveLedBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.SEQUENCE.get(), SequenceMachineRenderer::new);
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.WORKSHOP_DOOR.get(), WorkshopDoorRenderer::new);
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.WORKSHOP_BUILDER.get(),
                context -> new BuilderRenderer());
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.DISPLAY_HUB.get(),
                context -> new DisplayRenderer());
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.WORKSHOP.get(),
                context -> new ServiceRenderer());
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.PROJECTOR.get(),
                context -> new ProjectorRenderer());
        event.registerBlockEntityRenderer(com.covalent.ifn.registry.IfnBlockEntities.WORKSHOP_RAY_LIGHT.get(),
                context -> new WorkshopRayLightRenderer());
    }
    private IfnClientSetup() {
    }
}
