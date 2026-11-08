package com.comfyghoster.comfyscompanions;

import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysCompanions.MODID)
public class ComfysCompanions {
    public static final String MODID = "comfyscompanions";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysCompanions(IEventBus modEventBus, ModContainer container) {
        // config/comfyscompanions-common.toml (reglas) y config/comfyscompanions-client.toml (subtítulos)
        container.registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);

        ModSounds.SOUNDS.register(modEventBus);
        ModEntities.ENTITIES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);

        modEventBus.addListener(ComfysCompanions::registerAttributes);
        modEventBus.addListener(ComfysCompanions::addToCreativeTab);
        modEventBus.addListener(ModNetwork::register);
    }

    // Las estadísticas base de la compañera (vida, velocidad, daño...)
    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.COMPANION.get(), CompanionEntity.createAttributes().build());
    }

    // El huevo de aparición, en la pestaña de huevos del modo creativo (sirve para pruebas)
    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(ModItems.COMPANION_SPAWN_EGG.get());
        }
    }
}
