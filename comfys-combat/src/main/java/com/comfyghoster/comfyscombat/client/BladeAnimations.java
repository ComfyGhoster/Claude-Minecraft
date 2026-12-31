package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones de la ESGRIMA (las mismas para el jugador y para los mobs con Mob Player Animator; en primera persona se ven porque van en
// la capa de golpes de Combat, que Comfy's First Person enseña). Todo el cuerpo vivo: rodillas y codos doblados, el torso acompaña
//  - lock: las hojas trabadas haciendo fuerza (en bucle, temblando): cuerpo inclinado hacia delante, rodillas muy dobladas, los dos brazos
//    tensos empujando la empuñadura (la otra mano ayuda). Lo que va ganando o perdiendo lo añade BladeLockClient.adjust por encima
//  - block: la hoja sube a encontrar el golpe del otro, tiembla con el choque y vuelve (sin moverse del sitio)
//  - deflect: el parry: la hoja barre el golpe hacia fuera y arriba con un giro de cintura
//  - staggered: abierto, desequilibrado: el cuerpo se echa atrás, los brazos se abren y las rodillas ceden
final class BladeAnimations {
    private static KeyframeAnimation lock;
    private static KeyframeAnimation block;
    private static KeyframeAnimation deflect;
    private static KeyframeAnimation staggered;

    static final int BLOCK_LENGTH = 9;
    static final int DEFLECT_LENGTH = 12;
    static final int STAGGER_LENGTH = 24;
    private static final double AB = Taijutsu.ARM_BEND;

    private BladeAnimations() {
    }

    // Un eje con tres valores en bucle (0, mitad y final igual al principio): el temblor del esfuerzo
    private static void tremble(KeyframeAnimation.StateCollection.State axis, double value, double shake, int length) {
        key(axis, 0, value, Ease.INOUTSINE);
        key(axis, length / 2, value + shake, Ease.INOUTSINE);
        key(axis, length, value, Ease.INOUTSINE);
    }

    static KeyframeAnimation lock() {
        if (lock == null) {
            int n = 6;
            lock = SpinAnimations.buildLoop("blade_lock", n, (AnimationBuilder a) -> {
                // Torso hacia delante, bajando la cadera; la cabeza mira al rival por encima de las hojas
                tremble(a.body.pitch, -16, -1.5, n);
                tremble(a.body.yaw, 8, -1.0, n);
                tremble(a.body.y, FistAnimations.GUARD_DROP * 1.6, 0.0, n);
                tremble(a.head.pitch, -14, 1.0, n);
                // El brazo de la espada al frente, alto, con el codo algo doblado: la hoja cruzada delante de la cara
                tremble(a.rightArm.pitch, -88, -3.0, n);
                tremble(a.rightArm.yaw, -16, 2.0, n);
                tremble(a.rightArm.roll, 6, 0.0, n);
                tremble(a.rightArm.bend, 32 * AB, 4 * AB, n);
                // La otra mano empuja junto a la empuñadura (tensa, el codo doblado)
                tremble(a.leftArm.pitch, -80, -3.0, n);
                tremble(a.leftArm.yaw, 34, -2.0, n);
                tremble(a.leftArm.roll, -4, 0.0, n);
                tremble(a.leftArm.bend, 48 * AB, 5 * AB, n);
                // Piernas abiertas en paso largo, las dos rodillas muy dobladas (la de delante carga el peso)
                tremble(a.leftLeg.pitch, -52 - 16, 1.0, n);
                tremble(a.leftLeg.bend, 78, 3.0, n);
                tremble(a.leftLeg.yaw, 6, 0.0, n);
                tremble(a.rightLeg.pitch, 38 - 16, -1.0, n);
                tremble(a.rightLeg.bend, 26, 2.0, n);
                tremble(a.rightLeg.yaw, -16, 0.0, n);
            });
        }
        return lock;
    }

    static KeyframeAnimation block() {
        if (block == null) {
            int n = BLOCK_LENGTH;
            block = SpinAnimations.build("blade_block", n, false, (AnimationBuilder a) -> {
                // La hoja sube cruzada a encontrar el golpe (tick 2), tiembla con el impacto (3-4) y vuelve
                key(a.rightArm.pitch, 0, -45, Ease.LINEAR);
                key(a.rightArm.pitch, 2, -105, Ease.OUTCUBIC);
                key(a.rightArm.pitch, 3, -96, Ease.OUTQUAD);
                key(a.rightArm.pitch, 5, -100, Ease.INOUTSINE);
                key(a.rightArm.pitch, n, -40, Ease.INOUTSINE);
                key(a.rightArm.yaw, 0, -30, Ease.LINEAR);
                key(a.rightArm.yaw, 2, -42, Ease.OUTCUBIC);
                key(a.rightArm.yaw, n, -30, Ease.INOUTSINE);
                key(a.rightArm.roll, 0, 10, Ease.LINEAR);
                key(a.rightArm.roll, 2, 24, Ease.OUTCUBIC);
                key(a.rightArm.roll, n, 10, Ease.INOUTSINE);
                key(a.rightArm.bend, 0, 45 * AB, Ease.LINEAR);
                key(a.rightArm.bend, 2, 38 * AB, Ease.OUTCUBIC);
                key(a.rightArm.bend, 3, 48 * AB, Ease.OUTQUAD);
                key(a.rightArm.bend, n, 45 * AB, Ease.INOUTSINE);
                // El otro brazo se abre para el equilibrio
                key(a.leftArm.pitch, 0, -30, Ease.LINEAR);
                key(a.leftArm.pitch, 3, -42, Ease.OUTCUBIC);
                key(a.leftArm.pitch, n, -30, Ease.INOUTSINE);
                key(a.leftArm.roll, 0, -20, Ease.LINEAR);
                key(a.leftArm.roll, 3, -34, Ease.OUTCUBIC);
                key(a.leftArm.roll, n, -20, Ease.INOUTSINE);
                key(a.leftArm.bend, 0, 40 * AB, Ease.LINEAR);
                key(a.leftArm.bend, n, 40 * AB, Ease.LINEAR);
                // El choque se nota en el cuerpo: se echa un poco atrás y las rodillas ceden
                key(a.body.pitch, 0, -4, Ease.LINEAR);
                key(a.body.pitch, 3, 6, Ease.OUTQUAD);
                key(a.body.pitch, n, -4, Ease.INOUTSINE);
                key(a.body.y, 0, FistAnimations.GUARD_DROP, Ease.LINEAR);
                key(a.body.y, 3, FistAnimations.GUARD_DROP * 1.6, Ease.OUTQUAD);
                key(a.body.y, n, FistAnimations.GUARD_DROP, Ease.INOUTSINE);
                key(a.leftLeg.pitch, 0, -30, Ease.LINEAR);
                key(a.leftLeg.pitch, 3, -38, Ease.OUTQUAD);
                key(a.leftLeg.pitch, n, -30, Ease.INOUTSINE);
                key(a.leftLeg.bend, 0, 45, Ease.LINEAR);
                key(a.leftLeg.bend, 3, 62, Ease.OUTQUAD);
                key(a.leftLeg.bend, n, 45, Ease.INOUTSINE);
                key(a.rightLeg.pitch, 0, 20, Ease.LINEAR);
                key(a.rightLeg.pitch, n, 20, Ease.LINEAR);
                key(a.rightLeg.bend, 0, 14, Ease.LINEAR);
                key(a.rightLeg.bend, 3, 24, Ease.OUTQUAD);
                key(a.rightLeg.bend, n, 14, Ease.INOUTSINE);
            });
        }
        return block;
    }

    static KeyframeAnimation deflect() {
        if (deflect == null) {
            int n = DEFLECT_LENGTH;
            deflect = SpinAnimations.build("blade_deflect", n, false, (AnimationBuilder a) -> {
                // Desde la guardia (la hoja delante del pecho) barre hacia fuera y arriba, llevándose el golpe, y vuelve
                key(a.rightArm.pitch, 0, -40, Ease.LINEAR);
                key(a.rightArm.pitch, 2, -128, Ease.OUTCUBIC);
                key(a.rightArm.pitch, 6, -118, Ease.INOUTSINE);
                key(a.rightArm.pitch, n, -35, Ease.INOUTSINE);
                key(a.rightArm.yaw, 0, -35, Ease.LINEAR);
                key(a.rightArm.yaw, 2, 38, Ease.OUTCUBIC);
                key(a.rightArm.yaw, 6, 42, Ease.INOUTSINE);
                key(a.rightArm.yaw, n, -35, Ease.INOUTSINE);
                key(a.rightArm.roll, 0, 30, Ease.LINEAR);
                key(a.rightArm.roll, 2, 40, Ease.OUTCUBIC);
                key(a.rightArm.roll, n, 30, Ease.INOUTSINE);
                key(a.rightArm.bend, 0, 58 * AB, Ease.LINEAR);
                key(a.rightArm.bend, 2, 22 * AB, Ease.OUTCUBIC);
                key(a.rightArm.bend, n, 58 * AB, Ease.INOUTSINE);
                key(a.leftArm.pitch, 0, -30, Ease.LINEAR);
                key(a.leftArm.pitch, 2, -50, Ease.OUTCUBIC);
                key(a.leftArm.pitch, n, -30, Ease.INOUTSINE);
                key(a.leftArm.roll, 0, -28, Ease.LINEAR);
                key(a.leftArm.roll, 2, -48, Ease.OUTCUBIC);
                key(a.leftArm.roll, n, -28, Ease.INOUTSINE);
                key(a.leftArm.bend, 0, 45 * AB, Ease.LINEAR);
                key(a.leftArm.bend, n, 45 * AB, Ease.LINEAR);
                // Giro de cintura con el barrido y el cuerpo firme (un pelín atrás, la cabeza sigue al rival)
                key(a.body.yaw, 0, 14, Ease.LINEAR);
                key(a.body.yaw, 2, -24, Ease.OUTCUBIC);
                key(a.body.yaw, n, 14, Ease.INOUTSINE);
                key(a.body.pitch, 0, 8, Ease.LINEAR);
                key(a.body.pitch, 2, 4, Ease.OUTCUBIC);
                key(a.body.pitch, n, 8, Ease.INOUTSINE);
                key(a.head.yaw, 0, 0, Ease.LINEAR);
                key(a.head.yaw, 2, 18, Ease.OUTCUBIC);
                key(a.head.yaw, n, 0, Ease.INOUTSINE);
                key(a.body.y, 0, FistAnimations.GUARD_DROP, Ease.LINEAR);
                key(a.body.y, 2, FistAnimations.GUARD_DROP * 1.4, Ease.OUTCUBIC);
                key(a.body.y, n, FistAnimations.GUARD_DROP, Ease.INOUTSINE);
                FistAnimations.challengeStance(a, 2, -8);
            });
        }
        return deflect;
    }

    static KeyframeAnimation staggered() {
        if (staggered == null) {
            int n = STAGGER_LENGTH;
            staggered = SpinAnimations.build("blade_staggered", n, false, (AnimationBuilder a) -> {
                // Se le va el cuerpo atrás, los brazos salen abiertos (la hoja fuera de la línea) y las rodillas ceden; se tambalea y
                // recupera la postura
                key(a.body.pitch, 0, 0, Ease.LINEAR);
                key(a.body.pitch, 3, 20, Ease.OUTCUBIC);
                key(a.body.pitch, 10, 12, Ease.INOUTSINE);
                key(a.body.pitch, 16, 16, Ease.INOUTSINE);
                key(a.body.pitch, n, 0, Ease.INOUTSINE);
                key(a.body.roll, 0, 0, Ease.LINEAR);
                key(a.body.roll, 6, 6, Ease.INOUTSINE);
                key(a.body.roll, 13, -5, Ease.INOUTSINE);
                key(a.body.roll, n, 0, Ease.INOUTSINE);
                key(a.head.pitch, 0, 0, Ease.LINEAR);
                key(a.head.pitch, 3, -16, Ease.OUTCUBIC);
                key(a.head.pitch, n, 0, Ease.INOUTSINE);
                key(a.rightArm.pitch, 0, -40, Ease.LINEAR);
                key(a.rightArm.pitch, 3, -60, Ease.OUTCUBIC);
                key(a.rightArm.pitch, 12, -30, Ease.INOUTSINE);
                key(a.rightArm.pitch, n, 0, Ease.INOUTSINE);
                key(a.rightArm.roll, 0, 0, Ease.LINEAR);
                key(a.rightArm.roll, 3, 52, Ease.OUTCUBIC);
                key(a.rightArm.roll, 12, 30, Ease.INOUTSINE);
                key(a.rightArm.roll, n, 0, Ease.INOUTSINE);
                key(a.rightArm.bend, 0, 30 * AB, Ease.LINEAR);
                key(a.rightArm.bend, 3, 15 * AB, Ease.OUTCUBIC);
                key(a.rightArm.bend, n, 0, Ease.INOUTSINE);
                key(a.leftArm.pitch, 0, -30, Ease.LINEAR);
                key(a.leftArm.pitch, 3, -55, Ease.OUTCUBIC);
                key(a.leftArm.pitch, 12, -25, Ease.INOUTSINE);
                key(a.leftArm.pitch, n, 0, Ease.INOUTSINE);
                key(a.leftArm.roll, 0, 0, Ease.LINEAR);
                key(a.leftArm.roll, 3, -50, Ease.OUTCUBIC);
                key(a.leftArm.roll, 12, -28, Ease.INOUTSINE);
                key(a.leftArm.roll, n, 0, Ease.INOUTSINE);
                key(a.leftArm.bend, 0, 30 * AB, Ease.LINEAR);
                key(a.leftArm.bend, 3, 45 * AB, Ease.OUTCUBIC);
                key(a.leftArm.bend, n, 0, Ease.INOUTSINE);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 4, FistAnimations.GUARD_DROP * 1.8, Ease.OUTCUBIC);
                key(a.body.y, n, 0, Ease.INOUTSINE);
                // Un paso atrás para no caerse: rodillas dobladas
                key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
                key(a.leftLeg.pitch, 4, -38, Ease.OUTCUBIC);
                key(a.leftLeg.pitch, n, 0, Ease.INOUTSINE);
                key(a.leftLeg.bend, 0, 0, Ease.LINEAR);
                key(a.leftLeg.bend, 4, 55, Ease.OUTCUBIC);
                key(a.leftLeg.bend, n, 0, Ease.INOUTSINE);
                key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
                key(a.rightLeg.pitch, 4, 28, Ease.OUTCUBIC);
                key(a.rightLeg.pitch, n, 0, Ease.INOUTSINE);
                key(a.rightLeg.bend, 0, 0, Ease.LINEAR);
                key(a.rightLeg.bend, 4, 40, Ease.OUTCUBIC);
                key(a.rightLeg.bend, n, 0, Ease.INOUTSINE);
            });
        }
        return staggered;
    }
}
