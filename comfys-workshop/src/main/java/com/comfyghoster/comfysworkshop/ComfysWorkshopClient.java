package com.comfyghoster.comfysworkshop;

import com.comfyghoster.comfysworkshop.client.RecipeBookScreen;
import com.comfyghoster.comfysworkshop.client.WorkshopScreen;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysWorkshop.MODID, dist = Dist.CLIENT)
public class ComfysWorkshopClient {
    // La tecla del libro de recetas del jugador (J). Ojo: en Minecraft J es también la de los logros; se cambia en Controles
    public static final KeyMapping RECIPE_BOOK_KEY = new KeyMapping("key.comfysworkshop.recipe_book", InputConstants.Type.KEYSYM,
            InputConstants.KEY_J, "key.categories.comfysworkshop");

    // Ver cómo se hace un objeto (R) y para qué sirve (U): sobre un objeto de tu inventario, del libro de recetas o de una mesa de trabajo
    // (ver RecipeViewerEvents; jugando, sin pantalla, no hacen nada: así R queda libre en el juego). Sustituye
    // a las recetas de EMI / JEI (si siguen puestos, su R también salta: hay que cambiar una de las dos en Controles)
    public static final KeyMapping RECIPES_KEY = new KeyMapping("key.comfysworkshop.recipes", InputConstants.Type.KEYSYM,
            InputConstants.KEY_R, "key.categories.comfysworkshop");
    public static final KeyMapping USES_KEY = new KeyMapping("key.comfysworkshop.uses", InputConstants.Type.KEYSYM,
            InputConstants.KEY_U, "key.categories.comfysworkshop");

    public ComfysWorkshopClient(IEventBus modEventBus, ModContainer container) {
        // Botón "Config" en el menú de Mods
        container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                net.neoforged.neoforge.client.gui.ConfigurationScreen::new);
        modEventBus.addListener(ComfysWorkshopClient::registerScreens);
        modEventBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class,
                event -> event.enqueueWork(com.comfyghoster.comfysworkshop.client.FirstPersonCompat::register));
        // Solo al probar desde la carpeta del proyecto (runClient)
        com.comfyghoster.comfysworkshop.client.DevBookTest.init();
        modEventBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.register(RECIPE_BOOK_KEY);
            event.register(RECIPES_KEY);
            event.register(USES_KEY);
        });
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfysworkshop.client.RecipeViewerEvents.class);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
            Minecraft mc = Minecraft.getInstance();
            // Un clic por pulsación; solo en el juego (no con otra ventana abierta: ahí J puede ser escribir en un buscador)
            while (RECIPE_BOOK_KEY.consumeClick()) {
                if (mc.player != null && mc.screen == null) {
                    RecipeBookScreen.open();
                }
            }
            // En el juego, sin pantalla, R / U no hacen nada (antes enseñaban la receta del objeto de la mano): solo se vacían las pulsaciones
            while (RECIPES_KEY.consumeClick() | USES_KEY.consumeClick()) {
                // (nada)
            }
        });
    }

    // Le dice a Minecraft qué pantalla dibujar cuando el servidor abre el menú de la mesa
    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ComfysWorkshop.WORKSHOP_MENU.get(), WorkshopScreen::new);
    }
}