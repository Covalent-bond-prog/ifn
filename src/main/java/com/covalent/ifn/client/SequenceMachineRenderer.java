package com.covalent.ifn.client;

import com.covalent.ifn.sequence.SequenceBlock;
import com.covalent.ifn.sequence.SequenceMachine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.PipeBlock;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

public final class SequenceMachineRenderer implements BlockEntityRenderer<SequenceMachine> {
    private static final RenderType JAW = RenderType.entityCutout(
            ResourceLocation.parse("ifn:textures/entity/sequence_jaw.png"));
    private static final RenderType DISCHARGE = NeoForgeRenderTypes.getUnlitTranslucent(
            ResourceLocation.parse("ifn:textures/effect/sequence_discharge.png"), false);
    private static final Direction[] SIDES = Direction.values();
    private final ItemRenderer itemRenderer;
    private final ItemStack pigmee;

    public SequenceMachineRenderer(BlockEntityRendererProvider.Context context) {
        itemRenderer = context.getItemRenderer();
        pigmee = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("ae2lt:pigmee_fumo"))
                .map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    @Override
    public void render(SequenceMachine machine, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (machine.kind() == SequenceBlock.Kind.PIGMEE) {
            if (pigmee.isEmpty()) return;
            pose.pushPose();
            pose.translate(.5, .5, .5);
            float yaw = Direction.NORTH.toYRot() - machine.getBlockState().getValue(
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING).toYRot();
            pose.mulPose(Axis.YP.rotationDegrees(yaw + machine.spin(partial)));
            itemRenderer.renderStatic(pigmee, ItemDisplayContext.NONE, light, overlay, pose, buffers, machine.getLevel(), 0);
            pose.popPose();
            return;
        }

        var core = machine.motionSource();
        if (core == null) return;
        float progress = core.motionProgress(partial);
        if (progress < 0) return;
        boolean press = core.assemblyMotion();
        if (machine.kind().matrix() || machine.kind().lightning()) {
            discharge(machine, core, progress, press, pose, buffers, overlay);
            return;
        }
        float stroke = Mth.sin(Mth.PI * progress);
        float reach = press ? Math.min(1, stroke * 1.7f) : stroke * stroke;
        float tip = Mth.lerp(reach, 4.7f, press ? .9f : 1.6f);
        var level = machine.getLevel();
        if (level == null) return;
        var vertices = buffers.getBuffer(JAW);
        var state = machine.getBlockState();
        for (var side : SIDES) {
            if (machine.kind().logical() && state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))) continue;
            var outside = machine.getBlockPos().relative(side);
            if (level.getBlockState(outside).isSolidRender(level, outside)) continue;
            int surfaceLight = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, outside);
            int glow = LightTexture.pack(Math.max(12, LightTexture.block(surfaceLight)), LightTexture.sky(surfaceLight));
            pose.pushPose();
            pose.translate(.5, .5, .5);
            pose.mulPose(side.getRotation());
            pose.scale(1f/16, 1f/16, 1f/16);
            pose.translate(0, 8.02, 0);
            int count = press ? 4 : 2;
            for (int i = 0; i < count; i++) {
                drawJaw(pose.last(), vertices, tip, .45f + reach * .45f, surfaceLight, glow, overlay);
                pose.mulPose(Axis.YP.rotationDegrees(360f/count));
            }
            pose.popPose();
        }
    }

    private static void discharge(SequenceMachine part, SequenceMachine core, float progress, boolean press,
                                  PoseStack pose, MultiBufferSource buffers, int overlay) {
        var level = part.getLevel();
        if (level == null || part == core && part.kind().matrix()) return;
        int cycles = press ? 2 : 1;
        int frame = (press ? 16 : 0) + (int) (progress * cycles * 16) % 16;
        var pos = part.getBlockPos();
        var center = core.getBlockPos();
        int dx = pos.getX() - center.getX(), dy = pos.getY() - center.getY(), dz = pos.getZ() - center.getZ();
        var vertices = buffers.getBuffer(DISCHARGE);
        var state = part.getBlockState();
        for (var side : SIDES) {
            if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))) continue;
            var outside = pos.relative(side);
            if (level.getBlockState(outside).isSolidRender(level, outside)) continue;
            boolean vertical = side.getAxis().isVertical();
            int x = vertical ? dx : dx * side.getStepZ() - dz * side.getStepX();
            int y = vertical ? dz * side.getStepY() : -dy;
            float u = (3 * (frame % 4) + 1 + x) / 12f;
            float v = (3 * (frame / 4) + 1 + y) / 24f;
            float z = part != core && x == 0 && y == 0 ? 6.80f : 8.03f;
            pose.pushPose();
            pose.translate(.5, .5, .5);
            pose.mulPose(vertical ? Axis.XP.rotationDegrees(-90 * side.getStepY())
                    : Axis.YP.rotationDegrees(-side.toYRot()));
            pose.scale(1f/16, 1f/16, 1f/16);
            vertex(pose.last(), vertices, -8,  8, z, u,         v,         0, 0, 1, LightTexture.FULL_BRIGHT, overlay);
            vertex(pose.last(), vertices, -8, -8, z, u,         v + 1f/24, 0, 0, 1, LightTexture.FULL_BRIGHT, overlay);
            vertex(pose.last(), vertices,  8, -8, z, u + 1f/12, v + 1f/24, 0, 0, 1, LightTexture.FULL_BRIGHT, overlay);
            vertex(pose.last(), vertices,  8,  8, z, u + 1f/12, v,         0, 0, 1, LightTexture.FULL_BRIGHT, overlay);
            pose.popPose();
        }
    }

    private static void drawJaw(PoseStack.Pose pose, VertexConsumer buffer, float tip, float height,
                                int light, int glow, int overlay) {
        float end = tip + 2.6f;
        float z = 1.1f;
        face(pose, buffer, tip, height, -z, tip, height, z, end, height, z, end, height, -z,
                0, 0, 1, .5f, 0, 1, 0, light, overlay);
        face(pose, buffer, tip, 0, -z, tip, 0, z, tip, height, z, tip, height, -z,
                0, .5f, 1, .75f, -1, 0, 0, light, overlay);
        face(pose, buffer, end, 0, z, end, 0, -z, end, height, -z, end, height, z,
                0, .5f, 1, .75f, 1, 0, 0, light, overlay);
        face(pose, buffer, tip, 0, z, end, 0, z, end, height, z, tip, height, z,
                0, .5f, 1, .75f, 0, 0, 1, light, overlay);
        face(pose, buffer, end, 0, -z, tip, 0, -z, tip, height, -z, end, height, -z,
                0, .5f, 1, .75f, 0, 0, -1, light, overlay);
        float lamp = height + .013f;
        face(pose, buffer, tip+.25f, lamp, -.75f, tip+.25f, lamp, .75f,
                tip+.85f, lamp, .75f, tip+.85f, lamp, -.75f,
                0, .75f, 1, 1, 0, 1, 0, glow, overlay);
    }

    private static void face(PoseStack.Pose pose, VertexConsumer buffer,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u, float v, float u2, float v2, int nx, int ny, int nz, int light, int overlay) {
        vertex(pose, buffer, ax, ay, az, u, v, nx, ny, nz, light, overlay);
        vertex(pose, buffer, bx, by, bz, u2, v, nx, ny, nz, light, overlay);
        vertex(pose, buffer, cx, cy, cz, u2, v2, nx, ny, nz, light, overlay);
        vertex(pose, buffer, dx, dy, dz, u, v2, nx, ny, nz, light, overlay);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z,
                               float u, float v, int nx, int ny, int nz, int light, int overlay) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay)
                .setLight(light).setNormal(pose, nx, ny, nz);
    }
}
