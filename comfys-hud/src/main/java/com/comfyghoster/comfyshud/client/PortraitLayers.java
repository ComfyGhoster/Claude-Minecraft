package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import com.comfyghoster.comfyshud.ComfysHud;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// Qué animaciones de Player Animator se ven en el muñeco (Portrait). Esta clase usa las de esa librería, que es OPCIONAL: solo se puede tocar
// si está instalada (lo mira Portrait) o desde el Mixin de la propia librería
public final class PortraitLayers {
    // Capas de Player Animator que SÍ se ven en el muñeco: las de Comfy's Combat (giros, patada giratoria, combos, guardia, la
    // postura de pelea y la estocada del salto). Las de Comfy's Movements solo cuando es la caída fuerte (ver layersToShow). Todo lo
    // demás (escalar, nadar, zambullida, dash, esquive, correr a saltitos, emotes...) se oculta mientras se dibuja el muñeco
    // (La postura de combate, "comfyscombat:stance", NO: tiene saltitos al andar y no se quiere ver nada que parezca saltar. Y de la capa
    // de golpes se oculta la estocada del salto, ver layerShown)
    private static final String[] COMBAT_LAYERS = { "comfyscombat:spin", "comfyscombat:fists" };
    private static final String MOVEMENTS_LAYER = "comfysmovements:moves";
    // La antorcha alzada de Comfy's Animations (TorchLight): con una antorcha o un farol en cualquier mano, el muñeco también alza ese
    // brazo. Solo toca ese brazo: el otro se sigue enderezando como siempre (ver PlayerModelPortraitMixin y torchRaised)
    private static final String TORCH_LAYER = "comfysanimations:torch_light";
    private static IAnimation torchLayer;
    private static boolean torchRaised;
    // Las capas que se dejan pasar durante este dibujado (null = no se está dibujando un muñeco: se ve todo normal)
    private static Set<IAnimation> shownLayers;
    private static boolean warned;

    private static boolean hardLandingResolved;
    private static Method hardLanding;

    private PortraitLayers() {
    }

    // Empieza a dibujarse el muñeco: solo se ven las capas permitidas. Devuelve si alguna está animando ahora
    static boolean begin(Player player) {
        shownLayers = layersToShow(player);
        torchRaised = false;
        boolean animating = false;
        for (IAnimation layer : shownLayers) {
            if (layer.isActive() && layerShown(layer)) {
                // (la antorcha no cuenta como "animación": solo afecta a su brazo)
                if (layer == torchLayer) {
                    torchRaised = true;
                } else {
                    animating = true;
                }
            }
        }
        return animating;
    }

    static void end() {
        shownLayers = null;
        torchRaised = false;
        torchLayer = null;
    }

    // Lo pregunta el Mixin de la pila de capas de Player Animator: ¿se ve esta capa? Siempre sí salvo mientras se dibuja el muñeco
    public static boolean layerShown(IAnimation layer) {
        if (shownLayers == null) {
            return true;
        }
        return shownLayers.contains(layer) && !isJumpAnimation(layer);
    }

    // La estocada del salto de Comfy's Combat (jump_stab_air / jump_stab_land, van en la capa de golpes): es una animación de salto,
    // no se enseña en el muñeco
    private static boolean isJumpAnimation(IAnimation layer) {
        if (layer instanceof ModifierLayer<?> modifier && modifier.getAnimation() instanceof KeyframeAnimationPlayer keyframes) {
            String name = keyframes.getData().getName();
            return name != null && name.startsWith("jump_stab");
        }
        return false;
    }

    // ¿Alza la antorcha con ese brazo? (Se le pregunta a la propia capa: si no toca el brazo, devuelve el mismo valor que recibe)
    static boolean torchRaised(boolean right) {
        if (!torchRaised || torchLayer == null) {
            return false;
        }
        Vec3f rest = new Vec3f(0.0f, 0.0f, 0.0f);
        return torchLayer.get3DTransform(right ? "rightArm" : "leftArm", TransformType.ROTATION, 1.0f, rest) != rest;
    }

    // Las capas permitidas de este jugador: las de Combat siempre, y la de Movements solo en la caída fuerte
    private static Set<IAnimation> layersToShow(Player player) {
        Set<IAnimation> layers = Collections.newSetFromMap(new IdentityHashMap<>());
        if (!(player instanceof AbstractClientPlayer clientPlayer)) {
            return layers;
        }
        try {
            var data = PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer);
            for (String id : COMBAT_LAYERS) {
                if (data.get(ResourceLocation.parse(id)) instanceof IAnimation layer) {
                    layers.add(layer);
                }
            }
            torchLayer = data.get(ResourceLocation.parse(TORCH_LAYER)) instanceof IAnimation torch ? torch : null;
            if (torchLayer != null) {
                layers.add(torchLayer);
            }
            if (isHardLanding(clientPlayer) && data.get(ResourceLocation.parse(MOVEMENTS_LAYER)) instanceof IAnimation layer) {
                layers.add(layer);
            }
        } catch (RuntimeException | LinkageError e) {
            // (se avisa una sola vez: esto pasa en cada fotograma)
            if (!warned) {
                warned = true;
                ComfysHud.LOGGER.warn("Could not read the Player Animator layers; the doll shows no animations", e);
            }
        }
        return layers;
    }

    // Comfy's Movements (por reflexión): ¿está en la animación de caída fuerte?
    private static boolean isHardLanding(AbstractClientPlayer player) {
        if (!hardLandingResolved) {
            hardLandingResolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    hardLanding = Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimator")
                            .getMethod("isHardLanding", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysHud.LOGGER.warn("Comfy's Movements is installed but its hard landing could not be read (old version?); "
                            + "the portrait will not show it", e);
                }
            }
        }
        if (hardLanding == null) {
            return false;
        }
        try {
            return (boolean) hardLanding.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hardLanding = null;
            return false;
        }
    }
}
