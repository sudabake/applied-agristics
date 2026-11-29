package io.github.sudabake.appliedagristics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.sudabake.appliedagristics.Agristics;
import io.github.sudabake.appliedagristics.biology.BioData;
import io.github.sudabake.appliedagristics.block.EarlyPlanter;
import io.github.sudabake.appliedagristics.logic.CropSources;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Submits the mature display and soil as separate blocks supported by the render queue. */
public final class EarlyPlanterRenderer implements BlockEntityRenderer<EarlyPlanter, EarlyPlanterRenderer.State> {
    private final BlockModelResolver models;
    private final BlockDisplayContext display = BlockDisplayContext.create();

    public EarlyPlanterRenderer(BlockEntityRendererProvider.Context context) { models = context.blockModelResolver(); }

    static final class State extends BlockEntityRenderState {
        final BlockModelRenderState soil = new BlockModelRenderState();
        final BlockModelRenderState crop = new BlockModelRenderState();
        boolean farmland;
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(EarlyPlanter machine, State state, float partial, Vec3 camera,
            CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(machine, state, partial, camera, overlay);
        state.soil.clear();
        state.crop.clear();
        var soil = machine.items.getStackInSlot(1);
        if (soil.getItem() instanceof BlockItem item) {
            var ground = item.getBlock().defaultBlockState();
            state.farmland = ground.hasProperty(FarmlandBlock.MOISTURE);
            models.update(state.soil, ground, display);
        }
        var seed = machine.items.getStackInSlot(0);
        if (seed.isEmpty() || soil.isEmpty()) return;
        boolean biological = BioData.seed(seed);
        var plant = biological ? Agristics.BIO_CROP.get().getStateForAge(7) : CropSources.display(machine.getLevel(), seed);
        if (plant == null) return;
        models.update(state.crop, plant, display);
        if (biological) {
            var palette = state.crop.tintLayers();
            if (palette.isEmpty()) palette.add(BioColors.color(seed, 0));
            else palette.set(0, BioColors.color(seed, 0));
        }
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        if (!state.soil.isEmpty()) {
            pose.pushPose();
            pose.translate(1.0 / 16, 6.0 / 16, 1.0 / 16);
            pose.scale(14f / 16, state.farmland ? 2f / 15 : 2f / 16, 14f / 16);
            state.soil.submitMultiLayer(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        if (!state.crop.isEmpty()) {
            pose.pushPose();
            pose.translate(.14, .5, .14);
            pose.scale(.72f, .72f, .72f);
            state.crop.submitMultiLayer(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }

    @Override public AABB getRenderBoundingBox(EarlyPlanter machine) {
        return new AABB(machine.getBlockPos()).expandTowards(0, 1, 0);
    }
}
