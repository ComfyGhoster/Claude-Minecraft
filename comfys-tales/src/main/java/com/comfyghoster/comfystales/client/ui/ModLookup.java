package com.comfyghoster.comfystales.client.ui;

import java.util.HashMap;
import java.util.Map;

import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;

// ¿De qué mod es esta clase? Cada mod de NeoForge es un "módulo" de Java con su nombre; aquí se busca qué archivo de mod tiene
// ese módulo y se devuelve el nombre bonito del mod ("Essential", "Waystones"...). Sirve para poner nombre a los botones con
// icono que otros mods meten en el menú de pausa.
public final class ModLookup {
    private static Map<String, String> byModule;

    private ModLookup() {
    }

    // null si no se sabe (por ejemplo, una clase de Minecraft)
    public static String modName(Class<?> type) {
        Module module = type.getModule();
        if (module == null || !module.isNamed()) {
            return null;
        }
        if (byModule == null) {
            Map<String, String> map = new HashMap<>();
            for (IModFileInfo file : ModList.get().getModFiles()) {
                String name = file.getMods().isEmpty() ? file.moduleName() : file.getMods().get(0).getDisplayName();
                map.put(file.moduleName(), name);
            }
            byModule = map;
        }
        return byModule.get(module.getName());
    }
}
