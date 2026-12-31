package com.comfyghoster.comfysfirstperson;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

// PRUEBA (con run/comfysfirstperson-minar.txt): primera persona agachado (quieto y andando), picando piedra con pico, rompiendo tierra con
// las manos y el dash en el agua. Capturas fp-*.png
final class DevMineTest {
    private DevMineTest() {
    }

    static void tick(Minecraft mc, int t) {
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        var p = mc.player;
        var server = mc.getSingleplayerServer();
        // (golpes "a mano": la ventana de pruebas no captura el ratón, así que se repite el golpe cada 6 ticks mientras se "mina")
        if (mc.options.keyAttack.isDown() && t % 6 == 0) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        switch (t) {
            case 20 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.setYRot(0.0f);
                p.setXRot(10.0f);
                mc.options.keyShift.setDown(true);
            }
            case 32 -> DevFirstPersonTest.shot(mc, "agachado-quieto");
            case 33 -> mc.options.keyUp.setDown(true);
            case 47 -> DevFirstPersonTest.shot(mc, "agachado-andando");
            case 48 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyShift.setDown(false);
            }
            case 55 -> place(server, p.blockPosition().south(2), Blocks.STONE, p.blockPosition().south(2).above());
            case 58 -> {
                p.setYRot(0.0f);
                p.setXRot(25.0f);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_PICKAXE));
            }
            case 60 -> mc.options.keyAttack.setDown(true);
            case 62 -> DevFirstPersonTest.shot(mc, "picar-1");
            case 64 -> DevFirstPersonTest.shot(mc, "picar-2");
            case 66 -> DevFirstPersonTest.shot(mc, "picar-3");
            case 67 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 68 -> DevFirstPersonTest.shot(mc, "picar-3p-1");
            case 70 -> DevFirstPersonTest.shot(mc, "picar-3p-2");
            case 72 -> DevFirstPersonTest.shot(mc, "picar-3p-3");
            case 74 -> DevFirstPersonTest.shot(mc, "picar-3p-4");
            case 76 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.keyAttack.setDown(false);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                place(server, p.blockPosition().south(2), Blocks.DIRT, p.blockPosition().south(2).above());
            }
            case 84 -> mc.options.keyAttack.setDown(true);
            case 85 -> DevFirstPersonTest.shot(mc, "manos-1");
            case 87 -> DevFirstPersonTest.shot(mc, "manos-2");
            case 92 -> mc.options.keyAttack.setDown(false);
            case 95 -> {
                if (server != null) {
                    BlockPos c = p.blockPosition();
                    server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> {
                        for (int x = -4; x <= 4; x++) {
                            for (int z = -4; z <= 4; z++) {
                                for (int y = 0; y <= 3; y++) {
                                    sp.serverLevel().setBlockAndUpdate(c.offset(x, y, z), Blocks.WATER.defaultBlockState());
                                }
                            }
                        }
                        sp.teleportTo(c.getX() + 0.5, c.getY() + 1.0, c.getZ() + 0.5);
                    }));
                }
            }
            case 110 -> {
                p.setXRot(5.0f);
                p.setSprinting(true);
                mc.options.keySprint.setDown(true);
                try {
                    var f = Class.forName("com.comfyghoster.comfysmovements.client.SwimController").getDeclaredField("lastDashMillis");
                    f.setAccessible(true);
                    f.setLong(null, System.currentTimeMillis());
                } catch (ReflectiveOperationException e) {
                    ComfysFirstPerson.LOGGER.warn("[DevMineTest] no se pudo simular el dash: {}", e.toString());
                }
            }
            case 112 -> DevFirstPersonTest.shot(mc, "dash-agua-tiron");
            case 118 -> DevFirstPersonTest.shot(mc, "dash-agua-desliz");
            case 135 -> mc.stop();
            default -> {
            }
        }
    }

    private static void place(net.minecraft.server.MinecraftServer server, BlockPos a, net.minecraft.world.level.block.Block block, BlockPos b) {
        if (server == null) {
            return;
        }
        server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> {
            sp.serverLevel().setBlockAndUpdate(a, block.defaultBlockState());
            sp.serverLevel().setBlockAndUpdate(b, block.defaultBlockState());
        }));
    }
}
