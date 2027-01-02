package com.comfyghoster.comfyscombat.client;

import java.util.IdentityHashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;

// Pelear nadando. Los golpes de la superficie dan por hecho un cuerpo de pie, y en el agua (cuerpo tumbado nadando) se veían rotos: aquí
// se decide cuándo se está "peleando en el agua" (el cliente elige entonces los combos del agua, Combo.WATER_*) y se quitan de
// la animación del golpe el cuerpo, la cabeza y las piernas (o los brazos, en las patadas), para que lo demás siga con la pose de
// nado de Comfy's Movements en vez de enderezarse
final class WaterCombat {
    private static final Map<KeyframeAnimation, KeyframeAnimation> ARMS_ONLY = new IdentityHashMap<>();
    private static final Map<KeyframeAnimation, KeyframeAnimation> LEGS_ONLY = new IdentityHashMap<>();

    private WaterCombat() {
    }

    // ¿Está nadando de verdad (no solo mojándose los pies)?
    static boolean fighting(Player player) {
        return Config.WATER_COMBAT.get() && player.isInWater() && !player.onClimbable() && !player.getAbilities().flying
                && (player.isSwimming() || player.isUnderWater() || player.getFluidHeight(FluidTags.WATER) >= 0.6);
    }

    // ¿Sin hacer pie, nadando o flotando? El golpe va entonces sobre la postura del agua, como volando (FlyingBody)
    static boolean afloat(Player player) {
        return fighting(player) && !player.onGround();
    }

    // ¿Es un golpe de pierna (patada)?
    static boolean isKick(Strike strike) {
        // (los remates al suelo y los lanzadores de las herramientas, igual: necesitan todo el cuerpo, y Punchy Moves no los tiene)
        return strike == Strike.FRONT_KICK || strike == Strike.ROUNDHOUSE || strike == Strike.RISING_KICK || strike.isFlowKick() || strike.isLegSweep()
                || GroundAnimations.handles(strike);
    }

    // Solo los brazos del golpe, en tierra (opción strikeFullBody apagada): el cuerpo, la cabeza y las piernas quedan libres para otros mods
    private static final Map<KeyframeAnimation, KeyframeAnimation> ARMS_ONLY_LAND = new IdentityHashMap<>();

    static KeyframeAnimation armsOnly(KeyframeAnimation animation) {
        KeyframeAnimation cached = ARMS_ONLY_LAND.get(animation);
        if (cached != null) {
            return cached;
        }
        KeyframeAnimation.AnimationBuilder b = animation.mutableCopy();
        b.body.setEnabled(false);
        b.torso.setEnabled(false);
        b.head.setEnabled(false);
        b.rightLeg.setEnabled(false);
        b.leftLeg.setEnabled(false);
        KeyframeAnimation result = b.build();
        ARMS_ONLY_LAND.put(animation, result);
        return result;
    }

    // La animación del golpe tal como se ve nadando: solo lo que golpea (brazos; piernas en las patadas)
    static KeyframeAnimation forWater(KeyframeAnimation animation, Strike strike) {
        boolean kick = isKick(strike);
        Map<KeyframeAnimation, KeyframeAnimation> cache = kick ? LEGS_ONLY : ARMS_ONLY;
        KeyframeAnimation cached = cache.get(animation);
        if (cached != null) {
            return cached;
        }
        KeyframeAnimation.AnimationBuilder b = animation.mutableCopy();
        b.body.setEnabled(false);
        b.torso.setEnabled(false);
        b.head.setEnabled(false);
        if (kick) {
            b.rightArm.setEnabled(false);
            b.leftArm.setEnabled(false);
        } else {
            // Los puñetazos y espadazos mueven también las piernas: patalean sin parar, con un tirón fuerte en cada golpe (el cuerpo sigue la
            // pose rígida de nado, y las piernas siguen el ritmo de los brazos)
            b.rightLeg.setEnabled(false);
            b.leftLeg.setEnabled(false);
            try {
                int end = Math.max(2, strike.length);
                for (int tick = 0; tick <= end; tick += 3) {
                    boolean right = (tick / 3) % 2 == 0;
                    int swing = (Math.abs(tick - strike.impact) <= 2) ? 34 : 18;
                    SpinAnimations.key(b.rightLeg.pitch, tick, right ? swing : -swing, dev.kosmx.playerAnim.core.util.Ease.INOUTSINE);
                    SpinAnimations.key(b.leftLeg.pitch, tick, right ? -swing : swing, dev.kosmx.playerAnim.core.util.Ease.INOUTSINE);
                }
                SpinAnimations.key(b.rightLeg.pitch, end + 1, 0, dev.kosmx.playerAnim.core.util.Ease.INOUTSINE);
                SpinAnimations.key(b.leftLeg.pitch, end + 1, 0, dev.kosmx.playerAnim.core.util.Ease.INOUTSINE);
            } catch (RuntimeException e) {
                b.rightLeg.setEnabled(false);
                b.leftLeg.setEnabled(false);
            }
        }
        KeyframeAnimation result = b.build();
        cache.put(animation, result);
        return result;
    }
}
