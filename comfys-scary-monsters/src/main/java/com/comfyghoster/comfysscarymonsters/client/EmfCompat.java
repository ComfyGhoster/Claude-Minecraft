package com.comfyghoster.comfysscarymonsters.client;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.ClientConfig.FreshAnimationsMode;
import com.comfyghoster.comfyscore.api.client.EmfPoses;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

// Compatibilidad con Entity Model Features (EMF), el mod que usan los resource packs como Fresh Animations para animar a
// zombis, esqueletos, etc. EMF recoloca las piezas del modelo en cada fotograma y taparía nuestras posturas al gatear.
// Lo que habla con EMF (y con el puente EMF Compat) está ahora en Comfy's Core (api.client.EmfPoses); aquí solo se le dice CUÁNDO:
// - pausa: mientras un mob tiene una animación de este mod, EMF no le aplica las suyas (se ve el modelo del pack con nuestras posturas)
// - modelo normal: o, si se prefiere, lo dibuja con el modelo de Minecraft (por si el del pack se viera roto al gatear)
// La opción freshAnimationsMode (config del cliente) elige cuál; se lee en cada fotograma, así que se puede cambiar en el juego.
// - y la postura del JUGADOR agarrado (brazos arriba), que se coloca fuera de setupAnim: se le pasa a EMF Compat al terminar (sharePose)
// (Antes este mod tenía su propia copia de todo esto)
public final class EmfCompat {
    private static final String SOURCE = "comfysscarymonsters";

    private EmfCompat() {
    }

    public static void register() {
        EmfPoses.pauseWhile(entity -> mode() == FreshAnimationsMode.PAUSE && animated(entity));
        EmfPoses.vanillaModelWhile(entity -> mode() == FreshAnimationsMode.VANILLA_MODEL && animated(entity));
    }

    // Jugadores: compartir (o dejar de compartir) nuestra postura con EMF Compat (LivingEntityRendererMixin, al terminar de posar)
    public static void afterPlayerPose(PlayerModel<?> model, AbstractClientPlayer player, boolean posed) {
        EmfPoses.sharePose(SOURCE, model, player, posed);
    }

    // ¿Tiene ahora mismo alguna animación de este mod? (gatear, rugir, abalanzarse, agarrar, tambalearse)
    private static boolean animated(Object entity) {
        // (y el caminar cojo de muerto viviente: si no, Fresh Animations pondría su propio caminar encima)
        return CrawlClient.isPosed(entity) || MobAnimClient.isAnimating(entity)
                // (y las animaciones del jugador: andar, correr y golpear como tú)
                || MobDoubles.isPosed(entity)
                || (entity instanceof LivingEntity living && ShambleClient.applies(living))
                // (y las reacciones a los golpes y las muertes de los humanoides, que les mueven brazos y cabeza)
                || ReactionClient.posesLimbs(entity);
    }

    private static FreshAnimationsMode mode() {
        return ClientConfig.FRESH_ANIMATIONS_MODE.get();
    }
}
