package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import com.comfyghoster.comfysatmosphere.fog.FogOnScreen;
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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "ruido" (run/comfysatmosphere-ruido.txt; ver DevTests): las motas
// oscuras y los bordes blancos en los arboles que tapa la niebla (foto del usuario, 2026-12-28). Misma toma con el arreglo y sin el
final class DevFogNoiseTest {
    private static int oldFov;
    private static int oldDistance;

    private DevFogNoiseTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            oldFov = mc.options.fov().get();
            oldDistance = mc.options.renderDistance().get();
            mc.options.fov().set(110);
            mc.options.renderDistance().set(8);
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
            Config.VISUAL_STYLE.set(Config.VisualStyle.ILLUSTRATED);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            travel(server, id, Biomes.JUNGLE, 6000L);
        } else if (s == 80) {
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 28.0, p.getZ(), 30.0f, 18.0f);
            });
        } else if (s == 260) {
            pair(mc, "dia");
        } else if (s == 290) {
            time(server, id, 12500L);
        } else if (s == 350) {
            pair(mc, "tarde");
        } else if (s == 380) {
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.PERFORMANCE);
            time(server, id, 6000L);
        } else if (s == 430) {
            shot(mc, "ruido-dia-rendimiento");
        } else if (s == 440) {
            mc.options.fov().set(oldFov);
            mc.options.renderDistance().set(oldDistance);
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
            mc.options.save();
            mc.stop();
        }
        // (la toma "antes", unos ticks despues de la buena y desde el mismo sitio)
        if (s == 270 || s == 360) {
            shot(mc, s == 270 ? "ruido-dia-antes" : "ruido-tarde-antes");
            FogOnScreen.ignoreForTests = false;
        }
    }

    private static void pair(Minecraft mc, String name) {
        ComfysAtmosphere.LOGGER.info("[DevTests] ruido {}: {} fps={}", name, FogOnScreen.stats(), mc.getFps());
        shot(mc, "ruido-" + name + "-despues");
        FogOnScreen.ignoreForTests = true;
    }
}
