package com.comfyghoster.comfyscore.api.client;

import java.util.function.Predicate;

import com.comfyghoster.comfyscore.client.EmfBridge;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;

// API PÚBLICA de Comfy's Core (nombres estables: no renombrar). Compatibilidad con Entity Model Features / Fresh Animations y EMF Compat
// (ver client/EmfBridge). Solo en el cliente; se puede llamar al construir el mod o más tarde
public final class EmfPoses {
    private EmfPoses() {
    }

    // JUGADORES animados con Player Animator: mientras "animating" sea cierto para un jugador, EMF no le pone sus animaciones encima y, con
    // EMF Compat, la pose de brazos y piernas se le pasa como una postura propia con el nombre "source" (Core la copia al terminar
    // PlayerModel.setupAnim). source: un nombre propio de cada mod (su mod id, p. ej. "comfyscombat"); si se registra dos veces, vale el primero
    public static void register(String source, Predicate<AbstractClientPlayer> animating) {
        EmfBridge.addSource(source, animating);
    }

    // Para un mod que coloca la pose del jugador en OTRO momento (después de setupAnim, o con cambios propios del modelo que deben ir
    // antes de copiarla): él mismo llama a esto justo cuando la pose está lista. posed = ¿tiene ahora una postura de ese mod? (con false
    // se borra la que se le hubiera pasado). Sin EMF Compat no hace nada
    public static void sharePose(String source, PlayerModel<?> model, AbstractClientPlayer player, boolean posed) {
        EmfBridge.sharePose(source, model, player, posed);
    }

    // CUALQUIER SER (también mobs): mientras la condición sea cierta, EMF no le aplica sus animaciones (se sigue viendo el modelo del
    // resource pack, con las posturas del mod)
    public static void pauseWhile(Predicate<Entity> condition) {
        EmfBridge.addPauseCondition(condition);
    }

    // Mientras la condición sea cierta, EMF dibuja a ese ser con el modelo normal de Minecraft (si el del resource pack se vería roto
    // con las posturas del mod)
    public static void vanillaModelWhile(Predicate<Entity> condition) {
        EmfBridge.addVanillaModelCondition(condition);
    }
}
