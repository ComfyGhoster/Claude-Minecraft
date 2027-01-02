package com.comfyghoster.comfystales.client;

import java.io.File;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.ServerWardrobe;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA DEL PELO Y EL MANTO AL MOVER LA CÁMARA (run/comfystales-camara.txt, con Comfy's Atmosphere y Sodium en run/mods). Sin viento: con la cámara
// quieta, con la cámara dando vueltas alrededor del jugador quieto (tiene que dar lo mismo) y con el jugador girando. En el registro, cuánto se
// aparta cada cosa de donde estaba colgando y cuánto cambia de un fotograma a otro (píxeles de la skin)
public final class DevSwayTest {
    private static int ticks = -1;
    private static int worldAt = -1;
    private static int t = -1;
    private static ArmorStand camera;
    private static String phase;
    private static float[][] base;
    private static float[][] last;
    private static final float[] FAR = new float[2];
    private static final double[] JERK = new double[2];
    private static int frames;

    private DevSwayTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> measure());
        }
    }

    private static Object get(Class<?> type, Object of, String name) throws ReflectiveOperationException {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    // La forma del manto y la de todos los mechones, en el espacio del modelo (píxeles)
    private static float[][] shapes(Object player) throws ReflectiveOperationException {
        float[] cloth = new float[0];
        Object sim = ((Map<?, ?>) get(MantleCloth.class, null, "SIMS")).get(player);
        if (sim != null) {
            cloth = ((float[]) get(sim.getClass(), sim, "local")).clone();
            for (int i = 0; i < cloth.length; i++) {
                cloth[i] *= 16.0f;
            }
        }
        float[] hair = new float[0];
        Map<?, ?> sims = (Map<?, ?>) ((Map<?, ?>) get(HairPhysics.class, null, "SIMS")).get(player);
        if (sims != null && sims.get(0) != null) {
            for (Object strand : ((Map<?, ?>) get(sims.get(0).getClass(), sims.get(0), "strands")).values()) {
                float[] model = (float[]) get(strand.getClass(), strand, "model");
                int count = (int) get(strand.getClass(), strand, "count");
                if (count > 0) {
                    int at = hair.length;
                    hair = Arrays.copyOf(hair, at + 3);
                    System.arraycopy(model, count * 3, hair, at, 3);
                }
            }
        }
        return new float[][] { cloth, hair };
    }

    private static void measure() {
        Minecraft mc = Minecraft.getInstance();
        if (phase == null || mc.player == null) {
            return;
        }
        try {
            float[][] now = shapes(mc.player);
            if (base == null) {
                base = now;
            }
            for (int i = 0; i < 2; i++) {
                if (last != null && now[i].length == last[i].length && now[i].length == base[i].length) {
                    FAR[i] = Math.max(FAR[i], most(now[i], base[i]));
                    JERK[i] += most(now[i], last[i]);
                }
            }
            last = now;
            frames++;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static float most(float[] a, float[] b) {
        float most = 0.0f;
        for (int k = 0; k < a.length; k += 3) {
            most = Math.max(most, Mth.sqrt(Mth.square(a[k] - b[k]) + Mth.square(a[k + 1] - b[k + 1]) + Mth.square(a[k + 2] - b[k + 2])));
        }
        return most;
    }

    private static void start(String name) {
        phase = name;
        last = null;
        frames = 0;
        Arrays.fill(FAR, 0.0f);
        Arrays.fill(JERK, 0.0);
    }

    private static void end() {
        ComfysTales.LOGGER.info(String.format(Locale.ROOT, "[DevSwayTest] %s (%d fotogramas): manto se aparta %.2f px, %.3f por fotograma; pelo %.2f px, %.3f",
                phase, frames, FAR[0], JERK[0] / Math.max(1, frames), FAR[1], JERK[1] / Math.max(1, frames)));
        phase = null;
    }

    private static void around(double degrees) {
        double a = Math.toRadians(degrees);
        camera.setPos(0.5 + Math.sin(a) * 4.0, -58.9 - camera.getEyeHeight(), 0.5 - Math.cos(a) * 4.0);
        camera.setYRot((float) degrees);
        camera.setYHeadRot((float) degrees);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen) && new File(mc.gameDirectory, "comfystales-camara.txt").exists()) {
                ticks = 0;
                DevCreatorTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        var player = mc.player;
        Appearance look = DevHairTest.look(true, Arrays.asList(Appearance.HAIR_STYLES).indexOf("long"), 7, 0, 0);
        if (worldAt < 0) {
            if (mc.screen instanceof CharacterScreen screen) {
                screen.devSet(look, Races.byId("elf"), "HAIR", 0, 200.0f);
                screen.devConfirm();
                worldAt = ticks + 60;
            } else if (ticks > 400) {
                worldAt = ticks;
            }
            return;
        }
        t = ticks - worldAt;
        if (t < 0) {
            return;
        }
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 2) {
            mc.options.hideGui = true;
            ClientAppearance.setPreview(player.getUUID(), look);
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.serverLevel().setDayTime(4000L);
                p.setInvulnerable(true);
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
                ServerWardrobe.wearFromHand(p, new ItemStack(Garments.ELF_MANTLE.item().get()));
            });
            // (sin nada de viento, que solo cuente la cámara)
            try {
                Object push = Class.forName("com.comfyghoster.comfysatmosphere.Config").getField("WIND_PUSHES").get(null);
                ((net.neoforged.neoforge.common.ModConfigSpec.BooleanValue) push).set(false);
            } catch (ReflectiveOperationException e) {
                ComfysTales.LOGGER.info("[DevSwayTest] sin Atmosphere");
            }
            camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
            around(40.0);
            mc.level.addEntity(camera);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(camera);
        }
        float yaw = t >= 220 && t < 260 ? (t - 220) * 18.0f : 0.0f;
        player.setYRot(yaw);
        player.yBodyRot = player.yHeadRot = yaw;
        switch (t) {
            case 80 -> start("camara quieta");
            case 119 -> shot(mc, "1-quieta");
            case 120 -> {
                end();
                start("camara girando");
            }
            case 150 -> shot(mc, "2-girando");
            case 180 -> end();
            case 218 -> start("jugador girando 360 grados por segundo");
            case 236 -> shot(mc, "3-jugador");
            case 262 -> end();
            case 266 -> {
                mc.setCameraEntity(player);
                mc.stop();
            }
            default -> {
            }
        }
        if (t > 120 && t < 180) {
            around(40.0 + (t - 120) * 12.0);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-camara-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
