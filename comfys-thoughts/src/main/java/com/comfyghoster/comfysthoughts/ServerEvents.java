package com.comfyghoster.comfysthoughts;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

// Eventos que ocurren en el servidor (también en el servidor interno de un mundo local)
@EventBusSubscriber(modid = ComfysThoughts.MODID)
public class ServerEvents {
    // Enemy es la "etiqueta" que llevan los mobs hostiles (zombis, esqueletos, arañas, slimes, el dragón...).
    // Si lo mata un jugador, le avisamos para que el personaje pueda decir algo. También cuenta si lo mata con un
    // proyectil: en ese caso la fuente del daño sigue siendo el jugador que disparó.
    // LOWEST = se mira el último, por si otro mod evita la muerte (entonces este aviso ya no llega)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof ServerPlayer player) {
            ModNetwork.send(player, new KillPayload());
        }
    }
}
