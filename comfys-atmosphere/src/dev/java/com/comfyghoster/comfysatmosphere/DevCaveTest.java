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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "cueva" (run/comfysatmosphere-cueva.txt; ver DevTests)
final class DevCaveTest {
    private DevCaveTest() {
    }

    // CUEVAS: una sala excavada (iluminada con piedra luminosa) a varias profundidades, con captura y la niebla que se está usando,
    // para encontrar qué deja la pantalla en negro bajo tierra
    private static final int[] CAVE_DEPTHS = { 40, 25, 10, -5, -20, -40 };

    private static BlockPos caveBase;

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.SHADOWS.set(true);
            time(server, id, 6000L);
            onServer(server, id, p -> caveBase = p.blockPosition());
        }
        for (int i = 0; i < CAVE_DEPTHS.length; i++) {
            int depth = CAVE_DEPTHS[i];
            int at = 20 + i * 140;
            if (s == at) {
                onServer(server, id, p -> {
                    net.minecraft.server.level.ServerLevel level = p.serverLevel();
                    BlockPos c = new BlockPos(caveBase.getX(), depth, caveBase.getZ());
                    for (BlockPos pos : BlockPos.betweenClosed(c.offset(-5, -1, -5), c.offset(5, 4, 5))) {
                        boolean shell = pos.getY() == c.getY() - 1 || pos.getY() == c.getY() + 4;
                        level.setBlock(pos, shell ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                    }
                    level.setBlock(c.above(4), Blocks.GLOWSTONE.defaultBlockState(), 2);
                    level.setBlock(c.offset(4, 1, 4), Blocks.GLOWSTONE.defaultBlockState(), 2);
                    p.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 3.5, 0.0f, 10.0f);
                });
            } else if (s == at + 40 || s == at + 120) {
                ComfysAtmosphere.LOGGER.info("[DevTests] cueva y={} -> niebla de {} a {} color ({}, {}, {}) fps={} camara y={}", depth,
                        String.format("%.1f", fogStart), String.format("%.1f", fogEnd), String.format("%.2f", fogColor[0]),
                        String.format("%.2f", fogColor[1]), String.format("%.2f", fogColor[2]), mc.getFps(),
                        String.format("%.1f", mc.gameRenderer.getMainCamera().getPosition().y));
                shot(mc, "cueva" + depth + (s == at + 40 ? "a" : "b"));
            }
        }
        if (s == 20 + CAVE_DEPTHS.length * 140 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
