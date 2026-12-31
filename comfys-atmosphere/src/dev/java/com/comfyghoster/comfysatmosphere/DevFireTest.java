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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba sin archivo: tras el agua (ver DevTests)
final class DevFireTest {
    private DevFireTest() {
    }

    // Dónde se prende fuego (respecto al centro de la escena, en el suelo): alrededor del pilar de tronco, del roble y unos cuantos en la
    // hierba. El último, fuego de almas (sobre tierra de almas)
    private static final int[][] FIRES = { { -5, -2 }, { -3, -2 }, { -4, -1 }, { -4, -3 }, { -8, -6 }, { -6, -6 }, { -7, -5 }, { -7, -7 },
            { 0, -6 }, { 1, -6 }, { 1, -5 }, { 2, -8 } };

    // Las pruebas del fuego (f: ticks desde que empiezan): de noche ardiendo, con el humo ya crecido, recién apagado (las brasas se enfrían)
    // con y sin efectos, y de día lo que queda chamuscado
    static void run(Minecraft mc, MinecraftServer server, UUID id, int f) {
        switch (f) {
            case 0 -> {
                // (sin que el fuego se extienda ni se apague solo: así la prueba sale siempre igual)
                server.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, server);
                Config.SHADOWS.set(true);
                time(server, id, 18000L);
                setFires(server, id, true);
                look(server, id, 1.5, 2.0, -11.0, 34.0f, 14.0f);
            }
            case 60 -> shot(mc, "fuego");
            case 160 -> shot(mc, "fuego-humo");
            case 162 -> setFires(server, id, false);
            case 172 -> shot(mc, "fuego-apagado");
            case 174 -> {
                Config.BURN_MARKS.set(false);
                Config.GLOWING_EMBERS.set(false);
                Config.FIRE_SMOKE.set(false);
            }
            case 182 -> shot(mc, "fuego-apagado-sin");
            case 184 -> {
                Config.BURN_MARKS.set(true);
                Config.GLOWING_EMBERS.set(true);
                Config.FIRE_SMOKE.set(true);
                time(server, id, 6000L);
            }
            case 230 -> shot(mc, "quemado-dia");
            case 232 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void setFires(MinecraftServer server, UUID id, boolean on) {
        onServer(server, id, p -> {
            if (spot == null) {
                return;
            }
            ServerLevel level = p.serverLevel();
            BlockPos base = spot.below();
            for (int i = 0; i < FIRES.length; i++) {
                BlockPos at = base.offset(FIRES[i][0], 1, FIRES[i][1]);
                boolean soul = i == FIRES.length - 1;
                if (on) {
                    if (soul) {
                        level.setBlock(at.below(), Blocks.SOUL_SOIL.defaultBlockState(), 3);
                    }
                    level.setBlock(at, soul ? Blocks.SOUL_FIRE.defaultBlockState() : Blocks.FIRE.defaultBlockState(), 3);
                } else {
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        });
    }
}
