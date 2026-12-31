package com.comfyghoster.comfysgore;

import org.slf4j.Logger;

import com.comfyghoster.comfysgore.client.DevGoreTest;
import com.comfyghoster.comfysgore.client.ScreenBlood;
import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's Gore: más sangre al golpear, explosión de sangre al morir, manchas en el suelo y las paredes y
// sangre en la pantalla al recibir daño. Es SOLO de cliente: cada jugador ve la sangre en su pantalla mirando la vida de las
// criaturas que tiene cerca, así funciona en un solo jugador y en cualquier servidor (aunque el servidor no tenga el mod)
@Mod(value = ComfysGore.MODID, dist = Dist.CLIENT)
public class ComfysGore {
    public static final String MODID = "comfysgore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysGore(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfysgore-client.toml y el botón "Configuración" en la lista de mods
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // La capa del HUD con la sangre de la pantalla se registra en el bus del mod
        modEventBus.addListener(ScreenBlood::registerLayer);
        DevGoreTest.init();
    }
}
