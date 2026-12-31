package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Rush;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Pone las animaciones de la embestida cargada (RushAnimations) en los jugadores, en su propia capa de Player Animator. La capa se apunta
// en Comfy's Core como acción de ataque (ComfysCombatClient): así Comfy's First Person la enseña también en primera persona
public final class RushAnimator {
    static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "rush");
    // Por encima de los pasos, de la postura con espada y de Movements; al nivel del giro (nunca van a la vez)
    private static final int LAYER_PRIORITY = 1101;

    private record Active(boolean charging, long start) {
    }

    private static final Map<AbstractClientPlayer, Active> ACTIVE = ByIdentity.map();
    private static long ticks;

    private RushAnimator() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<>(null, new HitStopModifier(player), new FirstPersonFit(player)));
    }

    // En PRIMERA PERSONA, cargando, el brazo no sube tanto (con el arma por encima de la cabeza quedaría fuera de la cámara y no se vería
    // la carga): como mucho ~105° hacia arriba. Radianes
    private static final float FIRST_PERSON_MAX_RAISE = -1.85f;

    private static final class FirstPersonFit extends AbstractModifier {
        private final AbstractClientPlayer player;

        FirstPersonFit(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            if (type == TransformType.ROTATION && value.getX() < FIRST_PERSON_MAX_RAISE && FirstPersonMode.isFirstPersonPass()
                    && ("rightArm".equals(modelName) || "leftArm".equals(modelName)) && isCharging(player)) {
                return new Vec3f(FIRST_PERSON_MAX_RAISE, value.getY(), value.getZ());
            }
            return value;
        }
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    static void charge(AbstractClientPlayer player, int kind) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.OUTQUAD),
                new KeyframeAnimationPlayer(RushAnimations.charge(kind)));
        ACTIVE.put(player, new Active(true, ticks));
    }

    static void release(AbstractClientPlayer player, int kind) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(1, Ease.LINEAR),
                new KeyframeAnimationPlayer(RushAnimations.release(kind)));
        ACTIVE.put(player, new Active(false, ticks));
    }

    static void stop(AbstractClientPlayer player) {
        ACTIVE.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.INOUTSINE), null);
        }
    }

    // La pausa de impacto alarga la animación del golpe (estuvo congelada esos ticks)
    static void delay(AbstractClientPlayer player, int pauseTicks) {
        Active active = ACTIVE.get(player);
        if (active != null && !active.charging()) {
            ACTIVE.put(player, new Active(false, active.start() + pauseTicks));
        }
    }

    static boolean isCharging(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.charging();
    }

    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Cada tick: el golpe termina solo con un fundido
    static void tick() {
        ticks++;
        for (Map.Entry<AbstractClientPlayer, Active> entry : new ArrayList<>(ACTIVE.entrySet())) {
            AbstractClientPlayer player = entry.getKey();
            Active active = entry.getValue();
            if (player.isRemoved()) {
                ACTIVE.remove(player);
            } else if (!active.charging() && ticks - active.start() >= Rush.RELEASE_ANIM_TICKS - 3) {
                stop(player);
            }
        }
    }
}
