package io.github.sudabake.appliedagristics.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sudabake.appliedagristics.Agristics;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=Agristics.ID,value=Dist.CLIENT)
public final class ArrayKeys {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(Agristics.ID, "main"));
    public static final KeyMapping STRUCTURE=new KeyMapping("key.appliedagristics.structure",KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_U,CATEGORY);
    public static final KeyMapping GUIDE=new KeyMapping("key.appliedagristics.guide",KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_G,CATEGORY);
    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) { event.register(STRUCTURE);event.register(GUIDE);ArrayGuide.init(); }
    @EventBusSubscriber(modid=Agristics.ID,value=Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            var mc=Minecraft.getInstance(); if(mc.screen!=null || mc.level==null) return;
            boolean structure=STRUCTURE.consumeClick(),guide=GUIDE.consumeClick();
            if(!structure && !guide) return;
            if(!(mc.hitResult instanceof BlockHitResult hit)) return;
            var id=BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(hit.getBlockPos()).getBlock());
            if(!id.getNamespace().equals(Agristics.ID)) return;
            var page=ArrayGuide.pageForPart(id.getPath());
            if(page==null) return;
            if(guide) ArrayGuide.open(page);
            else if(structure && net.neoforged.fml.ModList.get().isLoaded("jei")) io.github.sudabake.appliedagristics.compat.jei.AgristicsJei.showStructure();
            else if(structure) ArrayGuide.open();
        }
    }
}
