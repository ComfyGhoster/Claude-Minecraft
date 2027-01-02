package com.comfyghoster.comfysfirstperson;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

// PRUEBA de la mano a la cara (run/comfysfirstperson-nadar.txt con algo escrito): comer y beber, la visera al sol y las brazadas, en primera persona y de
// frente
final class DevFaceTest {
    private DevFaceTest() {
    }

    static void tick(Minecraft mc, int t) {
        var p = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        // (la pantalla limpia; y de frente, de cerca)
        boolean third = !mc.options.getCameraType().isFirstPerson();
        mc.options.hideGui = third;
        mc.options.fov().set(third ? 30 : 70);
        mc.getToasts().clear();
        mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
        switch (t) {
            case 10 -> {
                cmd(server, "clear @a");
                cmd(server, "gamemode survival @a");
                cmd(server, "time set 2500");
                cmd(server, "fill 9 -60 -1 40 -55 13 glass");
                cmd(server, "fill 10 -60 0 39 -55 12 water");
                cmd(server, "tp @a 0.5 -60 0.5 0 0");
                cmd(server, "effect give @a hunger 1 200 true");
            }
            case 30 -> eat(mc, Items.BREAD);
            case 46, 50 -> shot(mc, "comer-1p-" + t);
            case 51 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 54, 58 -> shot(mc, "comer-3p-" + t);
            case 62 -> eat(mc, Items.HONEY_BOTTLE);
            case 78 -> shot(mc, "beber-3p");
            case 79 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 84 -> shot(mc, "beber-1p");
            case 86 -> {
                mc.options.keyUse.setDown(false);
                hold(mc, ItemStack.EMPTY);
            }
            case 92 -> lookAtSun(mc);
            case 115 -> shot(mc, "sol-1p");
            case 116 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 122 -> shot(mc, "sol-3p");
            case 123 -> cmd(server, "time set 5000");
            case 126 -> lookAtSun(mc);
            case 145 -> shot(mc, "sol-alto-3p");
            case 146 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 150 -> cmd(server, "tp @a 12.5 -58 6.5 -90 12");
            case 156 -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 174, 178, 182, 186, 190, 194 -> shot(mc, "nadar-" + t);
            case 196 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                mc.options.hideGui = false;
                mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL);
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static void eat(Minecraft mc, Item item) {
        hold(mc, new ItemStack(item, 8));
        mc.options.keyUse.setDown(true);
        net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey());
    }

    private static void hold(Minecraft mc, ItemStack stack) {
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> {
            sp.getFoodData().setFoodLevel(12);
            sp.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
        }));
    }

    private static void lookAtSun(Minecraft mc) {
        float a = mc.level.getSunAngle(1.0f);
        Vec3 dir = new Vec3(-Mth.sin(a), Mth.cos(a), 0.0).normalize();
        float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        mc.player.setYRot(yaw);
        mc.player.setYHeadRot(yaw);
        mc.player.setXRot((float) (-Math.asin(dir.y) * Mth.RAD_TO_DEG) + 6.0f);
    }

    private static void shot(Minecraft mc, String name) {
        DevFirstPersonTest.shot(mc, "cara-" + name);
    }

    private static void cmd(MinecraftServer server, String c) {
        if (server != null) {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c));
        }
    }
}
