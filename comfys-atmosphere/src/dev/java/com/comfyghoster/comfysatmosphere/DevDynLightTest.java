package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "lucesdin" (run/comfysatmosphere-lucesdin.txt; ver DevTests)
// LAS LUCES DINÁMICAS PROPIAS (glow/DynamicLights): de noche en una llanura, un soporte de armadura con una antorcha en la mano junto a un
// muro de piedra (la luz no debe pasar al otro lado). Con y sin la opción, la antorcha moviéndose (paso a paso), una antorcha de almas (azul),
// una antorcha tirada en el suelo y la primera persona con la antorcha en la segunda mano
final class DevDynLightTest {
    private static int standId = -1;

    private DevDynLightTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                Config.DYNAMIC_LIGHTS.set(true);
                travel(server, id, net.minecraft.world.level.biome.Biomes.PLAINS, 18000L);
            }
            case 40 -> onServer(server, id, p -> {
                if (spot == null) {
                    return;
                }
                ServerLevel level = p.serverLevel();
                // Suelo plano de piedra lisa (para ver bien el círculo de luz) y un muro al sur del soporte
                for (int x = -16; x <= 16; x++) {
                    for (int z = -16; z <= 16; z++) {
                        level.setBlock(spot.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                        for (int y = 0; y < 14; y++) {
                            level.setBlock(spot.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                for (int x = -6; x <= 6; x++) {
                    for (int y = 0; y < 3; y++) {
                        level.setBlock(spot.offset(x, y, 2), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    }
                }
                // (fase 3: una vaca y un cofre junto al soporte: deben recibir la luz, con su color)
                cow(level, spot.offset(2, 0, -1), 200.0f);
                level.setBlock(spot.offset(-2, 0, -1), Blocks.CHEST.defaultBlockState(), 3);
                // (una antorcha PUESTA, para comparar la fuerza de la luz)
                level.setBlock(spot.offset(-7, 0, -3), Blocks.TORCH.defaultBlockState(), 3);
                ArmorStand stand = EntityType.ARMOR_STAND.create(level);
                if (stand != null) {
                    stand.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.0f, 0.0f);
                    stand.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TORCH));
                    stand.setNoGravity(true);
                    level.addFreshEntity(stand);
                    standId = stand.getId();
                }
            });
            case 50 -> onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + 9, spot.getZ() - 7.5, 0.0f, 50.0f);
            });
            case 120 -> {
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                    if (spot != null && e.distanceToSqr(spot.getX(), spot.getY(), spot.getZ()) < 36.0) {
                        var probe = e.getLightProbePosition(1.0f);
                        int packed = mc.getEntityRenderDispatcher().getPackedLightCoords(e, 1.0f);
                        ComfysAtmosphere.LOGGER.info("[DevTests] lucesdin entidad {} dinamica={} luz={} (bloques {} cielo {})", e.getType().toShortString(),
                                com.comfyghoster.comfysatmosphere.glow.DynamicLights.levelAt(probe.x, probe.y, probe.z), packed, (packed & 0xFFFF) >> 4, packed >>> 20);
                    }
                }
                ComfysAtmosphere.LOGGER.info("[DevTests] lucesdin {}", com.comfyghoster.comfysatmosphere.glow.DynamicLights.debug());
                shot(mc, "dinamica-1-antorcha");
            }
            case 125 -> Config.DYNAMIC_LIGHTS.set(false);
            case 150 -> shot(mc, "dinamica-2-sin");
            case 155 -> Config.DYNAMIC_LIGHTS.set(true);
            // La antorcha se mueve hacia el este de 0,25 en 0,25 bloques (cada 2 ticks): debe ir suave, sin saltos de bloque
            case 230 -> shot(mc, "dinamica-4-movida");
            case 240 -> onServer(server, id, p -> {
                if (p.serverLevel().getEntity(standId) instanceof ArmorStand stand) {
                    stand.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.SOUL_TORCH));
                }
            });
            case 270 -> shot(mc, "dinamica-5-almas");
            // Sin soporte: una antorcha tirada en el suelo, al norte del muro
            case 280 -> onServer(server, id, p -> {
                if (p.serverLevel().getEntity(standId) instanceof ArmorStand stand) {
                    stand.discard();
                }
                ItemEntity item = new ItemEntity(p.serverLevel(), spot.getX() - 2.5, spot.getY() + 0.1, spot.getZ() - 1.5, new ItemStack(Items.TORCH));
                item.setNoPickUpDelay();
                item.setPickUpDelay(32767);
                p.serverLevel().addFreshEntity(item);
            });
            case 320 -> shot(mc, "dinamica-6-tirada");
            // Primera persona: el jugador junto al muro con la antorcha en la segunda mano, mirando al suelo de delante
            case 330 -> onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
                p.teleportTo(p.serverLevel(), spot.getX() + 3.5, spot.getY(), spot.getZ() - 1.5, 160.0f, 30.0f);
            });
            case 335 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
            }
            case 380 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] lucesdin {}", com.comfyghoster.comfysatmosphere.glow.DynamicLights.debug());
                shot(mc, "dinamica-7-primera");
            }
            case 382 -> Config.DYNAMIC_LIGHTS.set(false);
            case 384 -> shot(mc, "dinamica-7b-primera-sin");
            case 385 -> {
                Config.DYNAMIC_LIGHTS.set(true);
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 420 -> shot(mc, "dinamica-8-tercera");
            case 430 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        if (s >= 160 && s < 224 && s % 2 == 0) {
            int step = (s - 160) / 2;
            onServer(server, id, p -> {
                if (p.serverLevel().getEntity(standId) instanceof ArmorStand stand && spot != null) {
                    stand.moveTo(spot.getX() + 0.5 + step * 0.25 - 4.0, spot.getY(), spot.getZ() + 0.5, 0.0f, 0.0f);
                }
            });
            if (s == 180 || s == 182) {
                shot(mc, "dinamica-3-moviendo-" + s);
            }
        }
    }
}
