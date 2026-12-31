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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "profundidad" (run/comfysatmosphere-profundidad.txt; ver DevTests)
final class DevDepthTest {
    private DevDepthTest() {
    }

    // PROFUNDIDAD: en un bosque a media mañana, una vaca y un soporte de armadura cerca; captura con todo, sin nada y con cada efecto
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                depthFx(true, true, false, false);
                travel(server, id, net.minecraft.world.level.biome.Biomes.FOREST, 3000L);
            }
            case 60 -> onServer(server, id, p -> {
                var level = p.serverLevel();
                var cow = net.minecraft.world.entity.EntityType.COW.create(level);
                if (cow != null) {
                    cow.setNoAi(true);
                    cow.moveTo(p.getX() - 4.0, p.getY(), p.getZ() + 1.0, 0.0f, 0.0f);
                    level.addFreshEntity(cow);
                }
                p.teleportTo(level, p.getX(), p.getY(), p.getZ(), 90.0f, 20.0f);
            });
            case 190 -> Config.AMBIENT_OCCLUSION_STRENGTH.set(1.5);
            case 200 -> rimShot(mc, "prof-oclusion-contacto");
            case 210 -> depthFx(false, false, false, false);
            case 260 -> rimShot(mc, "prof-nada");
            case 270 -> {
                depthFx(false, false, true, false);
                Config.OUTLINE_STYLE.set(Config.OutlineStyle.SOFT_LIGHT);
                Config.OUTLINE_LIGHT_STRENGTH.set(1.0);
            }
            case 320 -> rimShot(mc, "prof-contornos");
            // (el brillo del borde de un PERSONAJE: el jugador en tercera persona, de espaldas)
            case 321 -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            case 327 -> rimShot(mc, "prof-contornos-3p");
            case 328 -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            // El desenfoque con ENFOQUE AUTOMÁTICO: mirando al horizonte (todo nítido), a un bloque a 2 m (fondo suave) y en 3ª persona lejos
            case 330 -> {
                depthFx(true, true, false, true);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 90.0f, -3.0f));
            }
            case 420 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] dof horizonte: {}", com.comfyghoster.comfysatmosphere.post.AutoFocus.debug());
                rimShot(mc, "prof-desenfoque");
            }
            case 425 -> onServer(server, id, p -> {
                net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(p.getX() - 2.0, p.getEyeY(), p.getZ());
                p.serverLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ() + 0.35, 90.0f, 0.0f);
            });
            case 470 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] dof bloque: {}", com.comfyghoster.comfysatmosphere.post.AutoFocus.debug());
                rimShot(mc, "prof-desenfoque-bloque");
            }
            case 472 -> onServer(server, id, p -> {
                net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(p.getX() - 2.0, p.getEyeY(), p.getZ() - 0.35);
                p.serverLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 90.0f, -3.0f);
            });
            case 475 -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            case 490 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] dof 3p: {}", com.comfyghoster.comfysatmosphere.post.AutoFocus.debug());
                rimShot(mc, "prof-desenfoque-3p");
            }
            case 500 -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                Config.AMBIENT_OCCLUSION_STRENGTH.set(0.7);
                depthFx(true, true, false, false);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void depthFx(boolean ao, boolean contact, boolean outlines, boolean dof) {
        Config.AMBIENT_OCCLUSION.set(ao);
        Config.CONTACT_SHADOWS.set(contact);
        Config.OUTLINES.set(outlines);
        Config.DEPTH_OF_FIELD.set(dof);
    }
}
