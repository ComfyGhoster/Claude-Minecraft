package com.comfyghoster.comfystales;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysTales.MODID)
public class ComfysTales {
    public static final String MODID = "comfystales";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysTales(IEventBus modEventBus, ModContainer container) {
        // Los datos que se guardan en cada jugador (su raza)
        ModAttachments.register(modEventBus);
        // Los mensajes entre cliente y servidor
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(ModNetwork::requireTales);
        // Entrar al mundo, reaparecer y el comando /raza
        NeoForge.EVENT_BUS.register(ServerRaces.class);
        // Paso de ciervo: +20 % al correr (en el servidor y en el ordenador del jugador)
        NeoForge.EVENT_BUS.register(DeerStep.class);
        // Hijo del bosque: regenerar, no pisar cultivos, hacer crecer plantas
        NeoForge.EVENT_BUS.register(ForestChild.class);
        // Habilidades activas (Ctrl+F) y el efecto Enraizado de las Raíces
        NeoForge.EVENT_BUS.register(ServerAbilities.class);
        ModEffects.register(modEventBus);
        // Los objetos (el Bastón élfico) y lo del bastón del elfo (recibirlo al elegir la raza, no perderlo al morir)
        ModItems.register(modEventBus);
        NeoForge.EVENT_BUS.register(ElfStaff.class);
        // El guardarropa (bloque) y las prendas: aprenderlas, ponérselas, los zombis con ropa y el abrigo (con Cold Sweat)
        ModBlocks.register(modEventBus);
        NeoForge.EVENT_BUS.register(ServerWardrobe.class);
    }
}
