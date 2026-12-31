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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba sin archivo: tras las horas (ver DevTests)
final class DevWaterTest {
    private DevWaterTest() {
    }

    // Las pruebas del agua (w: ticks desde que empiezan), a mediodía: el estanque visto desde arriba con los efectos y sin ellos, de
    // cerca junto a la orilla, y desde dentro del agua (en lo más hondo, mirando hacia la orilla que sube) con y sin efectos
    static void run(Minecraft mc, MinecraftServer server, UUID id, int w) {
        switch (w) {
            case 0 -> {
                Config.SHADOWS.set(true);
                time(server, id, 6000L);
                look(server, id, -1.5, 3.0, -2.0, 40.0f, 29.0f);
            }
            case 60 -> shot(mc, "agua");
            case 62 -> waterEffects(false);
            case 80 -> shot(mc, "agua-sin");
            case 82 -> {
                waterEffects(true);
                look(server, id, -2.0, 0.6, 4.5, 90.0f, 38.0f);
            }
            case 140 -> shot(mc, "agua-cerca");
            // (los pies en el fondo del centro, que tiene 3 bloques de agua: los ojos quedan bajo la superficie)
            case 142 -> look(server, id, -6.5, -3.0, 4.5, -90.0f, 12.0f);
            case 200 -> shot(mc, "bajo-agua");
            case 202 -> waterEffects(false);
            case 220 -> shot(mc, "bajo-agua-sin");
            case 222 -> {
                waterEffects(true);
                travel(server, id, net.minecraft.world.level.biome.Biomes.LUKEWARM_OCEAN, 6000L);
            }
            case 262 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 64.5, p.getZ(), 0.0f, 60.0f));
            case 305 -> shot(mc, "oceano-desde-fuera");
            case 307 -> onServer(server, id, p -> {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.CONDUIT_POWER, 2000));
                p.teleportTo(p.serverLevel(), p.getX(), 57.0, p.getZ(), 0.0f, 50.0f);
            });
            case 350 -> shot(mc, "oceano-dentro");
            case 352 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void waterEffects(boolean on) {
        Config.SHORE_FOAM.set(on);
        Config.SHALLOW_WATER.set(on);
        Config.CAUSTICS.set(on);
        Config.UNDERWATER_WAVES.set(on);
    }
}
