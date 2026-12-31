package com.comfyghoster.comfyscinematics;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (run/comfyscinematics-tales.txt, con el jar de Comfy's Tales y Comfy's Core en run/mods): el relevo del destello de la
// entrada al mundo. Entra una vez, le da personaje al jugador, sale, y vuelve a entrar dos veces: "normal" (la cinemática de entrada) y
// "caida" (la caída del cielo). En las dos anota CADA fotograma desde que el destello lo tapa todo, y avisa de los que enseñan la vista del
// jugador; las fotos van a screenshots/ (tales-<caso>-<ms>.png). Registro: "[DevTalesTest]"
public final class DevTalesTest {
    private static final String WORLD = "comfyscinematics-tales";
    private static final List<String> CASES = List.of("preparar", "normal", "caida");
    // (si el archivo dice "casa", la entrada normal es dentro de una habitación cerrada)
    private static final boolean HOUSE = new File("comfyscinematics-tales.txt").length() > 3;
    private static int inside;
    private static int index = -1;
    private static int ticks;
    private static int wait;
    private static long start = -1L;
    private static long nextShot;
    private static int frames;
    private static int bad;

    private DevTalesTest() {
    }

    public static void init() {
        if (FMLEnvironment.production || !new File("comfyscinematics-tales.txt").exists()) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            // (en el menú: el de Minecraft o el de Tales)
            if (mc.screen != null && mc.getOverlay() == null && ++wait == 60) {
                if (++index >= CASES.size()) {
                    mc.stop();
                    return;
                }
                ticks = 0;
                start = -1L;
                frames = 0;
                bad = 0;
                inside = 0;
                open(mc);
            }
            return;
        }
        wait = 0;
        if (mc.player == null) {
            return;
        }
        ticks++;
        boolean prepare = CASES.get(index).equals("preparar");
        if (prepare && ticks == 100) {
            mc.getSingleplayerServer().execute(() -> prepare(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0), true));
        }
        // (salir con el creador abierto no: Tales tiene el servidor en pausa)
        if (prepare && ticks == 120) {
            mc.setScreen(null);
        }
        if (prepare ? ticks == 200 : start >= 0L && Util.getMillis() - start > 5600L) {
            if (!prepare) {
                log("caso {}: {} fotogramas desde el destello, {} con la vista del jugador a la vista, {} con la cámara dentro de un bloque", CASES.get(index), frames, bad, inside);
            }
            // (la siguiente entrada es la de la caída: como si fuera la primera vez)
            if (CASES.get(index).equals("normal")) {
                mc.getSingleplayerServer().executeBlocking(() -> prepare(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0), false));
            }
            mc.level.disconnect();
            mc.disconnect(new TitleScreen());
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void prepare(ServerPlayer player, boolean fallen) {
        try {
            Object race = Class.forName("com.comfyghoster.comfystales.ModAttachments").getField("RACE").get(null);
            player.setData((Supplier<AttachmentType<String>>) (Supplier) race, "human");
        } catch (ReflectiveOperationException e) {
            log("no se pudo dar personaje: {}", e.toString());
        }
        player.getPersistentData().putBoolean("comfyscinematics_first_fall", fallen);
        player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), fallen ? 1000 : 0);
        if (fallen && HOUSE) {
            // Una habitación cerrada de piedra de 5 x 4 x 7 por dentro, con antorchas de piedra luminosa en el suelo
            var source = player.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            player.server.getCommands().performPrefixedCommand(source, "fill ~-3 ~-1 ~-4 ~3 ~4 ~4 stone hollow");
            player.server.getCommands().performPrefixedCommand(source, "fill ~-3 ~-1 ~-4 ~3 ~-1 ~4 glowstone");
        }
        log("preparado: ya cayó = {}", fallen);
    }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (index < 1 || mc.player == null || mc.level == null) {
            return;
        }
        boolean entry = mc.screen != null && TalesCompat.isEntryScreen(mc.screen);
        if (start < 0L) {
            if (!entry || TalesCompat.entryActive()) {
                return;
            }
            start = Util.getMillis();
            nextShot = 0L;
        }
        long ms = Util.getMillis() - start;
        frames++;
        var at = mc.gameRenderer.getMainCamera().getBlockPosition();
        if (mc.level.getBlockState(at).isSolidRender(mc.level, at)) {
            inside++;
        }
        boolean own = mc.getCameraEntity() == mc.player;
        double opacity = CinematicDirector.flashOpacity(CinematicDirector.time(0.0f) < 0.0);
        // Se ve la vista del jugador si la cámara es suya y no la tapa ni el destello opaco de Tales ni el nuestro
        boolean shown = own && !entry && opacity < 1.0 && ms < 4000L;
        if (shown) {
            bad++;
        }
        if (shown || frames <= 8 || ms >= nextShot) {
            log("{} {} ms: estado={} t={} pantalla={} capa={} destello={} camaraDelJugador={} distancia={}", CASES.get(index), ms, CinematicDirector.state(),
                    String.format(Locale.ROOT, "%.2f", CinematicDirector.frameTime()), mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(),
                    mc.getOverlay() == null ? "-" : mc.getOverlay().getClass().getSimpleName(), String.format(Locale.ROOT, "%.2f", opacity), own,
                    String.format(Locale.ROOT, "%.2f", mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition())));
        }
        if (frames <= 4 || ms >= nextShot) {
            nextShot = ms + 100L;
            Screenshot.grab(mc.gameDirectory, String.format(Locale.ROOT, "tales-%s-%04d.png", CASES.get(index), ms), mc.getMainRenderTarget(), m -> {
            });
        }
    }

    private static void open(Minecraft mc) {
        log("entra: {}", CASES.get(index));
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261121L, true, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void log(String text, Object... values) {
        ComfysCinematics.LOGGER.info("[DevTalesTest] " + text, values);
    }
}
