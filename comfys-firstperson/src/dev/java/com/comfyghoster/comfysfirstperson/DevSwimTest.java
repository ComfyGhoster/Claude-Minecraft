package com.comfyghoster.comfysfirstperson;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

// PRUEBA de nadar y gatear en primera persona (marcador run/comfysfirstperson-nadar.txt): una piscina y un túnel de un bloque de alto
final class DevSwimTest {
    private DevSwimTest() {
    }

    static void tick(Minecraft mc, int t) {
        var p = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (t >= 3 && t < 400 && mc.screen != null) {
            mc.setScreen(null);
        }
        switch (t) {
            case 15 -> {
                mc.options.pauseOnLostFocus = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                cmd(server, "fill 0 -61 0 30 -56 12 water");
                cmd(server, "fill 0 -60 20 30 -60 22 glass");
                cmd(server, "fill 0 -61 21 30 -61 21 air");
                cmd(server, "time set noon");
                cmd(server, "effect give @a night_vision 999 0 true");
            }
            case 25 -> tp(server, 5.5, -58.0, 6.5, -90.0f, 10.0f);
            case 35 -> FirstPersonDebug.log(p, "superficie-quieto");
            case 36 -> DevFirstPersonTest.shot(mc, "nadar-superficie");
            case 38 -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
                p.setXRot(25.0f);
            }
            case 60 -> FirstPersonDebug.log(p, "nadando");
            case 61 -> DevFirstPersonTest.shot(mc, "nadando");
            case 70 -> DevFirstPersonTest.shot(mc, "nadando-2");
            case 72 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 78 -> DevFirstPersonTest.shot(mc, "nadando-3p");
            case 80 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.keySprint.setDown(false);
                p.setSprinting(false);
                p.setXRot(50.0f);
            }
            case 92 -> FirstPersonDebug.log(p, "buceando");
            case 93 -> DevFirstPersonTest.shot(mc, "buceando");
            case 100 -> {
                mc.options.keyUp.setDown(false);
                tp(server, 2.5, -61.0, 21.5, -90.0f, 10.0f);
            }
            case 120 -> FirstPersonDebug.log(p, "gateo-quieto");
            case 121 -> DevFirstPersonTest.shot(mc, "gateo-quieto");
            case 123 -> mc.options.keyUp.setDown(true);
            case 136 -> FirstPersonDebug.log(p, "gateando");
            case 137 -> DevFirstPersonTest.shot(mc, "gateando");
            case 139 -> p.setXRot(70.0f);
            case 141 -> DevFirstPersonTest.shot(mc, "gateando-abajo");
            case 142 -> DevFirstPersonTest.shot(mc, "gateando-2");
            case 144 -> {
                mc.options.keyUp.setDown(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 150 -> DevFirstPersonTest.shot(mc, "gateo-3p");
            case 156 -> mc.stop();
            default -> {
            }
        }
    }

    private static void cmd(MinecraftServer server, String c) {
        if (server != null) {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c));
        }
    }

    private static void tp(MinecraftServer server, double x, double y, double z, float yaw, float pitch) {
        if (server != null) {
            server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> sp.teleportTo(sp.serverLevel(), x, y, z, yaw, pitch)));
        }
    }
}
