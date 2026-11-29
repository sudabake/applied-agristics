package io.github.sudabake.appliedagristics.testing;

import net.minecraft.world.item.ItemStack;

final class ClientTestSupport {
    private ClientTestSupport() {}

    static net.minecraft.client.input.MouseButtonEvent mouse(double x, double y, int button) {
        return new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0));
    }

    static boolean hasModel(net.minecraft.client.Minecraft mc, net.minecraft.world.level.block.state.BlockState state) {
        var models = mc.getModelManager().getBlockStateModelSet();
        return models.get(state) != models.missingModel();
    }

    static java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> blockQuads(net.minecraft.client.Minecraft mc,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction face) {
        var parts = new java.util.ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>();
        mc.getModelManager().getBlockStateModelSet().get(state).collectParts(net.minecraft.util.RandomSource.create(19), parts);
        return parts.stream().flatMap(part -> part.getQuads(face).stream()).toList();
    }

    private static net.minecraft.client.renderer.item.ItemStackRenderState itemState(net.minecraft.client.Minecraft mc, ItemStack stack) {
        var state = new net.minecraft.client.renderer.item.ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(state, stack, net.minecraft.world.item.ItemDisplayContext.GUI, mc.level, mc.player, 0);
        return state;
    }

    private static Object testField(Object instance, Class<?> type, String name) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Missing test inspection field " + name, exception);
        }
    }

    static int itemLayerCount(net.minecraft.client.Minecraft mc, ItemStack stack) {
        var state = itemState(mc, stack);
        return (int) testField(state, state.getClass(), "activeLayerCount");
    }

    static int itemTint(net.minecraft.client.Minecraft mc, ItemStack stack, int tint) {
        var state = itemState(mc, stack);
        var layers = (net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState[]) testField(state, state.getClass(), "layers");
        return layers[0].tintLayers().getInt(tint);
    }

    static java.util.Set<String> itemSprites(net.minecraft.client.Minecraft mc, ItemStack stack) {
        var state = itemState(mc, stack);
        int count = (int) testField(state, state.getClass(), "activeLayerCount");
        var layers = (net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState[]) testField(state, state.getClass(), "layers");
        var names = new java.util.HashSet<String>();
        for (int i = 0; i < count; i++) {
            var quads = (java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad>) testField(layers[i], layers[i].getClass(), "quads");
            for (var quad : quads) names.add(quad.materialInfo().sprite().contents().name().toString());
        }
        return names;
    }

    static boolean hasTooltip(net.minecraft.client.gui.components.AbstractWidget widget) {
        var tooltip = (net.minecraft.client.gui.components.WidgetTooltipHolder) testField(widget, net.minecraft.client.gui.components.AbstractWidget.class, "tooltip");
        return tooltip.get() != null;
    }

    static void setPreviewWeather(net.minecraft.server.level.ServerLevel level) {
        var server = level.getServer();
        var source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, "time set day");
        server.getCommands().performPrefixedCommand(source, "weather clear");
    }
}
