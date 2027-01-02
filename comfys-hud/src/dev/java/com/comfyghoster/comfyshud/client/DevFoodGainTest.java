package com.comfyghoster.comfyshud.client;

import java.io.File;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyshud-comer.txt): comer manteniendo el clic derecho, con hambre: pan (5 = +2.5), filete (8 = +4) y, casi lleno, otro filete (+1)
public final class DevFoodGainTest {
    private static int ticks = -1;

    private DevFoodGainTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyshud-comer.txt").exists()) {
                ticks = 0;
                DevEffectsShot.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        int s = ticks - 60;
        if (s < 0) {
            return;
        }
        int run = s / 60;
        int in = s % 60;
        if (run >= 3) {
            mc.stop();
            return;
        }
        if (in == 0) {
            mc.options.setCameraType(run == 1 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(run == 0 ? Items.BREAD : Items.COOKED_BEEF));
                p.getFoodData().setFoodLevel(run == 2 ? 18 : 6);
            });
        }
        mc.options.keyUse.setDown(in >= 10 && in < 46);
        if (in == 50 || in == 54) {
            Screenshot.grab(mc.gameDirectory, "comer-" + run + "-" + in + ".png", mc.getMainRenderTarget(), message -> {
            });
        }
    }
}
