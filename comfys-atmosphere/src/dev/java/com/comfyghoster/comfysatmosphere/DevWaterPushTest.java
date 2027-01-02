package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.wind.Wind;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS. Prueba "arrastre" (run/comfysatmosphere-arrastre.txt), con Movements, Animations y Combat en run/mods: EL AGUA CONTRA EL CUERPO en mar
// abierto: arrastrado de espaldas, de cara y de lado; esquivar y dash sin corriente, a favor y en contra; y la pose de estrella, interrumpida por un golpe
final class DevWaterPushTest {
    // { nombre, grados entre la mirada y la corriente, fuerza de la corriente, tecla ("" nada, E esquivar, Q dash), direccion de las teclas: f, b, l o nada }
    private static final Object[][] CASES = { { "espaldas", 0f, 2.0, "", "" }, { "derecha", -90f, 2.0, "", "" }, { "atras-lado", 0f, 0.0, "S", "b" }, { "atras-fuera", 0f, 0.0, "S", "b" }, { "atras-ojos", 0f, 0.0, "S", "b" },
            { "hondo-atras", 0f, 0.0, "S", "b" }, { "hondo-abajo", 0f, 0.0, "S", "b" }, { "hondo-ojos", 0f, 0.0, "S", "b" }, { "esquiva-quieta", 0f, 0.0, "E", "l" }, { "esquiva-contra", -90f, 1.5, "E", "l" } };
    private static final int EACH = 48;
    private static final int STAR = 420;
    private static Vec3 spot;
    private static Vec3 from;
    private static float flow;
    private static String last = "";
    private static int starAt = -1;

    private DevWaterPushTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        var player = mc.player;
        if (s == 0) {
            Wind.forced = Wind.Event.NONE;
            Wind.forcedAngle = 0.5;
            Wind.forcedStrength = 1.3f;
            onServer(server, id, p -> {
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            travel(server, id, new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() > 9 && new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() < 20 ? Biomes.BEACH : Biomes.DEEP_OCEAN, 6000L);
        }
        if (s < 90) {
            return;
        }
        if (s == 90) {
            // (la E, solo para esquivar)
            mc.options.keyInventory.setKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN);
            KeyMapping.resetMapping();
            spot = new Vec3(player.getX(), 62.0, player.getZ());
            Vec3 dir = Wind.direction(mc.level, 1.0f);
            flow = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        }
        if (new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() > 20) {
            hurt(mc, server, id, s - 90);
            return;
        }
        if (new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() > 9) {
            longSwim(mc, server, id, s - 90);
            return;
        }
        if (new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() > 2) {
            shoulder(mc, server, id, s - 90);
            return;
        }
        int i = (s - 90) / EACH;
        int in = (s - 90) % EACH;
        if (i >= CASES.length) {
            star(mc, server, id, s - 90 - CASES.length * EACH);
            return;
        }
        Object[] c = CASES[i];
        float yaw = flow + (Float) c[1];
        String name = (String) c[0];
        String way = (String) c[4];
        if (in == 0) {
            keys(mc, "");
            mc.options.hideGui = !name.endsWith("ojos");
            mc.options.setCameraType(name.endsWith("ojos") ? CameraType.FIRST_PERSON : name.equals("atras-fuera") ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
            Config.WATER_CURRENT.set((Double) c[2]);
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(p.serverLevel(), spot.x, name.startsWith("hondo") ? spot.y - 6.0 : spot.y, spot.z, yaw, 0.0f);
            });
        }
        player.setYRot(yaw);
        player.setXRot(name.equals("hondo-abajo") ? 50.0f : 0.0f);
        boolean act = !((String) c[3]).isEmpty();
        if (act && in == 18) {
            keys(mc, way);
        }
        if (act && in == 20) {
            from = player.position();
        }
        if (act && in == 20 && !c[3].equals("S")) {
            press(mc, c[3].equals("E") ? "key.comfysmovements.dodge" : "key.comfysmovements.dash", true);
        }
        if (act && in == 22 && !c[3].equals("S")) {
            press(mc, c[3].equals("E") ? "key.comfysmovements.dodge" : "key.comfysmovements.dash", false);
            keys(mc, "");
        }
        if (mc.screen != null) {
            ComfysAtmosphere.LOGGER.info("[DevTests] arrastre {}: pantalla abierta {}", name, mc.screen.getClass().getSimpleName());
        }
        if (in == 24 || in == 28 || c[3].equals("S") && (in == 34 || in == 38 || in == 42 || in == 46)) {
            shot(mc, "arrastre-" + name + "-" + in);
        }
        if (in == 34) {
            ComfysAtmosphere.LOGGER.info("[DevTests] arrastre {}: {} {}", name, act ? String.format(java.util.Locale.ROOT, "recorre %.2f y sube %.2f", player.position().subtract(from).horizontalDistance(), player.getY() - from.y) : "", state());
        }
    }

    // (con «recibir-dano-bajo-el-agua») Golpes bajo el agua, desde los ojos y desde fuera: qué se dibuja
    private static void hurt(Minecraft mc, MinecraftServer server, UUID id, int s) {
        var player = mc.player;
        // (con «solo-la-superficie-con-sol-bajo»: nada más que las vistas del agua, al atardecer)
        boolean low = new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() > 30;
        int view = s / 90 + (low ? 2 : 0);
        int in = s % 90;
        if (low && s == 0) {
            onServer(server, id, p -> p.serverLevel().setDayTime(11300L));
        }
        if (view == 2 || view == 3) {
            // La superficie, con los ojos a 1,6 y a 6 bloques: cortes entre cuadros de agua
            if (in == 0) {
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> {
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.setDeltaMovement(Vec3.ZERO);
                    p.teleportTo(p.serverLevel(), spot.x, view == 2 ? 63.0 : 67.5, spot.z, flow, 0.0f);
                });
            }
            player.setXRot(in < 40 ? 18.0f : in < 60 ? 38.0f : 65.0f);
            if (in == 38 || in == 58 || in == 78) {
                shot(mc, (low ? "bajo-" : "cuadros-") + view + "-" + in);
            }
            return;
        }
        if (view > 3) {
            mc.stop();
            return;
        }
        if (in == 0) {
            mc.options.hideGui = false;
            mc.options.setCameraType(view == 0 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setHealth(20.0f);
                p.teleportTo(p.serverLevel(), spot.x, spot.y - 6.0, spot.z, flow, 0.0f);
            });
        }
        if (in == 30 || in == 55) {
            onServer(server, id, p -> {
                p.invulnerableTime = 0;
                p.setAirSupply(in == 30 ? 40 : -19);
                p.hurt(p.damageSources().drown(), 4.0f);
            });
        }
        if (in == 28 || in == 33 || in == 36 || in == 41 || in == 48 || in == 60) {
            shot(mc, "dano-" + view + "-" + in);
        }
    }

    private static float[] before;
    private static double speedBefore;
    private static int waited;
    private static int jolts;
    private static float total;
    private static float most;
    private static float strongest;
    private static final StringBuilder RECENT = new StringBuilder();

    // (con «nadarlargo») Nadar rápido un buen rato a lo largo de la costa y mar adentro, apuntando cada sacudida de la cámara y cada frenazo, y qué los da
    private static void longSwim(Minecraft mc, MinecraftServer server, UUID id, int real) {
        var player = mc.player;
        if (real == 0) {
            Wind.forcedStrength = 0.6f;
            Config.SHORE_WAVES.set(true);
            Config.SHORE_WAVE_BLOCKS.set(true);
            Config.SHORE_WAVE_PUSH.set(true);
            Config.WATER_CURRENT.set(1.0);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class,
                    e -> {
                        angles = new float[] { e.getYaw(), e.getPitch(), e.getRoll() };
                        // (grados por segundo de cabeceo y balanceo, de un fotograma al siguiente)
                        long time = System.nanoTime();
                        float seconds = (time - frameAt) / 1.0e9f;
                        if (lastAngles != null && seconds > 0.004f && seconds < 0.1f) {
                            float rate = (Math.abs(angles[1] - lastAngles[1]) + Math.abs(angles[2] - lastAngles[2])) / seconds;
                            fastest = Math.max(fastest, rate);
                            rates += rate;
                            frames++;
                        }
                        lastAngles = angles;
                        frameAt = time;
                    });
        }
        int s = real - waited;
        // (con «cerca-de-olas»: sin nadar, directo a mirar el agua junto a las olas)
        boolean near = new java.io.File(mc.gameDirectory, "comfysatmosphere-arrastre.txt").length() > 11;
        if (near && s >= 20) {
            lookNear(mc, server, id, s - 20);
            return;
        }
        if (s == 1) {
            int[] shore = com.comfyghoster.comfysatmosphere.water.ShoreWaves.offshore(player.getX(), player.getZ());
            if (shore == null && waited < 400) {
                waited++;
                return;
            }
            Vec3 in = shore == null ? new Vec3(1, 0, 0) : new Vec3(shore[2] / 100.0, 0.0, shore[3] / 100.0);
            // (unos bloques mar adentro: «in» va hacia tierra)
            spot = shore == null ? player.position() : new Vec3(shore[0] + 0.5 + in.x * 1.5, 61.9, shore[1] + 0.5 + in.z * 1.5);
            ComfysAtmosphere.LOGGER.info("[DevTests] largo: orilla {} sitio {}", java.util.Arrays.toString(shore), spot);
            // (a lo largo de la costa, un poco hacia fuera)
            flow = (float) Math.toDegrees(Math.atan2(-(-in.z + in.x * (s % 2 == 0 ? 0.0 : 0.05)), in.x + in.z * 0.05));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), spot.x, 61.9, spot.z, flow, 5.0f);
            });
        }
        if (s < 20) {
            return;
        }
        keys(mc, "f");
        mc.options.keySprint.setDown(s > 24);
        // (en círculos de unos 10 bloques, entre las olas)
        if (s < 480) {
            flow += 4.0f;
        }
        player.setYRot(flow);
        player.setXRot(5.0f);
        double speed = new Vec3(player.getX() - player.xo, 0.0, player.getZ() - player.zo).length() * 20.0;
        float[] now = angles;
        if (before != null && now != null && s > 60) {
            float turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(now[0] - before[0] - 4.0f)) + Math.abs(now[1] - before[1]) + Math.abs(now[2] - before[2]);
            org.joml.Vector3f push = new org.joml.Vector3f();
            com.comfyghoster.comfysatmosphere.water.WaterCurrent.pushing(player, push);
            String line = String.format(java.util.Locale.ROOT, "%d: vel %.1f (antes %.1f) giro %.1f roll %.1f empuje (%.2f %.2f) y %.2f vy %.2f nada %s agua %s choca %s suelo %s %s", s, speed, speedBefore, turn, now[2],
                    push.x * 20.0f, push.z * 20.0f, player.getY(), player.getDeltaMovement().y, player.isSwimming(), player.isInWater(), player.horizontalCollision, player.onGround(), state().replaceAll(".*arrastrado", "arrastrado"));
            hardest = Math.max(hardest, speedBefore - speed);
            speeds += speed;
            slowest = Math.min(slowest, speed);
            total += turn;
            most = Math.max(most, turn);
            strongest = Math.max(strongest, push.length() * 20.0f);
            if (speed < speedBefore - 0.5) {
                jolts++;
                if (jolts <= 70) {
                    ComfysAtmosphere.LOGGER.info("[DevTests] largo {}", line);
                }
            }
        }
        before = now;
        speedBefore = speed;
        if (s == 480) {
            // Las olas vistas desde arriba y desde cerca: una superficie, sin cortes entre cuadrados
            keys(mc, "");
            mc.options.keySprint.setDown(false);
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(p.serverLevel(), spot.x, 65.5, spot.z, flow, 0.0f);
            });
        }
        if (s > 480) {
            keys(mc, "");
            mc.options.keySprint.setDown(false);
            player.setYRot(flow + (s - 480) / 30 * 90.0f);
            player.setXRot(28.0f);
            if (s % 30 == 28) {
                shot(mc, "olas-cerca-" + (s - 480) / 30);
            }
            if (s < 600) {
                return;
            }
        }
        if (s == 200 || s == 300) {
            shot(mc, "largo-" + s);
        }
        if (s > 480) {
            ComfysAtmosphere.LOGGER.info("[DevTests] largo: {} sacudidas o frenazos en 420 ticks; giro medio {} y maximo {} grados por tick; empuje maximo {} bloques/s; camara {} grados/s de media, {} como mucho; velocidad media {}, minima {}, mayor frenazo en un tick {}", jolts, total / 420.0f, most, strongest, rates / Math.max(1, frames), fastest, speeds / 420.0, slowest, hardest);
            mc.stop();
        }
    }

    // El agua junto a las olas de choque: ocho direcciones, desde 1,7 y 4 bloques de alto, con dos ángulos
    private static void lookNear(Minecraft mc, MinecraftServer server, UUID id, int s) {
        int view = s / 24;
        int in = s % 24;
        if (view >= 16) {
            mc.stop();
            return;
        }
        if (s == 0) {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (in == 0) {
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(p.serverLevel(), spot.x, 63.1, spot.z, flow, 0.0f);
            });
        }
        // (las ocho primeras, con la marejada; las otras ocho, las mismas sin ella, para comparar las juntas)
        if (in == 1) {
            Config.WATER_SWELL.set(view < 8);
        }
        mc.player.setYRot(flow + view % 4 * 90.0f);
        mc.player.setXRot(view / 4 % 2 == 0 ? 22.0f : 48.0f);
        if (in == 21) {
            shot(mc, "cerca-" + (view < 10 ? "0" : "") + view);
        }
    }

    private static volatile float[] angles;
    private static float[] lastAngles;
    private static long frameAt;
    private static float fastest;
    private static float rates;
    private static int frames;
    private static double hardest;
    private static double speeds;
    private static double slowest = 99.0;

    // (con «hombro» en el archivo y Comfy's Camera en run/mods) S con la cámara al hombro: no se da la vuelta, sigue mirando al frente y va hacia atrás
    private static void shoulder(Minecraft mc, MinecraftServer server, UUID id, int s) {
        var player = mc.player;
        if (s == 0) {
            Config.WATER_CURRENT.set(0.0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), spot.x, spot.y, spot.z, flow, 0.0f);
            });
        }
        keys(mc, s > 60 ? "b" : "");
        if (s == 60) {
            from = player.position();
        }
        if (s == 60 || s == 80 || s == 110) {
            Vec3 moved = player.position().subtract(from);
            float camera = mc.gameRenderer.getMainCamera().getYRot();
            double back = -(moved.x * -Math.sin(Math.toRadians(camera)) + moved.z * Math.cos(Math.toRadians(camera)));
            ComfysAtmosphere.LOGGER.info("[DevTests] arrastre hombro {}: camara {}, personaje {}, hacia atras {} bloques, {}", s, Math.round(camera), Math.round(net.minecraft.util.Mth.wrapDegrees(player.getYRot())),
                    String.format(java.util.Locale.ROOT, "%.2f", back), net.neoforged.fml.ModList.get().isLoaded("comfyscamera"));
            shot(mc, "arrastre-hombro-" + s);
        }
        if (s == 114) {
            mc.stop();
        }
    }

    // La estrella: el reloj del mundo, deprisa, hasta que se tumbe; entonces, un golpe de espada
    private static void star(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            keys(mc, "");
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            Config.WATER_CURRENT.set(0.0);
            onServer(server, id, p -> {
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.teleportTo(p.serverLevel(), spot.x, spot.y, spot.z, flow, 0.0f);
            });
        }
        if (s > 60 && starAt < 0 && s % 10 == 0) {
            server.execute(() -> ((net.minecraft.world.level.storage.ServerLevelData) server.overworld().getLevelData()).setGameTime(server.overworld().getGameTime() + 25L));
        }
        String now = state();
        int k = now.indexOf("tumbado=");
        float lying = k < 0 ? 0.0f : Float.parseFloat(now.substring(k + 8, k + 12));
        if (starAt < 0 && lying > 0.98f) {
            starAt = s;
            shot(mc, "arrastre-estrella-0");
        }
        if (starAt >= 0) {
            int a = s - starAt;
            if (a == 3) {
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            if (a == 5 || a == 8 || a == 11) {
                shot(mc, "arrastre-estrella-" + a);
            }
            if (a <= 30 && a % 3 == 0) {
                ComfysAtmosphere.LOGGER.info("[DevTests] arrastre estrella +{}: {}", a, now);
            }
            if (a > 32) {
                mc.stop();
            }
        } else if (s > STAR) {
            ComfysAtmosphere.LOGGER.info("[DevTests] arrastre: no ha salido la estrella: {}", now);
            mc.stop();
        }
    }

    private static String state() {
        try {
            return String.valueOf(Class.forName("com.comfyghoster.comfysanimations.client.TurtleSwim").getField("devState").get(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            return "sin Animations";
        }
    }

    private static void press(Minecraft mc, String name, boolean down) {
        for (KeyMapping key : mc.options.keyMappings) {
            if (key.getName().equals(name)) {
                key.setDown(down);
                if (down) {
                    KeyMapping.click(key.getKey());
                }
            }
        }
    }

    private static void keys(Minecraft mc, String way) {
        mc.options.keyUp.setDown(way.equals("f"));
        mc.options.keyDown.setDown(way.equals("b"));
        mc.options.keyLeft.setDown(way.equals("l"));
        mc.options.keyRight.setDown(way.equals("r"));
    }
}
