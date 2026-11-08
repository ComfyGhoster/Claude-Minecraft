package com.comfyghoster.comfyscritters;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Segunda clase @Mod con el mismo id, pero solo para el cliente: así la pantalla de config (que usa clases
// de cliente) no se toca nunca en un servidor dedicado
@Mod(value = ComfysCritters.MODID, dist = Dist.CLIENT)
public class ComfysCrittersClient {
    public ComfysCrittersClient(ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
