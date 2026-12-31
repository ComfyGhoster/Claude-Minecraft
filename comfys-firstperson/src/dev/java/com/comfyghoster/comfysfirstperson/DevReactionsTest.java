package com.comfyghoster.comfysfirstperson;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// PRUEBA AUTOMÁTICA de las reacciones (run/comfysfirstperson-reacciones.txt): minar en 1ª persona, gateo, zoom, hambre, cofre (de cerca y
// abierto, 1ª y 3ª persona), mirar al sol (1ª y 3ª) y la mano nítida con el desenfoque de profundidad de Comfy's Atmosphere
final class DevReactionsTest {
    private DevReactionsTest() {
    }

    private static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> server.getPlayerList().getPlayers().forEach(action));
        }
    }

    private static void setAtmosphere(String field, Object value) {
        try {
            Object v = Class.forName("com.comfyghoster.comfysatmosphere.Config").getField(field).get(null);
            v.getClass().getMethod("set", Object.class).invoke(v, value);
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysFirstPerson.LOGGER.info("[DevReactionsTest] sin Atmosphere: {}", e.toString());
        }
    }

    private static KeyMapping key(Minecraft mc, String name) {
        for (KeyMapping k : mc.options.keyMappings) {
            if (k.getName().equals(name)) {
                return k;
            }
        }
        return null;
    }

    // Mirar hacia el sol (dirección del sol del mundo)
    private static void lookAtSun(Minecraft mc) {
        float a = mc.level.getSunAngle(1.0f);
        Vec3 dir = new Vec3(-Mth.sin(a), Mth.cos(a), 0.0).normalize();
        float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Math.asin(dir.y) * Mth.RAD_TO_DEG);
        mc.player.setYRot(yaw);
        mc.player.setYHeadRot(yaw);
        mc.player.setXRot(pitch);
    }

    static void tick(Minecraft mc, int t) {
        var p = mc.player;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 30 && mc.screen != null) {
            mc.setScreen(null);
        }
        switch (t) {
            case 15 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server(mc, sp -> {
                    sp.serverLevel().setDayTime(5000L);
                    sp.teleportTo(sp.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
                    // Un cofre delante y un túnel de 1 de alto (para gatear), lejos
                    sp.serverLevel().setBlockAndUpdate(new BlockPos(0, -60, 2), Blocks.CHEST.defaultBlockState()
                            .setValue(ChestBlock.FACING, Direction.NORTH));
                    for (int z = 10; z < 16; z++) {
                        sp.serverLevel().setBlockAndUpdate(new BlockPos(0, -59, z), Blocks.STONE.defaultBlockState());
                    }
                });
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            }
            // 1) minando en 1ª persona (el golpe de minar de Combat)
            case 30 -> p.setXRot(50.0f);
            case 32 -> p.swing(InteractionHand.MAIN_HAND);
            case 34 -> DevFirstPersonTest.shot(mc, "r-minando-a");
            case 37 -> DevFirstPersonTest.shot(mc, "r-minando-b");
            // 2) cofre de cerca (mirándolo)
            case 40 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setYRot(0.0f);
                p.setYHeadRot(0.0f);
                p.setXRot(30.0f);
            }
            case 58 -> {
                DevFirstPersonTest.shot(mc, "r-cofre-cerca-1p");
                ComfysFirstPerson.LOGGER.info("[DevReactionsTest] mirando {}", mc.hitResult instanceof BlockHitResult b ? b.getBlockPos() : "nada");
            }
            case 59 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 66 -> DevFirstPersonTest.shot(mc, "r-cofre-cerca-3p");
            case 67 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            // 3) abrir el cofre (las manos en la tapa)
            case 70 -> mc.options.keyUse.setDown(true);
            case 72 -> mc.options.keyUse.setDown(false);
            case 86 -> DevFirstPersonTest.shot(mc, "r-cofre-abierto-1p");
            case 87 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
            }
            case 96 -> DevFirstPersonTest.shot(mc, "r-cofre-abierto-3p");
            case 97 -> mc.options.hideGui = false;
            case 98 -> {
                if (mc.player != null) {
                    mc.player.closeContainer();
                }
                mc.setScreen(null);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            // 4) mirar al sol (1ª y 3ª persona)
            case 105 -> lookAtSun(mc);
            case 120 -> DevFirstPersonTest.shot(mc, "r-sol-1p");
            case 121 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 122 -> lookAtSun(mc);
            case 132 -> DevFirstPersonTest.shot(mc, "r-sol-3p");
            case 133 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setYRot(0.0f);
                p.setYHeadRot(0.0f);
                p.setXRot(10.0f);
            }
            // 5) hambre
            case 135 -> p.getFoodData().setFoodLevel(4);
            case 160 -> DevFirstPersonTest.shot(mc, "r-hambre");
            case 161 -> p.getFoodData().setFoodLevel(20);
            // 6) zoom (Comfy's Zoom)
            case 170 -> {
                KeyMapping zoom = key(mc, "key.comfyszoom.zoom");
                if (zoom != null) {
                    zoom.setDown(true);
                }
            }
            case 195 -> DevFirstPersonTest.shot(mc, "r-zoom");
            case 196 -> {
                KeyMapping zoom = key(mc, "key.comfyszoom.zoom");
                if (zoom != null) {
                    zoom.setDown(false);
                }
            }
            // 7) la mano nítida con el desenfoque de profundidad (mirando lejos, con la espada)
            case 205 -> {
                setAtmosphere("DEPTH_OF_FIELD", Boolean.TRUE);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.setXRot(5.0f);
                p.setYRot(180.0f);
                p.setYHeadRot(180.0f);
            }
            case 230 -> DevFirstPersonTest.shot(mc, "r-dof");
            // 8) gateando (túnel de 1 de alto)
            case 235 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setXRot(10.0f);
                KeyMapping crawl = key(mc, "key.comfysmovements.crawl");
                if (crawl != null) {
                    crawl.setDown(true);
                }
            }
            case 245 -> mc.options.keyUp.setDown(true);
            case 262 -> DevFirstPersonTest.shot(mc, "r-gateo-a");
            case 266 -> DevFirstPersonTest.shot(mc, "r-gateo-b");
            case 268 -> {
                mc.options.keyUp.setDown(false);
                KeyMapping crawl = key(mc, "key.comfysmovements.crawl");
                if (crawl != null) {
                    crawl.setDown(false);
                }
            }
            // 9) de noche mirando a la LUNA: sin visera
            case 270 -> {
                server(mc, sp -> sp.serverLevel().setDayTime(18000L));
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 272 -> {
                float a = mc.level.getSunAngle(1.0f);
                Vec3 moon = new Vec3(Mth.sin(a), -Mth.cos(a), 0.0).normalize();
                float yaw = (float) (Mth.atan2(-moon.x, moon.z) * Mth.RAD_TO_DEG);
                p.setYRot(yaw);
                p.setYHeadRot(yaw);
                p.setXRot((float) (-Math.asin(moon.y) * Mth.RAD_TO_DEG));
            }
            case 285 -> DevFirstPersonTest.shot(mc, "r-luna-3p");
            case 290 -> {
                ComfysFirstPerson.LOGGER.info("[DevReactionsTest] fin");
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
