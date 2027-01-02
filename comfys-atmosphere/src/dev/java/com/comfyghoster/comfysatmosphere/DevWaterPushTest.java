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
            travel(server, id, Biomes.DEEP_OCEAN, 6000L);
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
