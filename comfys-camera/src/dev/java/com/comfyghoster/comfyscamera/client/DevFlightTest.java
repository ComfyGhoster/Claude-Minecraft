package com.comfyghoster.comfyscamera.client;

import java.io.File;
import java.util.Locale;

import com.comfyghoster.comfyscamera.ComfysCamera;
import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (run/comfyscamera-vuelo.txt): vuela en creativo (quieto, normal, corriendo y 3 veces más deprisa) y mide en cada fotograma
// a cuánto queda el personaje de la cámara y cuánto cambia eso de un fotograma a otro (el temblor), con el seguimiento de ahora y con el de antes
public final class DevFlightTest {
    private static int ticks = -1;
    // {fotogramas, suma, máximo, suma del temblor, temblor máximo} del de ahora y del de antes
    private static double[] now = new double[5];
    private static double[] old = new double[5];
    private static double lastNow = Double.NaN;
    private static double lastOld = Double.NaN;
    private static Vec3 oldEye;
    private static long lastNanos;
    private static boolean measuring;

    private DevFlightTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame(event.getPartialTick().getGameTimeDeltaPartialTick(false)));
        }
    }

    private static void frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0 || mc.player == null) {
            return;
        }
        Vec3 eye = mc.player.getEyePosition(partial);
        long nanos = System.nanoTime();
        float dt = Math.min(0.1f, (nanos - lastNanos) / 1.0e9f);
        lastNanos = nanos;
        // (el de antes: se acercaba una parte fija en cada fotograma, y de golpe a partir de 4 bloques)
        oldEye = oldEye == null || oldEye.distanceToSqr(eye) > 16.0 ? eye
                : oldEye.add(eye.subtract(oldEye).scale(1.0 - Math.pow(Config.SMOOTHING.get(), dt * 20.0)));
        if (measuring) {
            lastNow = add(now, mc.gameRenderer.getMainCamera().getPosition().distanceTo(eye), lastNow);
            lastOld = add(old, oldEye.distanceTo(eye), lastOld);
        }
    }

    private static double add(double[] to, double value, double last) {
        to[0]++;
        to[1] += value;
        to[2] = Math.max(to[2], value);
        if (!Double.isNaN(last)) {
            to[3] += Math.abs(value - last);
            to[4] = Math.max(to[4], Math.abs(value - last));
        }
        return value;
    }

    private static void measure(Minecraft mc, boolean on, String name) {
        measuring = on;
        if (!on) {
            Camera camera = mc.gameRenderer.getMainCamera();
            Vec3 d = mc.player.getEyePosition().subtract(camera.getPosition());
            ComfysCamera.LOGGER.info(String.format(Locale.ROOT,
                    "[DevFlightTest] %s: velocidad %.2f | AHORA distancia %.2f (max %.2f) temblor medio %.4f max %.4f | ANTES retraso %.2f (max %.2f) temblor medio %.4f max %.4f | lado %.2f",
                    name, mc.player.getDeltaMovement().length(), now[1] / now[0], now[2], now[3] / now[0], now[4], old[1] / old[0], old[2],
                    old[3] / old[0], old[4], d.dot(new Vec3(camera.getLeftVector()))));
        }
        now = new double[5];
        old = new double[5];
        lastNow = lastOld = Double.NaN;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-vuelo.txt").exists()) {
                ticks = 0;
                DevAimTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        KeyMapping.set(mc.options.keyUp.getKey(), t > 70 && t < 245);
        KeyMapping.set(mc.options.keySprint.getKey(), t > 125 && t < 245);
        if (t > 8) {
            mc.player.getAbilities().flying = true;
            mc.player.getAbilities().setFlyingSpeed(t > 185 && t < 245 ? 0.15f : 0.05f);
        }
        switch (t) {
            case 5 -> {
                DevAimTest.onServer(mc.getSingleplayerServer(), mc.player.getUUID(), p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 40.5, -40.0, 0.5, 0.0f, 0.0f);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 25 -> ShoulderCamera.setView(0.0f, 15.0f);
            case 65 -> DevAimTest.shot(mc, "vuelo-quieto");
            case 95, 150, 205 -> measure(mc, true, "");
            case 120 -> {
                measure(mc, false, "normal");
                DevAimTest.shot(mc, "vuelo-normal");
            }
            case 180 -> {
                measure(mc, false, "corriendo");
                DevAimTest.shot(mc, "vuelo-corriendo");
            }
            case 240 -> {
                measure(mc, false, "el triple");
                DevAimTest.shot(mc, "vuelo-triple");
            }
            case 262 -> mc.stop();
            default -> {
            }
        }
    }
}
