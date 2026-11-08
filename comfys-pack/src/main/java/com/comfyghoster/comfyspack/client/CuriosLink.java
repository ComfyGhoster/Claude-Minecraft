package com.comfyghoster.comfyspack.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.client.gui.CuriosScreen;
import top.theillusivec4.curios.common.network.client.CPacketOpenCurios;
import top.theillusivec4.curios.common.network.client.CPacketOpenVanilla;

// Todo lo que necesita las clases de Curios. Solo se usa desde CuriosBridge cuando Curios está instalado
final class CuriosLink {
    private CuriosLink() {
    }

    static boolean hasSlots(Player player) {
        return CuriosApi.getCuriosInventory(player).map(handler -> handler.getVisibleSlots() > 0).orElse(false);
    }

    // Igual que el botón de Curios: lo que llevas en el cursor se guarda y viaja con la petición, y el servidor lo devuelve
    // al cursor ya dentro del menú nuevo
    static void open(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        ItemStack carried = mc.player.containerMenu.getCarried();
        mc.player.containerMenu.setCarried(ItemStack.EMPTY);
        PacketDistributor.sendToServer(new CPacketOpenCurios(carried));
    }

    // Volver al inventario (misma secuencia que usa Curios): abre el inventario normal (que se cambia por la mochila), le
    // devuelve lo que llevabas en el cursor y avisa al servidor
    static void openInventory(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        ItemStack carried = mc.player.containerMenu.getCarried();
        mc.player.containerMenu.setCarried(ItemStack.EMPTY);
        mc.setScreen(new InventoryScreen(mc.player));
        mc.player.containerMenu.setCarried(carried);
        PacketDistributor.sendToServer(new CPacketOpenVanilla(carried));
    }

    static Screen replace(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (screen instanceof CuriosScreen curios && mc.player != null) {
            return new PackCuriosScreen(curios.getMenu(), mc.player.getInventory(), curios.getTitle());
        }
        return screen;
    }
}
