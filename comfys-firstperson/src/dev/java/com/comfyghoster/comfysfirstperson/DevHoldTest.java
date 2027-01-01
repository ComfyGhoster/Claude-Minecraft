package com.comfyghoster.comfysfirstperson;

import java.io.File;
import java.nio.file.Files;

import com.comfyghoster.comfysfirstperson.client.FirstPersonLayer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// PRUEBA (run/comfysfirstperson-objetos.txt): lo que se lleva en la mano, quieto, andando, corriendo y saltando, con el FOV del usuario (110);
// y agachado mirando cada vez más abajo, con las manos vacías y con espada. Con la palabra "antes", los objetos sueltos de antes
final class DevHoldTest {
    private static final ItemStack[] ITEMS = { new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.TORCH),
            new ItemStack(Items.BREAD), new ItemStack(Items.BOW), new ItemStack(Items.OAK_PLANKS) };
    private static final String[] NAMES = { "espada", "pico", "antorcha", "pan", "arco", "tablas" };
    private static final int EACH = 64;
    private static final float[] LOOKS = { 0.0f, 20.0f, 35.0f, 50.0f, 65.0f, 80.0f };

    private static boolean short_;

    private DevHoldTest() {
    }

    static void tick(Minecraft mc, int t) {
        var p = mc.player;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 5) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(110);
            try {
                FirstPersonLayer.devLooseItems = Files.readString(new File(mc.gameDirectory, "comfysfirstperson-objetos.txt").toPath()).contains("antes");
                short_ = Files.readString(new File(mc.gameDirectory, "comfysfirstperson-objetos.txt").toPath()).contains("salto");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        String tag = FirstPersonLayer.devLooseItems ? "antes" : "ahora";
        if (t > 30 + 2 * EACH && short_) {
            mc.stop();
            return;
        }
        int s = t - 30;
        if (s < 0) {
            return;
        }
        int i = s / EACH;
        if (i < ITEMS.length) {
            int a = s % EACH;
            if (a == 0) {
                p.setItemInHand(InteractionHand.MAIN_HAND, ITEMS[i].copy());
                p.setXRot(8.0f);
            }
            mc.options.keyUp.setDown(a >= 17);
            mc.options.keySprint.setDown(a >= 32);
            mc.options.keyJump.setDown(a >= 54 && a < 58);
            switch (a) {
                case 16 -> shot(mc, tag, NAMES[i] + "-quieto");
                case 26, 30 -> shot(mc, tag, NAMES[i] + "-anda-" + a);
                case 43, 46, 49 -> shot(mc, tag, NAMES[i] + "-corre-" + a);
                case 57, 60, 63 -> shot(mc, tag, NAMES[i] + "-salta-" + a);
                default -> {
                }
            }
            return;
        }
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyShift.setDown(true);
        int c = s - ITEMS.length * EACH;
        int step = c / 14;
        if (step >= LOOKS.length * 2) {
            mc.options.keyShift.setDown(false);
            mc.stop();
            return;
        }
        boolean sword = step >= LOOKS.length;
        float look = LOOKS[step % LOOKS.length];
        p.setXRot(look);
        if (c % 14 == 0) {
            p.setItemInHand(InteractionHand.MAIN_HAND, sword ? ITEMS[0].copy() : ItemStack.EMPTY);
        } else if (c % 14 == 13) {
            shot(mc, tag, "agachado-" + (sword ? "espada-" : "") + (int) look);
        }
    }

    private static void shot(Minecraft mc, String tag, String name) {
        DevFirstPersonTest.shot(mc, "objetos-" + tag + "-" + name);
    }
}
