package com.comfyghoster.comfyspack.client;

import com.comfyghoster.comfyspack.ComfysPack;
import com.comfyghoster.comfyspack.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Cada vez que Minecraft va a abrir el inventario normal (con la tecla de inventario, o porque otro mod lo pide), abre la
// manta en su lugar. El modo creativo no pasa por aquí: tiene su propio inventario con pestañas
@EventBusSubscriber(modid = ComfysPack.MODID, value = Dist.CLIENT)
public final class InventoryReplacer {
    // El botón "Inventario clásico" pide abrir el normal una vez sin cambiarlo por la manta
    private static boolean skipNext;

    private InventoryReplacer() {
    }

    static void skipNext() {
        skipNext = true;
    }

    @SubscribeEvent
    static void onScreenOpening(ScreenEvent.Opening event) {
        // La pantalla de accesorios de Curios (con su tecla, o con el botón de la mochila) se cambia por la nuestra
        if (CuriosBridge.loaded() && Config.REPLACE_INVENTORY.get()) {
            Screen replaced = CuriosBridge.replace(event.getNewScreen());
            if (replaced != event.getNewScreen()) {
                event.setNewScreen(replaced);
                return;
            }
        }
        if (!(event.getNewScreen() instanceof InventoryScreen)) {
            return;
        }
        if (skipNext) {
            skipNext = false;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (Config.REPLACE_INVENTORY.get() && mc.player != null) {
            event.setNewScreen(new PackScreen(mc.player));
        }
    }
}
