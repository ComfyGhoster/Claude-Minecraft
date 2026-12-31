package com.comfyghoster.comfysmonitor.core;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

// Una línea con lo básico del juego para la cabecera del informe: versiones, ventana, distancia de renderizado y gráficos.
// Se calcula en el hilo de dibujo (lee las opciones del juego)
public final class GameInfo {
    private GameInfo() {
    }

    public static String describe() {
        try {
            String neo = ModList.get().getModContainerById("neoforge").map(c -> c.getModInfo().getVersion().toString()).orElse("?");
            String version = ModList.get().getModContainerById("comfysmonitor").map(c -> c.getModInfo().getVersion().toString()).orElse("?");
            Minecraft mc = Minecraft.getInstance();
            return "Minecraft " + SharedConstants.getCurrentVersion().getName() + " · NeoForge " + neo + " · Comfy's Monitor " + version
                    + " · ventana " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + " · distancia de renderizado "
                    + mc.options.getEffectiveRenderDistance() + " chunks · gráficos: "
                    + mc.options.graphicsMode().get().getKey().replace("options.graphics.", "");
        } catch (Throwable t) {
            return "Minecraft 1.21.1";
        }
    }
}
