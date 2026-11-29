package io.github.sudabake.appliedagristics.client;

import io.github.sudabake.appliedagristics.Agristics;
import io.github.sudabake.appliedagristics.network.Messages;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3f;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

@EventBusSubscriber(modid=Agristics.ID,value=Dist.CLIENT)
public final class ArrayConflictOverlay {
    private static final RenderType CONFLICT_LINES = RenderType.create("agr_array_conflicts",
            RenderSetup.builder(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath(Agristics.ID, "pipeline/array_conflicts"))
                    .withDepthStencilState(java.util.Optional.empty())
                    .build()).createRenderSetup());
    private static final net.minecraft.world.phys.shapes.VoxelShape BOX =
            Shapes.box(-.005, -.005, -.005, 1.005, 1.005, 1.005);
    private static Messages.BuildConflicts conflicts;
    private static net.minecraft.client.multiplayer.ClientLevel markedLevel;
    private static long start;

    private ArrayConflictOverlay() {}

    public static void show(Messages.BuildConflicts message) {
        var level=Minecraft.getInstance().level;
        if (level==null || !level.dimension().identifier().equals(message.dimension())) return;
        conflicts=message;
        markedLevel=level;
        start=System.nanoTime();
    }

    @SubscribeEvent
    public static void render(SubmitCustomGeometryEvent event) {
        if (conflicts == null) return;
        var minecraft=Minecraft.getInstance();
        long elapsed=(System.nanoTime()-start)/1_000_000;
        if (minecraft.level!=markedLevel || elapsed>=8000) {
            conflicts=null;
            markedLevel=null;
            return;
        }
        if (elapsed%600>=330) return;
        var camera = event.getLevelRenderState().cameraRenderState.pos;
        var positions = java.util.List.copyOf(conflicts.positions());
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), CONFLICT_LINES, (pose, lines) -> {
            for (var pos : positions) {
                float x = (float) (pos.getX() - camera.x), y = (float) (pos.getY() - camera.y), z = (float) (pos.getZ() - camera.z);
                BOX.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
                    var normal = new Vector3f((float) (x1 - x0), (float) (y1 - y0), (float) (z1 - z0)).normalize();
                    lines.addVertex(pose, x + (float) x0, y + (float) y0, z + (float) z0)
                            .setColor(0xFFFF1A1A).setNormal(pose, normal).setLineWidth(2);
                    lines.addVertex(pose, x + (float) x1, y + (float) y1, z + (float) z1)
                            .setColor(0xFFFF1A1A).setNormal(pose, normal).setLineWidth(2);
                });
            }
        });
    }
}
