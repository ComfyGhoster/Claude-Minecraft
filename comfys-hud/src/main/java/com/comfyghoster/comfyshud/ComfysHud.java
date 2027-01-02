package com.comfyghoster.comfyshud;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
// (No se registra ningún SoundEvent, objeto ni bloque: NeoForge echa del servidor a quien no tenga los mismos, y a un servidor con Comfy's HUD
// se puede entrar sin él. Los sonidos del mod solo los usa el cliente: basta con assets/comfyshud/sounds.json)
@Mod(ComfysHud.MODID)
public class ComfysHud {
    public static final String MODID = "comfyshud";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysHud(IEventBus modEventBus, ModContainer container) {
        // (el mod se llamaba "comfyspack": se conservan sus ajustes y los sitios del HUD)
        copyOldConfig("comfyspack-client.toml", "comfyshud-client.toml");
        copyOldConfig("comfyspack-hud.json", "comfyshud-hud.json");
        // config/comfyshud-client.toml: lo que ve cada jugador (es todo del cliente)
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // La papelera del inventario (guarda el último objeto; la lleva el servidor)
        TrashPayload.init(modEventBus);
        DamagePayload.init(modEventBus);
        // La mochila de 3 x 3 de la bolsita de la cadera
        PouchBag.init(modEventBus);
        // La mano libre: la casilla vacía a la derecha de la hotbar
        BareHandPayload.init(modEventBus);
    }

    // Copia un archivo de ajustes con el nombre antiguo del mod, solo si el nuevo aún no existe
    private static void copyOldConfig(String oldName, String newName) {
        Path from = FMLPaths.CONFIGDIR.get().resolve(oldName);
        Path to = FMLPaths.CONFIGDIR.get().resolve(newName);
        if (Files.exists(to) || !Files.isRegularFile(from)) {
            return;
        }
        try {
            Files.copy(from, to);
        } catch (IOException e) {
            LOGGER.warn("Could not copy the old settings {} to {}", from, to, e);
        }
    }
}
