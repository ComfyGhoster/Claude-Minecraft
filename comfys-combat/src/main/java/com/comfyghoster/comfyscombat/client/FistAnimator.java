package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Pone las animaciones del combate a mano (golpes y guardia) en los jugadores con Player Animator, igual que SpinAnimator
// con las del giro. Solo existe en el cliente
public final class FistAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fists");
    // Como el giro: por encima de Better Combat y de Comfy's Movements (900)
    private static final int LAYER_PRIORITY = 1100;
    // Fundidos cortos: los golpes son rápidos y así no se notan las transiciones
    private static final int STRIKE_FADE_TICKS = 2;
    private static final int GUARD_FADE_TICKS = 2;
    private static final int FADE_OUT_TICKS = 4;

    // Cuándo acaba la animación puesta en cada jugador (en ticks de este contador); la guardia no acaba sola
    private static final Map<AbstractClientPlayer, Long> STRIKE_ENDS = new WeakHashMap<>();
    // El golpe que tiene puesto cada jugador (para el ajuste del torso del martillazo)
    private static final Map<AbstractClientPlayer, Strike> CURRENT = new WeakHashMap<>();
    // Cuánto sigue el torso a la mirada en el martillazo (1 = del todo)
    private static final float LOOK_FOLLOW = 0.6f;
    private static long ticks;

    private FistAnimator() {
    }

    // Cada capa lleva un "ajuste" que, durante el martillazo, inclina además el torso según hacia dónde mira el jugador
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<>(null, new AdjustmentModifier(part -> adjust(player, part))));
    }

    // Mirando abajo, el torso se dobla hacia delante con el golpe; mirando arriba, se echa atrás (pitch negativo =
    // inclinarse adelante, como en las animaciones; en radianes)
    private static Optional<AdjustmentModifier.PartModifier> adjust(AbstractClientPlayer player, String part) {
        if (!"body".equals(part) || CURRENT.get(player) != Strike.AIR_SMASH) {
            return Optional.empty();
        }
        float pitch = -(float) Math.toRadians(player.getXRot()) * LOOK_FOLLOW;
        return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(pitch, 0.0f, 0.0f), new Vec3f(0.0f, 0.0f, 0.0f)));
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    public static void playStrike(AbstractClientPlayer player, Strike strike) {
        playStrike(player, strike, -1, 0);
    }

    // Construye ya todas las animaciones de los combos (cada una con su movimiento de cuerpo). Si alguna falla, el error sale en el
    // registro al arrancar y no en mitad de una pelea
    public static void warmUp() {
        try {
            JumpStabAnimations.warmUp();
        } catch (RuntimeException e) {
            com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.error("Could not build the jump stab animations", e);
        }
        for (int combo = 0; combo < Strike.comboCount(); combo++) {
            for (int step = 0; step < Strike.comboLength(combo); step++) {
                Strike strike = Strike.of(combo, step);
                try {
                    if (strike.kind == Strike.Kind.SWORD) {
                        WeaponAnimations.of(strike, false, combo, step);
                        WeaponAnimations.of(strike, true, combo, step);
                    } else {
                        FistAnimations.strike(strike, combo, step);
                    }
                } catch (RuntimeException e) {
                    com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.error("Could not build the animation of combo {} hit {}", combo, step, e);
                }
            }
        }
    }

    // El golpe "step" del combo "combo" (combo -1: golpe suelto): cada combo mueve el cuerpo a su manera
    public static void playStrike(AbstractClientPlayer player, Strike strike, int combo, int step) {
        // Los golpes de espada llevan la animación del brazo principal (espejada para zurdos)
        KeyframeAnimation animation;
        try {
            animation = strike.kind == Strike.Kind.SWORD
                    ? WeaponAnimations.of(strike, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT, combo, step)
                    : FistAnimations.strike(strike, combo, step);
        } catch (RuntimeException e) {
            // (Ya salió en el registro al arrancar: el golpe sigue funcionando, solo sin animación)
            return;
        }
        // Los giros enteros (barrido giratorio, voltereta) entran al instante: un fundido desde la pose normal los giraría a medias
        int fade = strike == Strike.BACKFLIP_KICK || strike == Strike.SPIN_SWEEP || strike == Strike.AIR_SPIN_KICK ? 0
                : STRIKE_FADE_TICKS;
        if (play(player, animation, fade)) {
            STRIKE_ENDS.put(player, ticks + strike.length);
            CURRENT.put(player, strike);
            // Los barridos de pierna dejan estela y levantan hojas
            if (strike.isLegSweep()) {
                LegTrail.start(player, strike);
            }
        }
    }

    // Estocada del salto con espada (JumpStabController): la pose en el aire (se mantiene hasta que se llama a stop o a la de
    // caer) y la estocada al caer (acaba sola, como un golpe)
    public static void playJumpStabAir(AbstractClientPlayer player) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        if (play(player, JumpStabAnimations.air(left), STRIKE_FADE_TICKS)) {
            STRIKE_ENDS.remove(player);
            CURRENT.remove(player);
        }
    }

    public static void playJumpStabLand(AbstractClientPlayer player) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        if (play(player, JumpStabAnimations.land(left), STRIKE_FADE_TICKS)) {
            STRIKE_ENDS.put(player, ticks + JumpStabAnimations.LAND_LENGTH);
            CURRENT.remove(player);
        }
    }

    // Empujón con el escudo (leftArm = el escudo va en el brazo izquierdo). Acaba solo, como un golpe
    public static void playBash(AbstractClientPlayer player, boolean leftArm) {
        if (play(player, FistAnimations.bash(leftArm), STRIKE_FADE_TICKS)) {
            STRIKE_ENDS.put(player, ticks + FistAnimations.BASH_LENGTH);
            CURRENT.remove(player);
        }
    }

    public static void playGuard(AbstractClientPlayer player) {
        if (play(player, FistAnimations.guard(), GUARD_FADE_TICKS)) {
            STRIKE_ENDS.remove(player);
            CURRENT.remove(player);
        }
    }

    private static boolean play(AbstractClientPlayer player, KeyframeAnimation animation, int fadeTicks) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null || animation == null) {
            return false;
        }
        // Golpear, cubrirse o empujar: modo combate (la postura de pelea entre golpes)
        StanceAnimator.markCombat(player);
        if (fadeTicks <= 0) {
            layer.setAnimation(new KeyframeAnimationPlayer(animation));
        } else {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.OUTQUAD), new KeyframeAnimationPlayer(animation));
        }
        return true;
    }

    // Cada tick: los golpes se funden con la pose normal al terminar (si no llega otro antes)
    public static void tick() {
        ticks++;
        for (Map.Entry<AbstractClientPlayer, Long> entry : new ArrayList<>(STRIKE_ENDS.entrySet())) {
            AbstractClientPlayer player = entry.getKey();
            if (player.isRemoved()) {
                STRIKE_ENDS.remove(player);
            } else if (ticks >= entry.getValue() - FADE_OUT_TICKS) {
                stop(player);
            }
        }
    }

    // ¿Tiene ahora una animación del combate a mano (contando el fundido de salida)? Lo pregunta EmfCompat
    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Quitarla de golpe, sin fundido (al esquivar: que no tape ni un tick la animación de Comfy's Movements)
    public static void stopNow(AbstractClientPlayer player) {
        STRIKE_ENDS.remove(player);
        CURRENT.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null) {
            layer.setAnimation(null);
        }
    }

    public static void stop(AbstractClientPlayer player) {
        STRIKE_ENDS.remove(player);
        CURRENT.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
        }
    }
}
