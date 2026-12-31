package com.comfyghoster.comfysvoice;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysVoice.MODID, dist = Dist.CLIENT)
public class ComfysVoiceClient {
    public ComfysVoiceClient(ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Las pruebas de desarrollo (src/dev/java): solo existen al probar desde el proyecto, no van en el jar publicado. Se buscan por su nombre
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfysvoice.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
    }
}
