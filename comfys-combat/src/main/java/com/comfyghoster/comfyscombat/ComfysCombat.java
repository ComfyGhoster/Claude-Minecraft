package com.comfyghoster.comfyscombat;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysCombat.MODID)
public class ComfysCombat {
    public static final String MODID = "comfyscombat";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysCombat(IEventBus modEventBus, ModContainer container) {
        // La config: lo visual en config/comfyscombat-client.toml y lo del juego en config/comfyscombat-server.toml (que el servidor
        // manda a los jugadores). La primera vez se copian los valores del archivo viejo, comfyscombat-common.toml (ConfigMigration)
        ConfigMigration.prepare(FMLEnvironment.dist.isClient());
        container.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        container.registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC);
        modEventBus.addListener(ModConfigEvent.Loading.class, ConfigMigration::onLoading);
        modEventBus.addListener(ModNetwork::register);
        // El efecto "Aturdido" del combate a mano
        ModEffects.register(modEventBus);
        ModEntities.register(modEventBus);
    }
}
