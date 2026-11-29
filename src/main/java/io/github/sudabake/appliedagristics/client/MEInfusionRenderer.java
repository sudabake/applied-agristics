package io.github.sudabake.appliedagristics.client;

import com.blakebr0.mysticalagriculture.client.tesr.renderer.InfusionAltarRenderer;
import com.blakebr0.mysticalagriculture.client.tesr.state.InfusionAltarRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.sudabake.appliedagristics.block.MEInfusionAltar;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MEInfusionRenderer implements BlockEntityRenderer<MEInfusionAltar, InfusionAltarRenderState> {
    private final InfusionAltarRenderer renderer;

    public MEInfusionRenderer(BlockEntityRendererProvider.Context context) { renderer = new InfusionAltarRenderer(context); }

    @Override public InfusionAltarRenderState createRenderState() { return renderer.createRenderState(); }

    @Override public void extractRenderState(MEInfusionAltar altar, InfusionAltarRenderState state, float partial,
            Vec3 camera, CrumblingOverlay overlay) {
        renderer.extractRenderState(altar.visualView(), state, partial, camera, overlay);
        BlockEntityRenderer.super.extractRenderState(altar, state, partial, camera, overlay);
    }

    @Override public void submit(InfusionAltarRenderState state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        renderer.submit(state, pose, queue, camera);
    }

    @Override public AABB getRenderBoundingBox(MEInfusionAltar altar) { return new AABB(altar.getBlockPos()).inflate(4); }
}
