package com.comfyghoster.comfyscinematics;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (run/comfyscinematics-red.txt, con la dirección dentro, p. ej. 127.0.0.1:25565): entra a un servidor de
// verdad y anota por qué fases pasa la entrada (o la caída del cielo), dónde está el jugador y su vida, hasta que lleva 8 segundos
// jugando con normalidad. Registro: "[DevServerTest]"
public final class DevServerTest {
    private static String address;
    private static int ticks;
    private static int idle;
    private static CinematicDirector.State last;

    private DevServerTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (address == null) {
            File marker = new File(mc.gameDirectory, "comfyscinematics-red.txt");
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null && marker.exists()) {
                try {
                    address = Files.readString(marker.toPath()).trim();
                } catch (IOException e) {
                    address = "127.0.0.1";
                }
                ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(address), new ServerData("prueba", address, ServerData.Type.OTHER),
                        false, null);
            }
            return;
        }
        if (mc.screen instanceof DisconnectedScreen) {
            log("EXPULSADO");
            mc.stop();
            return;
        }
        if (++ticks > 20 * 150) {
            log("demasiado tiempo");
            mc.stop();
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        CinematicDirector.State state = CinematicDirector.state();
        if (state != last || ticks % 20 == 0) {
            log("t={} estado={} y={} vida={} suelo={} pantalla={}", ticks, state, String.format(Locale.ROOT, "%.2f", mc.player.getY()), mc.player.getHealth(),
                    mc.player.onGround(), mc.screen == null ? "-" : mc.screen.getClass().getSimpleName());
            if (last != state || ticks % 40 == 0) {
                Screenshot.grab(mc.gameDirectory, "red-" + String.format("%04d", ticks) + "-" + state + ".png", mc.getMainRenderTarget(), m -> {
                });
            }
            last = state;
        }
        idle = state == CinematicDirector.State.IDLE && mc.screen == null ? idle + 1 : 0;
        if (idle == 160) {
            log("FIN: y={} vida={}", mc.player.getY(), mc.player.getHealth());
            mc.stop();
        }
    }

    private static void log(String text, Object... args) {
        ComfysCinematics.LOGGER.info("[DevServerTest] " + text, args);
    }
}
