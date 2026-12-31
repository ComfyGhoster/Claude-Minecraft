package com.comfyghoster.comfysmodmenu.client;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.comfyghoster.comfysmodmenu.Config;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

// SUSTITUIR LA PANTALLA DE MODS: cuando algo va a abrir una lista de mods (la de NeoForge, desde el botón "Mods" del menú principal o de
// la pausa, o la de otro mod de lista de mods), se abre la nuestra en su lugar. Se reconoce por el nombre de su clase ("ModList...")
@EventBusSubscriber(modid = ComfysModMenu.MODID, value = Dist.CLIENT)
public final class ScreenReplacer {
    private ScreenReplacer() {
    }

    @SubscribeEvent
    static void onOpening(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        // (al arrancar, Minecraft abre su primera pantalla ANTES de cargar las opciones: entonces no se toca nada; leer la opción ahí tumbaba el
        // juego con "Cannot get config value before config is loaded")
        if (next == null || next instanceof ModMenuScreen || !Config.SPEC.isLoaded() || !Config.REPLACE_MOD_LIST.get()) {
            return;
        }
        String name = next.getClass().getName();
        String simple = next.getClass().getSimpleName();
        if (name.equals("net.neoforged.neoforge.client.gui.ModListScreen") || simple.contains("ModList") || simple.contains("ModsScreen")) {
            event.setNewScreen(new ModMenuScreen(event.getCurrentScreen()));
        }
    }
}
