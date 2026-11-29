package io.github.sudabake.appliedagristics.client;

import com.mojang.blaze3d.vertex.*;
import io.github.sudabake.appliedagristics.block.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.phys.AABB;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Controller leaf display using the approved sprite frames. */
public final class MachineActivityRenderer implements BlockEntityRenderer<NetworkPlanter, MachineActivityRenderer.State> {
    public MachineActivityRenderer(BlockEntityRendererProvider.Context context) {}
    static final class State extends BlockEntityRenderState {
        Direction front = Direction.NORTH;
        int frame;
        int frontLight;
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(NetworkPlanter machine, State state, float partial, Vec3 camera, CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(machine, state, partial, camera, overlay);
        state.front = PlanterOrientation.front(machine.getBlockState());
        var level = machine.getLevel();
        float time = level == null ? 0 : (level.getGameTime() % 10800) + partial;
        boolean active = machine.getBlockState().getValue(PlanterPartBlock.FORMED) && machine.poweredVisual();
        state.frame = !active ? 0 : machine.workingVisual() ? 2 + (int) (time / 4) % 24 : 1;
        state.frontLight = level == null ? state.lightCoords
                : LevelRenderer.getLightCoords(level, machine.getBlockPos().relative(state.front));
    }

    @Override public void submit(State state, PoseStack poses, SubmitNodeCollector queue, CameraRenderState camera) {
        poses.pushPose();
        poses.translate(.5, 0, .5);
        poses.mulPose(Axis.YP.rotationDegrees(switch (state.front) {
            case EAST -> 270; case SOUTH -> 180; case WEST -> 90; default -> 0;
        }));
        poses.translate(-.5, 0, -.5);
        var texture = net.minecraft.resources.Identifier.fromNamespaceAndPath("appliedagristics", "textures/block/network_planter_screen.png");
        int frame = state.frame, light = state.frontLight;
        queue.submitCustomGeometry(poses, RenderTypes.entityCutout(texture), (pose, consumer) ->
                textured(consumer, pose, 3f / 16, 3f / 16, 13f / 16, 13f / 16, -.002f, 0, frame / 26f, 1, (frame + 1) / 26f, light));
        poses.popPose();
    }
    private static void textured(VertexConsumer out,PoseStack.Pose pose,float x0,float y0,float x1,float y1,float z,float u0,float v0,float u1,float v1,int light) {
        var m=pose.pose();
        out.addVertex(m,x0,y0,z).setColor(-1).setUv(u0,v1).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,-1);
        out.addVertex(m,x0,y1,z).setColor(-1).setUv(u0,v0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,-1);
        out.addVertex(m,x1,y1,z).setColor(-1).setUv(u1,v0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,-1);
        out.addVertex(m,x1,y0,z).setColor(-1).setUv(u1,v1).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,-1);
    }
    @Override public AABB getRenderBoundingBox(NetworkPlanter machine) { return new AABB(machine.getBlockPos()); }
}

