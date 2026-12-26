package com.covalent.ifn.client;

import com.covalent.ifn.workshop.DoorMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class WorkshopDoorRenderer implements BlockEntityRenderer<DoorMotion> {
    private static final double PIVOT = .7 / 16;
    private static final double LEAF_WIDTH = (1 - PIVOT) / 2;
    private static final ModelResourceLocation JAMB = model("door_jamb");
    private record Leaves(ModelResourceLocation hinge, ModelResourceLocation handle) {
        Leaves(String name) { this(model(name + "_hinge"), model(name + "_handle")); }
    }
    private static final Map<String, Leaves> DOORS = Map.of(
            "glass_door", new Leaves("glass_door"),
            "shielded_door", new Leaves("shielded_door"),
            "sealed_door", new Leaves("sealed_door"));
    private final ModelBlockRenderer renderer;

    public WorkshopDoorRenderer(BlockEntityRendererProvider.Context context) {
        renderer = context.getBlockRenderDispatcher().getModelRenderer();
    }

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("ifn", "block/workshop/" + name));
    }

    static void register(ModelEvent.RegisterAdditional event) {
        event.register(JAMB);
        for (var door : DOORS.values()) {
            event.register(door.hinge());
            event.register(door.handle());
        }
    }

    @Override public int getViewDistance() { return 160; }

    @Override public AABB getRenderBoundingBox(DoorMotion door) {
        return new AABB(door.getBlockPos()).expandTowards(0, 1, 0);
    }

    @Override public void render(DoorMotion door, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = door.getBlockState();
        var leaves = DOORS.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
        var manager = Minecraft.getInstance().getModelManager();
        var buffer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        var facing = state.getValue(DoorBlock.FACING);
        boolean right = state.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT;
        int sign = right ? -1 : 1;
        float angle = sign * door.progress(door.getLevel().getGameTime(), partial) * 81;

        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(Direction.NORTH.toYRot() - facing.toYRot()));
        pose.translate((right ? .5 - PIVOT : PIVOT - .5), 0, 6.5 / 16);
        if (right) pose.mulPose(Axis.YP.rotationDegrees(180));
        renderer.renderModel(pose.last(), buffer, state, manager.getModel(JAMB), 1, 1, 1, light, overlay, ModelData.EMPTY, null);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        renderer.renderModel(pose.last(), buffer, state, manager.getModel(leaves.hinge()), 1, 1, 1, light, overlay, ModelData.EMPTY, null);
        pose.translate(LEAF_WIDTH, 0, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-2 * angle));
        renderer.renderModel(pose.last(), buffer, state, manager.getModel(leaves.handle()), 1, 1, 1, light, overlay, ModelData.EMPTY, null);
        pose.popPose();
    }
}
