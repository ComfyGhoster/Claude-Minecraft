package com.comfyghoster.comfystales.client;

import java.io.File;
import java.util.Map;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Races;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfystales-pelo-pausa.txt): el pelo del muñeco del menú de pausa, al pausar quieto, corriendo y cayendo, con dos peinados. Mide en cada
// fotograma cuánto se mueven las puntas (píxeles del modelo) y lo escribe en el registro; capturas comfystales-pausa-pelo-*.png
public final class DevPauseHairTest {
    private static final String[] STYLES = { "high_ponytail", "long" };
    private static final String[] ACTS = { "quieto", "corriendo", "cayendo" };
    private static final int EACH = 100;
    private static int ticks = -1;
    private static int screenAt = -1;
    private static int worldAt = -1;
    private static boolean measuring;
    private static int frames;
    private static long since;
    private static String label = "";
    private static final java.util.IdentityHashMap<Object, float[]> LAST = new java.util.IdentityHashMap<>();
    private static final java.util.TreeMap<Integer, double[]> STATS = new java.util.TreeMap<>();

    private DevPauseHairTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> measure());
        }
    }

    private static Object get(Object owner, Class<?> type, String name) throws ReflectiveOperationException {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static void measure() {
        if (!measuring) {
            return;
        }
        frames++;
        try {
            Map<?, ?> sims = (Map<?, ?>) ((Map<?, ?>) get(null, HairPhysics.class, "SIMS")).get(Minecraft.getInstance().player);
            if (sims == null) {
                return;
            }
            for (var entry : sims.entrySet()) {
                int key = (Integer) entry.getKey();
                if (key == 0) {
                    continue;
                }
                for (Object strand : ((Map<?, ?>) get(entry.getValue(), entry.getValue().getClass(), "strands")).values()) {
                    int count = (Integer) get(strand, strand.getClass(), "count");
                    float[] model = (float[]) get(strand, strand.getClass(), "model");
                    if (count < 1) {
                        continue;
                    }
                    float[] now = { model[count * 3], model[count * 3 + 1], model[count * 3 + 2] };
                    float[] old = LAST.put(strand, now);
                    if (old != null) {
                        double moved = Math.sqrt(Math.pow(now[0] - old[0], 2) + Math.pow(now[1] - old[1], 2) + Math.pow(now[2] - old[2], 2));
                        double[] s = STATS.computeIfAbsent(key, k -> new double[3]);
                        s[0] += moved;
                        s[1]++;
                        s[2] = Math.max(s[2], moved);
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            ComfysTales.LOGGER.error("[DevPauseHairTest]", e);
            measuring = false;
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.level == null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfystales-pelo-pausa.txt").exists()) {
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
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen screen) {
                screenAt = ticks;
                screen.devSet(look(0), Races.byId("human"), "HAIR", 0, 200.0f);
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        int in = ticks - screenAt;
        if (in == 5 && mc.screen instanceof CharacterScreen screen) {
            screen.devConfirm();
        }
        if (worldAt < 0) {
            if (in > 200 || in > 30 && mc.screen == null) {
                worldAt = ticks;
                mc.setScreen(null);
            }
            return;
        }
        int t = ticks - worldAt - 1;
        int run = t / EACH;
        int at = t % EACH;
        if (run >= STYLES.length * ACTS.length) {
            mc.stop();
            return;
        }
        int act = run % ACTS.length;
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        if (at == 0) {
            mc.setScreen(null);
            ClientAppearance.setPreview(player.getUUID(), look(run / ACTS.length));
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.setInvulnerable(true);
                p.teleportTo(p.serverLevel(), 0.5, act == 2 ? -20.0 : -60.0, 0.5, 0.0f, 0.0f);
            });
        }
        mc.options.keyUp.setDown(act == 1 && at < 18);
        mc.options.keySprint.setDown(act == 1 && at < 18);
        if (at == 18) {
            mc.setScreen(new PauseScreen(true));
        } else if (at == 35) {
            label = STYLES[run / ACTS.length] + "-" + ACTS[act];
            LAST.clear();
            STATS.clear();
            frames = 0;
            since = System.nanoTime();
            measuring = true;
        } else if (at == 40 || at == 50 || at == 60) {
            Screenshot.grab(mc.gameDirectory, "comfystales-pausa-pelo-" + label + "-" + at + ".png", mc.getMainRenderTarget(), message -> {
            });
        } else if (at == 65 || at == 95) {
            // (en px por segundo, para que no dependa de los fotogramas que dé el PC: primero asentándose y luego ya quieto)
            double seconds = (System.nanoTime() - since) / 1.0e9;
            STATS.forEach((key, s) -> ComfysTales.LOGGER.info("[DevPauseHairTest] {} {} muñeco {}: {} px/s por mechón, salto máximo {} px, {} fps", label,
                    at == 65 ? "asentándose" : "QUIETO", key, String.format("%.2f", s[0] / s[1] * frames / seconds), String.format("%.3f", s[2]), (int) (frames / seconds)));
            STATS.clear();
            frames = 0;
            since = System.nanoTime();
            measuring = at == 65;
        }
    }

    private static Appearance look(int i) {
        return DevHairTest.look(true, java.util.Arrays.asList(Appearance.HAIR_STYLES).indexOf(STYLES[i]), 7, 0, 0);
    }
}
