package com.comfyghoster.comfyspack.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// La puerta hacia Curios (el mod de accesorios: anillos, collares...). Curios es opcional: aquí solo se pregunta "¿está
// instalado?" y, si lo está, se pasa el trabajo a CuriosLink, que es la única clase que toca sus clases. Así, sin Curios, el
// juego no llega a cargar nada suyo y no puede fallar.
public final class CuriosBridge {
    private static Boolean loaded;

    private CuriosBridge() {
    }

    public static boolean loaded() {
        if (loaded == null) {
            ModList mods = ModList.get();
            if (mods == null) {
                return false;
            }
            loaded = mods.isLoaded("curios");
        }
        return loaded;
    }

    // ¿Hay accesorios que enseñar? (Curios instalado y el jugador con al menos un hueco de accesorios)
    public static boolean available(Player player) {
        return loaded() && player != null && CuriosLink.hasSlots(player);
    }

    // Abre la ventana de accesorios (como el botón de Curios: pide el menú al servidor)
    public static void open(Minecraft mc) {
        if (loaded()) {
            CuriosLink.open(mc);
        }
    }

    // Si la pantalla que se va a abrir es la de Curios, devuelve la nuestra; si no, la misma pantalla
    public static Screen replace(Screen screen) {
        return loaded() && screen != null ? CuriosLink.replace(screen) : screen;
    }
}
