package com.comfyghoster.comfysfirstperson;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

// PRUEBA AUTOMÁTICA de tres fallos de la primera persona (run/comfysfirstperson-fallos.txt), con capturas en 1ª y 3ª persona:
//  1) APOYAR LOS BRAZOS: pegado a un tronco, mirando hacia arriba (las manos que tocan paredes de Movements)
//  2) INCLINARSE EN UN BORDE: de pie al borde de un pilar alto, mirando abajo (el equilibrio de Movements)
//  3) MIRAR AL SOL de día (la visera de Movements)
final class DevFallosTest {
    private DevFallosTest() {
    }

    private static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> server.getPlayerList().getPlayers().forEach(action));
        }
    }

    private static void look(Minecraft mc, float yaw, float pitch) {
        var p = mc.player;
        p.setYRot(yaw);
        p.setYHeadRot(yaw);
        p.yBodyRot = yaw;
        p.setXRot(pitch);
    }

    private static void lookAtSun(Minecraft mc) {
        float a = mc.level.getSunAngle(1.0f);
        Vec3 dir = new Vec3(-Mth.sin(a), Mth.cos(a), 0.0).normalize();
        float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Math.asin(dir.y) * Mth.RAD_TO_DEG);
        look(mc, yaw, pitch);
    }

    static void tick(Minecraft mc, int t) {
        var p = mc.player;
        if (t % 4 == 0) {
            ComfysFirstPerson.LOGGER.info("[DevFallosTest] t={} mirada={} {}", t, p.getXRot(),
                    com.comfyghoster.comfysfirstperson.client.FirstPersonLayer.contactDebug());
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        switch (t) {
            case 15 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                server(mc, sp -> {
                    var lvl = sp.serverLevel();
                    lvl.setDayTime(3000L);
                    // 1) una columna de troncos (y uno encima, como una rama) en (0, -60..-56, 2)
                    for (int y = -60; y <= -56; y++) {
                        lvl.setBlockAndUpdate(new BlockPos(0, y, 2), Blocks.OAK_LOG.defaultBlockState());
                    }
                    lvl.setBlockAndUpdate(new BlockPos(0, -57, 1), Blocks.OAK_LOG.defaultBlockState());
                    // 2) un pilar de 6 de alto en (20, -60..-55, 0) con suelo de 3x1 arriba
                    for (int y = -60; y <= -55; y++) {
                        lvl.setBlockAndUpdate(new BlockPos(20, y, 0), Blocks.STONE.defaultBlockState());
                        lvl.setBlockAndUpdate(new BlockPos(19, y, 0), Blocks.STONE.defaultBlockState());
                    }
                    sp.teleportTo(lvl, 0.5, -60.0, 1.32, 0.0f, 0.0f);
                });
            }
            // 1) apoyar los brazos en el tronco mirando hacia arriba
            case 30 -> look(mc, 0.0f, -35.0f);
            case 50 -> DevFirstPersonTest.shot(mc, "f-apoyo-35");
            case 51 -> look(mc, 0.0f, -60.0f);
            case 62 -> DevFirstPersonTest.shot(mc, "f-apoyo-60");
            case 63 -> look(mc, 0.0f, 0.0f);
            case 74 -> DevFirstPersonTest.shot(mc, "f-apoyo-0");
            case 75 -> look(mc, 0.0f, -35.0f);
            case 76 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 84 -> DevFirstPersonTest.shot(mc, "f-apoyo-3p");
            case 85 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            // 2) en el borde del pilar, mirando abajo al vacío (hacia +x)
            case 90 -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 21.22, -54.0, 0.5, -90.0f, 60.0f));
            case 96 -> look(mc, -90.0f, 60.0f);
            case 116 -> DevFirstPersonTest.shot(mc, "f-borde-60");
            case 117 -> look(mc, -90.0f, 75.0f);
            case 128 -> DevFirstPersonTest.shot(mc, "f-borde-75");
            case 129 -> look(mc, -90.0f, 45.0f);
            case 140 -> DevFirstPersonTest.shot(mc, "f-borde-45");
            case 141 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 150 -> DevFirstPersonTest.shot(mc, "f-borde-3p");
            case 151 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            // 3) el sol, en campo abierto
            case 155 -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), -20.5, -60.0, 0.5, 0.0f, 0.0f));
            case 160 -> lookAtSun(mc);
            case 180 -> DevFirstPersonTest.shot(mc, "f-sol-1p");
            case 181 -> look(mc, mc.player.getYRot() + 12.0f, mc.player.getXRot() + 10.0f);
            case 192 -> DevFirstPersonTest.shot(mc, "f-sol-1p-cerca");
            case 193 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                lookAtSun(mc);
            }
            case 205 -> DevFirstPersonTest.shot(mc, "f-sol-3p");
            case 206 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 214 -> DevFirstPersonTest.shot(mc, "f-sol-3p-frente");
            // 4) un techo (una rama) justo encima de la cabeza, mirando hacia arriba: las manos se apoyaban pegadas a los ojos
            case 216 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server(mc, sp -> {
                    var lvl = sp.serverLevel();
                    for (int x = 39; x <= 41; x++) {
                        for (int z = -1; z <= 1; z++) {
                            lvl.setBlockAndUpdate(new BlockPos(x, -58, z), Blocks.OAK_LOG.defaultBlockState());
                        }
                    }
                    sp.teleportTo(lvl, 40.5, -60.0, 1.4, 0.0f, 0.0f);
                });
            }
            case 222 -> look(mc, 0.0f, -45.0f);
            case 240 -> DevFirstPersonTest.shot(mc, "f-techo-45");
            case 241 -> look(mc, 0.0f, -75.0f);
            case 255 -> DevFirstPersonTest.shot(mc, "f-techo-75");
            case 256 -> look(mc, 0.0f, -20.0f);
            case 270 -> DevFirstPersonTest.shot(mc, "f-techo-20");
            case 271 -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            case 272 -> look(mc, 0.0f, -45.0f);
            case 288 -> DevFirstPersonTest.shot(mc, "f-techo-espada");
            // 5) empujando contra el tronco, mirando hacia arriba (manos vacías)
            case 290 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                server(mc, sp -> sp.teleportTo(sp.serverLevel(), 0.5, -60.0, 1.5, 0.0f, 0.0f));
            }
            case 295 -> {
                look(mc, 0.0f, -40.0f);
                mc.options.keyUp.setDown(true);
            }
            case 310 -> DevFirstPersonTest.shot(mc, "f-tronco-40");
            case 311 -> look(mc, 0.0f, -55.0f);
            case 322 -> DevFirstPersonTest.shot(mc, "f-tronco-55");
            case 323 -> look(mc, 0.0f, -25.0f);
            case 334 -> DevFirstPersonTest.shot(mc, "f-tronco-25");
            case 335 -> mc.options.keyUp.setDown(false);
            case 340 -> {
                ComfysFirstPerson.LOGGER.info("[DevFallosTest] fin");
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
