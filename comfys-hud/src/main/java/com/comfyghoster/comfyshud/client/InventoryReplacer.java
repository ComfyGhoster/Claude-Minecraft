package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Cada vez que Minecraft va a abrir el inventario normal (con la tecla de inventario, o porque otro mod lo pide), abre la
// mochila en su lugar. En creativo, el inventario creativo con el estilo de la mochila
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class InventoryReplacer {
    // El botón "Inventario clásico" pide abrir el normal una vez sin cambiarlo por la mochila
    private static boolean skipNext;

    private InventoryReplacer() {
    }

    static void skipNext() {
        skipNext = true;
    }

    @SubscribeEvent
    static void onScreenOpening(ScreenEvent.Opening event) {
        // (al arrancar, Minecraft abre su primera pantalla antes de cargar las opciones: leerlas ahí tumba el juego)
        if (!com.comfyghoster.comfyshud.Config.SPEC.isLoaded()) {
            return;
        }
        // La pantalla de accesorios de Curios (con su tecla, o con el botón de la mochila) se cambia por la nuestra
        if (CuriosBridge.loaded() && Config.REPLACE_INVENTORY.get()) {
            Screen replaced = CuriosBridge.replace(event.getNewScreen());
            if (replaced != event.getNewScreen()) {
                event.setNewScreen(replaced);
                return;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        // En creativo: el inventario creativo de Minecraft (o el normal, que en creativo se cambia por el creativo) -> el creativo con el
        // estilo de la mochila (PackCreativeScreen). La clase exacta: el nuestro hereda de ella y no debe volver a cambiarse
        if (Config.REPLACE_CREATIVE_INVENTORY.get() && mc.player != null && mc.gameMode != null && mc.gameMode.hasInfiniteItems()
                && (event.getNewScreen() != null && event.getNewScreen().getClass() == CreativeModeInventoryScreen.class
                        || event.getNewScreen() instanceof InventoryScreen && !skipNext)) {
            event.setNewScreen(new PackCreativeScreen(mc.player, mc.player.connection.enabledFeatures(),
                    mc.options.operatorItemsTab().get()));
            return;
        }
        if (!(event.getNewScreen() instanceof InventoryScreen)) {
            return;
        }
        if (skipNext) {
            skipNext = false;
            return;
        }
        if (Config.REPLACE_INVENTORY.get() && mc.player != null) {
            event.setNewScreen(new PackScreen(mc.player));
        }
    }
}
