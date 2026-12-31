package com.comfyghoster.comfyscore;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

// COMFY'S CORE: la librería que comparten los mods Comfy's que animan al jugador (Combat, Movements, Animations y First Person).
// Guarda en UN solo sitio lo que antes estaba copiado en varios mods:
//  - los dobleces de codos y rodillas (bendy-lib): el interruptor "limbBends", el ahorro (no doblar lo lejano o diminuto), la protección
//    contra el error "getAndActivateMutator is null" y la opción que apaga el dibujado de entidades de Sodium (en neoforge.mods.toml);
//  - los brazos en primera persona durante las acciones de los mods (si no está Comfy's First Person);
//  - la compatibilidad con Entity Model Features / Fresh Animations (que no tape nuestras animaciones).
// Lo que otros mods pueden usar está en el paquete "api" (nombres estables: no se renombran).
// Esta clase se carga en el cliente Y en el servidor: aquí no puede haber nada de cliente (eso va en ComfysCoreClient y en "client")
@Mod(ComfysCore.MODID)
public class ComfysCore {
    public static final String MODID = "comfyscore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysCore(IEventBus modEventBus, ModContainer container) {
        // De momento todo lo de Core es del cliente (ver ComfysCoreClient). En el servidor solo tiene que estar cargado para que
        // Combat y Movements, que lo piden en los dos lados, arranquen
    }
}
