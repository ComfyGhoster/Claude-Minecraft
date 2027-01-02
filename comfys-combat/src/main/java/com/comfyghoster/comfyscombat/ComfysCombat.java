package com.comfyghoster.comfyscombat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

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
        modEventBus.addListener(ComfysCombat::tougherTrident);
    }

    // EL TRIDENTE AGUANTA EL TRIPLE: en Minecraft dura 250 usos, pensados para un golpe por segundo; con sus combos se dan varios y se rompía enseguida.
    // Vale también para los tridentes que ya existen (se cambia el valor de fábrica del objeto, no cada tridente). Entre el hierro (250) y el diamante (1561)
    private static final int TRIDENT_DURABILITY = 750;

    private static void tougherTrident(ModifyDefaultComponentsEvent event) {
        event.modify(Items.TRIDENT, components -> components.set(DataComponents.MAX_DAMAGE, TRIDENT_DURABILITY));
    }
}
