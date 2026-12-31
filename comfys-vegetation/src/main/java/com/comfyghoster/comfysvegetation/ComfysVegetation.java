package com.comfyghoster.comfysvegetation;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

// Clase principal de Comfy's Vegetation: hojas que se atraviesan y se trepan, arbolitos y arbustos, y (2026-11-24) plantas con mecánicas:
//  - HOJA GRANDE (Great Leaf): se encuentra en bosques y junglas (la planta suelta la hoja al romperla). Con ella, en el aire, la tecla
//    G (Planear) la abre sobre la cabeza y se planea. Tiene su propio hueco de accesorios (Curios, si está instalado)
//  - FLOR LANZADORA (Launch Blossom): en pantanos y bosques. Agáchate dentro (se cierra y carga), suelta y sales disparado hacia arriba;
//    luego flotas despacio con sus pétalos
@Mod(ComfysVegetation.MODID)
public class ComfysVegetation {
    public static final String MODID = "comfysvegetation";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysVegetation(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        NeoForge.EVENT_BUS.register(LeafFall.class);
        ModBlocks.register(modEventBus);
        Fruits.init();
        VegBlocks.BLOCKS.register(modEventBus);
        VegItems.ITEMS.register(modEventBus);
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(ComfysVegetation::onCreativeTabs);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modEventBus.addListener(com.comfyghoster.comfysvegetation.client.ColorHandlers::registerBlocks);
            modEventBus.addListener(com.comfyghoster.comfysvegetation.client.ColorHandlers::registerItems);
        }
        if (FMLEnvironment.dist == Dist.CLIENT) {
            com.comfyghoster.comfysvegetation.client.DevLeafTest.init();
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    // En las pestañas de creativo: las plantas nuevas en "Naturales", la hoja en "Herramientas"
    private static void onCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(VegItems.GREAT_LEAF_PLANT.get());
            event.accept(VegItems.LAUNCH_BLOSSOM.get());
            event.accept(Fruits.APPLE_PILE_ITEM.get());
            event.accept(Fruits.PURPLE_BERRIES.get());
            event.accept(Fruits.BLUE_BERRIES.get());
        } else if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            event.accept(Fruits.GREEN_APPLE.get());
            event.accept(Fruits.PURPLE_BERRIES.get());
            event.accept(Fruits.BLUE_BERRIES.get());
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(VegItems.GREAT_LEAF.get());
        }
    }
}
