package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfysmovements-gateosalto.txt), con las teclas de verdad: a gatas, saltar quieto y andando (tiene que seguir a gatas) y luego
// correr (se levanta)
public final class DevCrawlJumpTest {
    private static int ticks = -1;
    private static double top;

    private DevCrawlJumpTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-gateosalto.txt").exists()) {
                ticks = 0;
                DevAirMovesTest.openWorld(mc);
            }
            return;
        }
        var player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 10) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        KeyMapping.set(MovementController.CRAWL_KEY.getKey(), t == 40);
        KeyMapping.set(mc.options.keyJump.getKey(), t >= 60 && t < 62 || t >= 90 && t < 92);
        KeyMapping.set(mc.options.keyUp.getKey(), t >= 80);
        KeyMapping.set(mc.options.keySprint.getKey(), t >= 120);
        top = Math.max(t == 59 || t == 89 ? 0.0 : top, player.getY() + 60.0);
        switch (t) {
            case 55 -> log("tumbado", player);
            case 64, 94 -> {
                log("en el aire", player);
                Screenshot.grab(mc.gameDirectory, "gateosalto-" + t + ".png", mc.getMainRenderTarget(), message -> {
                });
            }
            case 78 -> log("tras saltar quieto (subió " + top + ")", player);
            case 112 -> log("tras saltar andando (subió " + top + ")", player);
            case 126 -> log("al correr", player);
            case 130 -> mc.stop();
            default -> {
            }
        }
    }

    private static void log(String when, net.minecraft.client.player.LocalPlayer player) {
        ComfysMovements.LOGGER.info("[DevCrawlJumpTest] {}: a gatas={} pose={} animación={}", when, PlayerStates.isCrawling(player), player.getPose(),
                MoveAnimator.current(player));
    }
}
