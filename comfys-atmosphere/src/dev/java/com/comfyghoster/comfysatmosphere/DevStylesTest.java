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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "estilos" (run/comfysatmosphere-estilos.txt; ver DevTests)
final class DevStylesTest {
    private DevStylesTest() {
    }

    // Los ESTILOS VISUALES (una captura de cada uno, por la tarde, desde el mismo sitio) y los PRESETS DE GRÁFICOS: Rendimiento, luego
    // un cambio a mano (tiene que pasar a Personalizado), Alto y Medio (que deja todo como estaba)
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        Config.VisualStyle[] all = Config.VisualStyle.values();
        if (s == 0) {
            Config.SHADOWS.set(true);
            time(server, id, 9500L);
            view(server, id);
        }
        for (int i = 0; i < all.length; i++) {
            if (s == 40 + i * 25) {
                Config.VISUAL_STYLE.set(all[i]);
            } else if (s == 55 + i * 25) {
                shot(mc, "estilo-" + all[i].name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        int p = 40 + all.length * 25;
        if (s == p) {
            Config.VISUAL_STYLE.set(Config.VisualStyle.NATURAL);
            logPreset(mc, "al empezar (esperado: MEDIUM)");
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.PERFORMANCE);
        } else if (s == p + 20) {
            logPreset(mc, "tras elegir PERFORMANCE (esperado: calidad LOW, sin bloom, sin sombras de entidades, humo 0.5)");
            shot(mc, "preset-rendimiento");
            Config.ENTITY_SHADOWS.set(true);
        } else if (s == p + 40) {
            logPreset(mc, "tras activar a mano las sombras de entidades (esperado: CUSTOM)");
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.HIGH);
        } else if (s == p + 60) {
            logPreset(mc, "tras elegir HIGH (esperado: calidad HIGH, todo activado, humo 1.5)");
            shot(mc, "preset-alto");
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
        } else if (s == p + 80) {
            logPreset(mc, "tras elegir MEDIUM (esperado: lo de siempre)");
        } else if (s == p + 90 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
