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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "trazo" (run/comfysatmosphere-trazo.txt; ver DevTests)
final class DevIllustratedTest {
    private DevIllustratedTest() {
    }

    // ESTILO TRACE: selva por la mañana en tercera persona (con armadura de cuero verde y una vaca al lado), con contornos y sin ellos;
    // después en el océano (con poder del conducto para ver lejos): mirando al horizonte, hacia arriba (los rayos), girado 90 grados
    // (los rayos deben seguir al sol, no a la cámara) y hacia el fondo (las algas: sin rayas blancas)
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> travel(server, id, Biomes.JUNGLE, 2500L);
            case 30 -> onServer(server, id, p -> {
                ItemStack chest = new ItemStack(Items.LEATHER_CHESTPLATE);
                chest.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                        new net.minecraft.world.item.component.DyedItemColor(0x3FAF2F, true));
                ItemStack legs = new ItemStack(Items.LEATHER_LEGGINGS);
                legs.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                        new net.minecraft.world.item.component.DyedItemColor(0x3FAF2F, true));
                p.setItemSlot(EquipmentSlot.CHEST, chest);
                p.setItemSlot(EquipmentSlot.LEGS, legs);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                // Un sitio SECO cerca (el bioma encontrado puede ser un río): se busca en espiral una columna cuyo suelo no sea agua
                ServerLevel level = p.serverLevel();
                for (int r = 0; r < 48; r += 3) {
                    boolean found = false;
                    for (int dx = -r; dx <= r && !found; dx += 3) {
                        for (int dz = -r; dz <= r && !found; dz += 3) {
                            BlockPos at = BlockPos.containing(p.getX() + dx, 0, p.getZ() + dz);
                            int y = level.getChunk(at).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() & 15, at.getZ() & 15);
                            BlockPos ground = new BlockPos(at.getX(), y - 1, at.getZ());
                            if (ground.getY() >= 65 && level.getFluidState(ground).isEmpty() && level.getBlockState(ground).isSolid()) {
                                p.teleportTo(level, ground.getX() + 0.5, y, ground.getZ() + 0.5, 0.0f, 28.0f);
                                ComfysAtmosphere.LOGGER.info("[DevTests] sitio seco: {} ({})", ground, level.getBlockState(ground));
                                found = true;
                            }
                        }
                    }
                    if (found) {
                        break;
                    }
                }
                Cow cow = EntityType.COW.create(p.serverLevel());
                if (cow != null) {
                    cow.setNoAi(true);
                    cow.moveTo(p.getX() + 2.5, p.getY(), p.getZ() + 3.0, 140.0f, 0.0f);
                    p.serverLevel().addFreshEntity(cow);
                }
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 0.0f, 28.0f);
            });
            case 40 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 400 -> rimShot(mc, "trazo-selva");
            case 402 -> com.comfyghoster.comfysatmosphere.post.DepthEffects.debugMask = true;
            case 410 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] mascara: {}", com.comfyghoster.comfysatmosphere.post.EntityMask.stats());
                rimShot(mc, "trazo-mascara");
            }
            case 412 -> {
                com.comfyghoster.comfysatmosphere.post.DepthEffects.debugMask = false;
                Config.OUTLINES.set(false);
            }
            case 420 -> rimShot(mc, "trazo-selva-sin");
            case 422 -> {
                Config.OUTLINES.set(true);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                travel(server, id, Biomes.LUKEWARM_OCEAN, 3500L);
            }
            case 500 -> onServer(server, id, p -> {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.CONDUIT_POWER, 4000));
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), 55.0, p.getZ(), 90.0f, -5.0f);
            });
            case 640 -> rimShot(mc, "trazo-agua-horizonte");
            case 642 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 90.0f, -50.0f));
            case 700 -> rimShot(mc, "trazo-agua-arriba");
            case 702 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 0.0f, -50.0f));
            case 760 -> rimShot(mc, "trazo-agua-arriba-giro");
            case 762 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), -90.0f, -20.0f));
            case 820 -> rimShot(mc, "trazo-agua-sol");
            case 822 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 0.0f, 35.0f));
            case 880 -> rimShot(mc, "trazo-agua-fondo");
            case 890 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
