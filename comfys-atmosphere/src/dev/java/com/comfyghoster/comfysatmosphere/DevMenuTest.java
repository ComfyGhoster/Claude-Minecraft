package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "menu" (run/comfysatmosphere-menu.txt; ver DevTests)
final class DevMenuTest {
    private DevMenuTest() {
    }

    // Sale del mundo como el botón de la pausa, espera en el menú principal y saca capturas; apunta si la imagen de la pantalla
    // (la textura de color del marco principal) sigue existiendo
    static void run(Minecraft mc) {
        int s = menuTicks++;
        if (s == 5) {
            ComfysAtmosphere.LOGGER.info("[DevTests] menu: saliendo del mundo");
            boolean local = mc.isLocalServer();
            mc.level.disconnect();
            if (local) {
                mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("Guardando")));
            } else {
                mc.disconnect();
            }
            mc.setScreen(new TitleScreen());
        } else if (s == 100 || s == 200) {
            com.mojang.blaze3d.pipeline.RenderTarget main = mc.getMainRenderTarget();
            ComfysAtmosphere.LOGGER.info("[DevTests] menu: pantalla {} | marco {} color {} (existe {}) profundidad {} (existe {}) | {}x{}",
                    mc.screen == null ? "ninguna" : mc.screen.getClass().getName(), main.frameBufferId, main.getColorTextureId(),
                    org.lwjgl.opengl.GL11.glIsTexture(main.getColorTextureId()), main.getDepthTextureId(),
                    org.lwjgl.opengl.GL11.glIsTexture(main.getDepthTextureId()), main.width, main.height);
            int[] viewport = new int[4];
            org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, viewport);
            boolean[] mask = new boolean[4];
            java.nio.ByteBuffer mb = org.lwjgl.BufferUtils.createByteBuffer(16);
            org.lwjgl.opengl.GL11.glGetBooleanv(org.lwjgl.opengl.GL11.GL_COLOR_WRITEMASK, mb);
            for (int i = 0; i < 4; i++) {
                mask[i] = mb.get(i) != 0;
            }
            ComfysAtmosphere.LOGGER.info("[DevTests] menu GL: error {} | marco dibujo {} lectura {} | viewport {} | mascara color {} | scissor {} | programa {} | drawBuffer {}",
                    org.lwjgl.opengl.GL11.glGetError(), org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING),
                    org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING), java.util.Arrays.toString(viewport),
                    java.util.Arrays.toString(mask), org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST),
                    org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM), org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_DRAW_BUFFER));
            long w = mc.getWindow().getWindow();
            ComfysAtmosphere.LOGGER.info("[DevTests] menu ventana: completa {} | monitor {} | foco {} | minimizada {} | visible {} | tamano {}x{}",
                    mc.getWindow().isFullscreen(), org.lwjgl.glfw.GLFW.glfwGetWindowMonitor(w),
                    org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(w, org.lwjgl.glfw.GLFW.GLFW_FOCUSED),
                    org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(w, org.lwjgl.glfw.GLFW.GLFW_ICONIFIED),
                    org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(w, org.lwjgl.glfw.GLFW.GLFW_VISIBLE),
                    mc.getWindow().getWidth(), mc.getWindow().getHeight());
            ComfysAtmosphere.LOGGER.info("[DevTests] menu blit: programa {} (existe {}) | BLIT_SCREEN {} | POSITION {} | POSITION_TEX_COLOR {}",
                    mc.gameRenderer.blitShader == null ? -1 : mc.gameRenderer.blitShader.getId(),
                    mc.gameRenderer.blitShader != null && org.lwjgl.opengl.GL20.glIsProgram(mc.gameRenderer.blitShader.getId()),
                    describeImmediate(com.mojang.blaze3d.vertex.DefaultVertexFormat.BLIT_SCREEN),
                    describeImmediate(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION),
                    describeImmediate(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR));
            shot(mc, "menu-" + s);
        } else if (s == 230 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
