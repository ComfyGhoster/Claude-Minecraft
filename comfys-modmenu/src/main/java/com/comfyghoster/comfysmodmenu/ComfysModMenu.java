package com.comfyghoster.comfysmodmenu;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;

// COMFY'S MOD MENU: la lista de mods con la interfaz Bedrock de los mods Comfy's (buscador, filtros, iconos, detalles, botón de
// ajustes y un interruptor para desactivar o volver a activar mods). Sustituye a la pantalla de Mods de NeoForge (y a la de otros mods de
// lista de mods). Solo en el cliente
@Mod(value = ComfysModMenu.MODID, dist = Dist.CLIENT)
public class ComfysModMenu {
    public static final String MODID = "comfysmodmenu";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysModMenu(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // Las pruebas de desarrollo (src/dev/java) no van en el jar publicado: solo se buscan al probar desde el proyecto
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfysmodmenu.client.DevModMenuShot").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
    }
}
